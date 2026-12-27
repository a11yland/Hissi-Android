package com.a11yland.hissi.alerts

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.a11yland.hissi.HissiApplication
import com.a11yland.hissi.core.DisruptionAlert
import com.a11yland.hissi.data.FavoritesRefresher

// The check behind a running live status (FR21): every 15 minutes, also when
// the standing alerts are off. Refreshes the favorites over the shared path,
// alerts on a real transition — at night too, the user asked for this trip —
// and redraws the notification or ends the live status.
class LiveStatusWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as HissiApplication).container
        val live = container.liveStatus
        // The unique work is cancelled on stop; this guard only covers a run
        // already in flight.
        if (live.session.value == null) return Result.success()

        val refreshed = runCatching { FavoritesRefresher.refreshAll(container) }.getOrNull()
        if (refreshed == null) {
            // Nothing new to show, but the end time may have come and the
            // status may be overdue by now.
            live.present(container.favorites.load())
            return Result.retry()
        }
        container.reloadWidgets()

        DisruptionAlert.transition(live.baseline(), refreshed.elevators)?.let {
            AlertNotifications.post(applicationContext, it)
        }
        live.saveBaseline(refreshed.elevators)
        // What the live status announced counts as announced for the standing
        // alerts as well, so a change is reported once — also in the service
        // break, where their own check does not move the baseline.
        if (container.alerts.isEnabled()) container.alerts.markAnnounced(refreshed.elevators)
        live.present(refreshed.elevators)
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "live-status"
    }
}
