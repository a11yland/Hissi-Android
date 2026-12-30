package com.a11yland.hissi.alerts

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.a11yland.hissi.HissiApplication
import com.a11yland.hissi.core.DisruptionAlert
import com.a11yland.hissi.core.LiveStatusRules
import com.a11yland.hissi.data.FavoritesRefresher
import java.time.Instant

// The check behind a running live status (FR21): every 15 minutes, also when
// the standing alerts are off. Refreshes the favorites over the shared path,
// alerts on a real transition — LiveStatusRules.alertsAt says when it has to
// stay quiet — and redraws the notification or ends the live status.
class LiveStatusWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as HissiApplication).container
        val live = container.liveStatus
        // The unique work is cancelled on stop; this guard only covers a run
        // already in flight.
        val session = live.session.value ?: return Result.success()

        val refreshed = runCatching { FavoritesRefresher.refreshAll(container) }.getOrNull()
        if (refreshed == null) {
            // Nothing new to show, but the end time may have come and the
            // status may be overdue by now.
            live.present(container.favorites.load())
            return afterFailure(runAttemptCount)
        }
        container.reloadWidgets()

        // Quiet means both baselines stay as well: the first check after the
        // service break compares with the state from before it (FR21a).
        if (LiveStatusRules.alertsAt(session.mode, Instant.now())) {
            DisruptionAlert.transition(live.baseline(), refreshed.elevators)?.let {
                AlertNotifications.post(applicationContext, it)
            }
            live.saveBaseline(refreshed.elevators)
            // What the live status announced counts as announced for the
            // standing alerts as well, so a change is reported once — also in
            // the service break, where their own check does not move the
            // baseline.
            container.alerts.markAnnounced(refreshed.elevators)
        }
        live.present(refreshed.elevators)
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "live-status"

        // A failed check is retried soon, but only a few times: WorkManager
        // doubles the wait with every retry (30 s, 1 min, 2 min, up to
        // hours), and a retrying run holds back the next regular one. After
        // these the run ends, so the next check comes with the 15-minute
        // rhythm again instead of ever later during a long outage.
        internal const val MAX_RETRIES = 3

        internal fun afterFailure(runAttemptCount: Int): Result =
            if (runAttemptCount < MAX_RETRIES) Result.retry() else Result.success()
    }
}
