package com.a11yland.hissi.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.a11yland.hissi.alerts.DisruptionAlertsWorker
import com.a11yland.hissi.core.AlertBaseline
import com.a11yland.hissi.core.MonitoredElevator
import com.a11yland.hissi.core.RefreshInterval
import com.a11yland.hissi.core.StandingAlerts
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json

private val Context.alertsDataStore by preferencesDataStore(name = "alerts")

// The disruption-alerts state: the user's opt-in, the worker scheduling that
// follows from it, and the baseline the transition rules compare against.
// Persistence and scheduling live together because they must never diverge —
// setEnabled is the one entry point (hand-wired app, no DI ceremony).
class AlertsRepository(private val context: Context) {
    private val enabledKey = booleanPreferencesKey("alertsEnabled")
    private val json = Json { ignoreUnknownKeys = true }

    // The state the last announced evaluation left — what StandingAlerts
    // compares against (FR21a). A plain JSON file rather than DataStore: a
    // debuggable build can inspect and induce transitions via run-as (the
    // DoD's induced-transition test). Two workers write it, the standing
    // alerts' and the live status', and both wait for the network, so they
    // often run together: every read-decide-write goes through `baselineLock`.
    private val baselineFile = File(context.filesDir, "alert-baseline.json")
    private val baselineLock = Mutex()

    suspend fun isEnabled(): Boolean =
        context.alertsDataStore.data.first()[enabledKey] ?: false

    // Enabling schedules the periodic evaluation; disabling cancels it and
    // drops the baseline, so a later re-enable starts silent (first run has
    // nothing to compare against — by the rules, nothing alerts).
    suspend fun setEnabled(enabled: Boolean) {
        context.alertsDataStore.edit { it[enabledKey] = enabled }
        val workManager = WorkManager.getInstance(context)
        val connected = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        if (enabled) {
            // One immediate evaluation establishes the baseline at the moment
            // of opt-in — without it, a lift breaking before the first
            // periodic run (up to 30 minutes out) would never alert: the
            // first evaluation is silent by the rules (nothing to compare
            // against), and it would swallow the transition as a fact.
            workManager.enqueueUniqueWork(
                DisruptionAlertsWorker.UNIQUE_NAME + "-now",
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<DisruptionAlertsWorker>()
                    .setConstraints(connected)
                    .build(),
            )
            // KEEP: re-enabling must not reset the cadence a running chain
            // already has.
            workManager.enqueueUniquePeriodicWork(
                DisruptionAlertsWorker.UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<DisruptionAlertsWorker>(
                    RefreshInterval.MINUTES.toLong(),
                    TimeUnit.MINUTES,
                )
                    .setConstraints(connected)
                    .build(),
            )
        } else {
            workManager.cancelUniqueWork(DisruptionAlertsWorker.UNIQUE_NAME)
            workManager.cancelUniqueWork(DisruptionAlertsWorker.UNIQUE_NAME + "-now")
            clearBaseline()
        }
    }

    // Null when there is none yet, or the file is unreadable: the next check
    // then seeds silently. A file of an older build holds the favorites list
    // itself; it is read as the state that list implies.
    suspend fun baseline(): AlertBaseline? = withContext(Dispatchers.IO) {
        runCatching {
            val text = baselineFile.readText()
            runCatching { json.decodeFromString<AlertBaseline>(text) }
                .getOrElse { AlertBaseline.of(json.decodeFromString<List<MonitoredElevator>>(text)) }
        }.getOrNull()
    }

    // Written beside the file and moved over it: a write cut short leaves the
    // old baseline, never half a file that reads as "none" and makes the next
    // check seed silently, swallowing a breakdown. A failed write keeps the old
    // baseline as well; the next check then announces the same change again
    // rather than not at all.
    suspend fun saveBaseline(baseline: AlertBaseline) = withContext(Dispatchers.IO) {
        runCatching {
            val pending = File(baselineFile.parentFile, baselineFile.name + ".tmp")
            pending.writeText(json.encodeToString(baseline))
            Files.move(
                pending.toPath(),
                baselineFile.toPath(),
                StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING,
            )
        }
        Unit
    }

    // A change the live status already announced (LiveStatusWorker): it moves
    // the baseline, also in the service break, so it is not announced twice.
    // Nothing while the alerts are off: there is no baseline to keep then.
    suspend fun markAnnounced(elevators: List<MonitoredElevator>) = withBaseline { baseline ->
        if (isEnabled()) StandingAlerts.advance(baseline, elevators).baseline?.let { saveBaseline(it) }
        Unit
    }

    // One check at a time: `block` gets the baseline, decides, announces and
    // saves (saveBaseline) while no other check can read or write it.
    suspend fun <T> withBaseline(block: suspend (AlertBaseline?) -> T): T =
        baselineLock.withLock { block(baseline()) }

    private suspend fun clearBaseline() = baselineLock.withLock {
        withContext(Dispatchers.IO) {
            baselineFile.delete()
            Unit
        }
    }
}
