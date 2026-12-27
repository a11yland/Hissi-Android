package com.a11yland.hissi.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.a11yland.hissi.core.FavoritesOps
import com.a11yland.hissi.core.FavoritesOrder
import com.a11yland.hissi.core.FavoritesOrdering
import com.a11yland.hissi.core.MonitoredElevator
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

// The only file Auto Backup keeps (res/xml/backup_rules.xml and
// data_extraction_rules.xml name it as datastore/<name>.preferences_pb). A
// rename must change those files too; a test asserts they agree.
internal const val FAVORITES_DATASTORE_NAME = "favorites"

// Written beside the app's data that is never backed up (noBackupFilesDir):
// favorites without it came from a backup or another device.
internal const val FAVORITES_LOCAL_MARKER = "favorites-local"

private val Context.favoritesDataStore by preferencesDataStore(name = FAVORITES_DATASTORE_NAME)

// User-selected elevators to monitor — the Android counterpart of the iOS
// FavoritesStore, persisted via Preferences DataStore. Starts empty; users
// add elevators via search. Unlike iOS the persisted records double as the
// status cache: the app and the widget run in one process, so there is no
// separate App-Group mirror. The list operations are the fixture-tested
// FavoritesOps in :core.
class FavoritesRepository(private val context: Context) {
    private val key = stringPreferencesKey("favoriteElevators")
    private val orderKey = stringPreferencesKey("favoritesOrder")
    private val brokenFirstAdoptedKey = booleanPreferencesKey("favoritesOrderBrokenFirstAdopted")
    private val json = Json { ignoreUnknownKeys = true }

    // The stored records double as the status cache, so a backup carries the
    // statuses of the day it was made. Restored favorites lose them before
    // anything reads the list (app, widget, workers): a status from a backup
    // must not look like one this device checked (FR4a, D3). The marker is
    // missing after a restore, and once after an update from a version
    // without it, where the next refresh fills the statuses in again.
    private val localMarker = File(context.noBackupFilesDir, FAVORITES_LOCAL_MARKER)
    private val adoptLock = Mutex()

    @Volatile
    private var adopted = false

    private suspend fun adoptRestoredIfNeeded() {
        if (adopted) return
        adoptLock.withLock {
            if (adopted) return
            val isLocal = withContext(Dispatchers.IO) { localMarker.exists() }
            if (!isLocal) {
                context.favoritesDataStore.edit { preferences ->
                    val stored = preferences[key]?.let { value ->
                        runCatching { json.decodeFromString<List<MonitoredElevator>>(value) }.getOrNull()
                    } ?: return@edit
                    preferences[key] = json.encodeToString(stored.map { it.withoutStatus })
                }
                withContext(Dispatchers.IO) { runCatching { localMarker.createNewFile() } }
            }
            adopted = true
        }
    }

    suspend fun load(): List<MonitoredElevator> {
        adoptRestoredIfNeeded()
        val stored = context.favoritesDataStore.data.first()[key] ?: return emptyList()
        return runCatching { json.decodeFromString<List<MonitoredElevator>>(stored) }
            .getOrDefault(emptyList())
    }

    // How the list is sorted. The stored list is always in the order the
    // user sees, so readers need none of this — only writers do.
    suspend fun loadOrder(): FavoritesOrder =
        context.favoritesDataStore.data.first()[orderKey]
            ?.let { stored -> FavoritesOrder.entries.firstOrNull { it.name == stored } }
            ?: FavoritesOrder.DEFAULT

    // One-time upgrade step (1.5): "Störungen zuerst" became the default.
    // "Zuletzt hinzugefügt" used to be the only automatic order, so a list
    // in it — stored explicitly or by default — moves to the new default
    // once. A manual order is the user's and stays; the former order remains
    // selectable in the sort menu.
    suspend fun adoptBrokenFirstDefaultIfNeeded() {
        adoptRestoredIfNeeded()
        context.favoritesDataStore.edit { preferences ->
            if (preferences[brokenFirstAdoptedKey] == true) return@edit
            preferences[brokenFirstAdoptedKey] = true
            if (preferences[orderKey] == FavoritesOrder.MANUAL.name) return@edit
            preferences[orderKey] = FavoritesOrder.BROKEN_FIRST.name
            val stored = preferences[key]?.let { value ->
                runCatching { json.decodeFromString<List<MonitoredElevator>>(value) }.getOrNull()
            } ?: return@edit
            preferences[key] = json.encodeToString(FavoritesOrdering.byBrokenFirst(stored))
        }
    }

    // Switching the mode re-sorts what is stored, so the list stays the
    // displayed order for every write that follows.
    suspend fun setOrder(order: FavoritesOrder): List<MonitoredElevator> =
        update(order = order) { FavoritesOrdering.apply(order, it) }

    // The user moved rows into place: store that order and stop re-deriving
    // it, otherwise the next write would undo the move. Only the order is
    // taken from the screen — the stored records keep the statuses a refresh
    // may have written meanwhile (FavoritesOps.reordered).
    suspend fun setManualOrder(elevators: List<MonitoredElevator>): List<MonitoredElevator> =
        update(order = FavoritesOrder.MANUAL) { stored -> FavoritesOps.reordered(stored, elevators.map { it.id }) }

    // Newest first: a new favorite goes to the top of the list in both
    // modes, stamped with the time it was added.
    suspend fun add(elevator: MonitoredElevator): List<MonitoredElevator> =
        update { FavoritesOrdering.inserting(elevator, it, System.currentTimeMillis()) }

    // Replaces the whole list as given — the screenshot tests' demo
    // favorites (DemoFixtures), the iOS `-HissiDemoFavorites` counterpart.
    suspend fun replaceAll(elevators: List<MonitoredElevator>): List<MonitoredElevator> =
        update(order = FavoritesOrder.DEFAULT) { elevators }

    suspend fun remove(id: String): List<MonitoredElevator> =
        update { FavoritesOps.removed(it, id) }

    // Undo of a removal: back to its former position, add time included.
    suspend fun restore(elevator: MonitoredElevator, index: Int): List<MonitoredElevator> =
        update { FavoritesOps.restored(it, elevator, index) }

    // Folds a refresh result back into the store in one transaction: rewrite
    // bridged identities (only the listed ones — a toggle that raced the
    // refresh survives), then update the stored records' statuses by id. The
    // stored set stays authoritative for membership.
    suspend fun applyRefresh(
        refreshed: List<MonitoredElevator>,
        migrations: Map<String, MonitoredElevator>,
    ): List<MonitoredElevator> = update { stored ->
        val byId = refreshed.associateBy { it.id }
        FavoritesOps.migrated(stored, migrations).map { favorite ->
            // The favorite stays authoritative for its identity in the list
            // — the refresh supplies the status, not the add time. (Where
            // the row then stands is the order's business: "Störungen zuerst"
            // re-sorts by the fresh statuses in `update`.)
            byId[favorite.id]?.copy(
                elevatorIndex = favorite.elevatorIndex,
                addedAtEpochMillis = favorite.addedAtEpochMillis,
            ) ?: favorite
        }
    }

    private suspend fun update(
        order: FavoritesOrder? = null,
        transform: (List<MonitoredElevator>) -> List<MonitoredElevator>,
    ): List<MonitoredElevator> {
        adoptRestoredIfNeeded()
        var result: List<MonitoredElevator> = emptyList()
        context.favoritesDataStore.edit { preferences ->
            val stored = preferences[key]?.let { value ->
                runCatching { json.decodeFromString<List<MonitoredElevator>>(value) }
                    .getOrDefault(emptyList())
            } ?: emptyList()
            // "Störungen zuerst" depends on the statuses, so every write —
            // a refresh above all, but also an added favorite — re-derives
            // it: the stored list stays the displayed order.
            val effective = order
                ?: preferences[orderKey]?.let { name -> FavoritesOrder.entries.firstOrNull { it.name == name } }
                ?: FavoritesOrder.DEFAULT
            result = transform(stored).let {
                if (effective == FavoritesOrder.BROKEN_FIRST) FavoritesOrdering.byBrokenFirst(it) else it
            }
            preferences[key] = json.encodeToString(result)
            if (order != null) preferences[orderKey] = order.name
        }
        return result
    }
}
