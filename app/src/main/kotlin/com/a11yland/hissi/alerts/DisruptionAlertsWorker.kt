package com.a11yland.hissi.alerts

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.a11yland.hissi.HissiApplication
import com.a11yland.hissi.core.StandingAlerts
import com.a11yland.hissi.data.FavoritesRefresher
import java.time.Instant

// The periodic evaluation behind the disruption alerts: refresh all favorites
// over the shared path, compare against the last announced baseline, alert
// on real transitions only (StandingAlerts rules, quiet in the service break,
// FR21a), remember the new baseline. The Android counterpart of the iOS Live
// Activity's update ride on the background task — permanent instead of
// per-trip (docs/android-plan.md).
class DisruptionAlertsWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as HissiApplication).container
        val alerts = container.alerts
        // The unique work is cancelled on disable; this guard only covers a
        // run already in flight when the toggle flips.
        if (!alerts.isEnabled()) return Result.success()

        val refreshed = runCatching { FavoritesRefresher.refreshAll(container) }
            .getOrNull() ?: return Result.retry()
        // The refresh happened either way — the widget may as well show it
        // (mirrors the iOS background task's fan-out).
        container.reloadWidgets()

        // The service break is evaluated too, but silently and without moving
        // the baseline (StandingAlerts); a null baseline is kept as it is.
        // Read, decide, announce and save as one step: the live status' worker
        // moves the same baseline (AlertsRepository.withBaseline).
        alerts.withBaseline { baseline ->
            // Turned off while the refresh ran: the baseline is gone and stays
            // gone, so turning the alerts on again starts silent.
            if (!alerts.isEnabled()) return@withBaseline
            val evaluation = StandingAlerts.evaluate(baseline, refreshed.elevators, Instant.now())
            // While a live status runs it alerts itself (LiveStatusWorker), so a
            // change is announced once; the baseline moves either way.
            if (container.liveStatus.session.value == null) {
                evaluation.alert?.let { AlertNotifications.post(applicationContext, it) }
            }
            evaluation.baseline?.let { alerts.saveBaseline(it) }
        }
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "disruption-alerts"
    }
}
