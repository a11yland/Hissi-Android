package com.a11yland.hissi.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.a11yland.hissi.BuildConfig
import com.a11yland.hissi.core.ReviewGate
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private val Context.reviewDataStore by preferencesDataStore(name = "review")

// Persistence side of ReviewGate (FR18a) — the decision matrix itself is the
// fixture-tested :core. Mirrors the iOS ReviewState: local counters only,
// nothing is sent anywhere.
class ReviewRepository(private val context: Context) {
    private val startsKey = intPreferencesKey("starts")
    private val firstStartKey = longPreferencesKey("firstStart")
    private val lastRequestKey = longPreferencesKey("lastRequest")
    private val versionAskedKey = stringPreferencesKey("versionAsked")

    // Debug builds only, set from the launch intent (MainActivity): the
    // thresholds pass at once, so the dialog can be checked on a device. The
    // calm-moment conditions and the once-per-version rule still apply.
    var debugThresholds: Boolean = false

    // One start per process: a launch for a worker or a widget is no start.
    // The app container lives as long as the process, so a flag is enough.
    private var countedThisProcess = false
    private val mutex = Mutex()

    // Called when the activity comes to the front. Demo mode never counts.
    suspend fun recordStart(now: Instant = Instant.now()) {
        if (DemoMode.isActive) return
        mutex.withLock {
            if (countedThisProcess) return
            countedThisProcess = true
            context.reviewDataStore.edit { preferences ->
                preferences[startsKey] = (preferences[startsKey] ?: 0) + 1
                if (preferences[firstStartKey] == null) {
                    preferences[firstStartKey] = now.toEpochMilli()
                }
            }
        }
    }

    // Demo mode never asks: the screenshot runs must not show a system dialog.
    suspend fun mayAsk(favorites: Int, isCalm: Boolean, now: Instant = Instant.now()): Boolean {
        if (DemoMode.isActive) return false
        val preferences = context.reviewDataStore.data.first()
        return ReviewGate.mayAsk(
            starts = preferences[startsKey] ?: 0,
            firstStart = preferences[firstStartKey]?.let(Instant::ofEpochMilli),
            favorites = favorites,
            lastRequest = preferences[lastRequestKey]?.let(Instant::ofEpochMilli),
            versionAsked = preferences[versionAskedKey],
            currentVersion = BuildConfig.VERSION_NAME,
            now = now,
            isCalm = isCalm,
            thresholds = if (BuildConfig.DEBUG && debugThresholds) {
                ReviewGate.Thresholds(0, 0, 0, 0)
            } else {
                ReviewGate.Thresholds()
            },
        )
    }

    // The dialog was requested in this version. Play may or may not have shown
    // it, so the quota is spent either way.
    suspend fun markAsked(now: Instant = Instant.now()) {
        context.reviewDataStore.edit {
            it[lastRequestKey] = now.toEpochMilli()
            it[versionAskedKey] = BuildConfig.VERSION_NAME
        }
    }
}
