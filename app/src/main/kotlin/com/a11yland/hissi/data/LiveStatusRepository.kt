package com.a11yland.hissi.data

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.a11yland.hissi.alerts.LiveStatusNotifications
import com.a11yland.hissi.alerts.LiveStatusWorker
import com.a11yland.hissi.core.LiveStatusMode
import com.a11yland.hissi.core.LiveStatusPhase
import com.a11yland.hissi.core.LiveStatusRules
import com.a11yland.hissi.core.LiveStatusSession
import com.a11yland.hissi.core.LiveStatusState
import com.a11yland.hissi.core.MonitoredElevator
import com.a11yland.hissi.core.RefreshInterval
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// The live status the user starts for a trip (FR21): the running session,
// the checks that follow from it and the baseline its alerts compare
// against. Persistence, scheduling and the notification live together because
// they must never diverge — start and stop are the entry points, as
// setEnabled is in AlertsRepository. The Android counterpart of the iOS
// LiveStatusController; the rules are LiveStatusRules in :core.
class LiveStatusRepository(
    private val context: Context,
    private val favorites: FavoritesRepository,
) {
    @Serializable
    private data class Stored(
        val session: LiveStatusSession,
        // The favorites as of the last check — what DisruptionAlert.transition
        // diffs against while the live status runs.
        val baseline: List<MonitoredElevator> = emptyList(),
    )

    private val json = Json { ignoreUnknownKeys = true }

    // A plain file like the alerts' baseline: small, and the receiver and the
    // worker read it without a DataStore of their own. Not backed up.
    private val file = File(context.filesDir, "live-status.json")

    // Read once, synchronously: a few hundred bytes, and the bell must not
    // flash "nothing on" before an asynchronous load says otherwise.
    private var stored: Stored? =
        runCatching { json.decodeFromString<Stored>(file.readText()) }.getOrNull()

    private val _session = MutableStateFlow(stored?.session)
    val session: StateFlow<LiveStatusSession?> = _session.asStateFlow()

    // Shows the stored favorites at once — the app refreshed them when it
    // came to the front — and starts the checks: one now, then every 15
    // minutes. No foreground service: the notification is posted by the
    // checks, not kept alive by a process.
    suspend fun start(mode: LiveStatusMode) {
        val current = favorites.load()
        if (!LiveStatusRules.canStart(mode, current)) return
        save(Stored(LiveStatusSession(mode, System.currentTimeMillis()), baseline = current))

        val workManager = WorkManager.getInstance(context)
        val connected = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
        workManager.enqueueUniqueWork(
            LiveStatusWorker.UNIQUE_NAME + "-now",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<LiveStatusWorker>().setConstraints(connected).build(),
        )
        // The first periodic run would come at once as well; the delay leaves
        // it to the one-time check above.
        workManager.enqueueUniquePeriodicWork(
            LiveStatusWorker.UNIQUE_NAME,
            ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
            PeriodicWorkRequestBuilder<LiveStatusWorker>(
                RefreshInterval.LIVE_STATUS_MINUTES.toLong(),
                TimeUnit.MINUTES,
            )
                .setInitialDelay(RefreshInterval.LIVE_STATUS_MINUTES.toLong(), TimeUnit.MINUTES)
                .setConstraints(connected)
                .build(),
        )
        present(current)
    }

    suspend fun stop() {
        val workManager = WorkManager.getInstance(context)
        workManager.cancelUniqueWork(LiveStatusWorker.UNIQUE_NAME)
        workManager.cancelUniqueWork(LiveStatusWorker.UNIQUE_NAME + "-now")
        LiveStatusNotifications.cancelOverdueAlarm(context)
        LiveStatusNotifications.cancel(context)
        save(null)
    }

    // Draws the notification for these favorites, or ends the live status
    // when its rule says so. Called after every check, by the overdue alarm
    // and after the app's own refresh, so every path shows the same.
    suspend fun present(elevators: List<MonitoredElevator>) {
        val session = _session.value ?: return
        val state = LiveStatusState.of(elevators)
        val now = System.currentTimeMillis()
        when (val phase = LiveStatusRules.phase(session, state, now)) {
            LiveStatusPhase.ENDED -> stop()
            LiveStatusPhase.LIVE, LiveStatusPhase.OUTDATED -> {
                LiveStatusNotifications.post(context, session, state, phase, now)
                // No code runs when a check fails to come (FR21b): the alarm
                // set with every check redraws the notification as possibly
                // out of date once the next one is overdue.
                if (phase == LiveStatusPhase.LIVE) {
                    LiveStatusNotifications.scheduleOverdueAlarm(
                        context,
                        LiveStatusRules.overdueAtEpochMillis(state.checkedAtEpochMillis),
                    )
                } else {
                    LiveStatusNotifications.cancelOverdueAlarm(context)
                }
            }
        }
    }

    // Android removes the notification at the end time by itself
    // (setTimeoutAfter); the session is cleared when code next runs.
    suspend fun endIfDue() {
        val session = _session.value ?: return
        if (System.currentTimeMillis() >= session.endsAtEpochMillis) stop()
    }

    fun baseline(): List<MonitoredElevator> = stored?.baseline.orEmpty()

    suspend fun saveBaseline(elevators: List<MonitoredElevator>) {
        val current = stored ?: return
        save(current.copy(baseline = elevators))
    }

    private suspend fun save(value: Stored?) {
        stored = value
        _session.value = value?.session
        withContext(Dispatchers.IO) {
            runCatching {
                if (value == null) file.delete() else file.writeText(json.encodeToString(value))
            }
        }
    }
}
