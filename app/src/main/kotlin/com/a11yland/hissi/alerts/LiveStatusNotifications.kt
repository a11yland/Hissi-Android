package com.a11yland.hissi.alerts

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.a11yland.hissi.MainActivity
import com.a11yland.hissi.R
import com.a11yland.hissi.core.ElevatorSummary
import com.a11yland.hissi.core.LiveStatusPhase
import com.a11yland.hissi.core.LiveStatusSession
import com.a11yland.hissi.core.LiveStatusState
import java.util.Date

// The live status as the user sees it (FR21): one ongoing notification with
// the overall status and the most urgent favorites. From Android 16 it asks
// to be a Live Update, which wants a standard style, no custom layout, no
// colorization and a way to stop it — only the one with an end time: a Live
// Update is for something with an end, not for a chip that never goes; where the user turns the promotion off,
// and below Android 16, it is an ordinary ongoing notification. A channel of
// its own, silent: the alert on a change comes from AlertNotifications.
object LiveStatusNotifications {
    private const val CHANNEL_ID = "live-status"
    internal const val NOTIFICATION_ID = 2
    private const val REQUEST_OPEN = 20
    private const val REQUEST_STOP = 21
    private const val REQUEST_OVERDUE = 22

    fun post(
        context: Context,
        session: LiveStatusSession,
        state: LiveStatusState,
        phase: LiveStatusPhase,
        nowEpochMillis: Long,
    ) {
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        ensureChannel(context)

        val timeFormat = DateFormat.getTimeFormat(context)
        val time = { millis: Long -> timeFormat.format(Date(millis)) }
        val resources = context.resources
        val checked = liveStatusCheckLine(resources, state, phase, time)
        val stop = stopIntent(context)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(liveStatusTitle(resources, state.summary, phase))
            .setContentText(checked)
            .setStyle(
                NotificationCompat.BigTextStyle()
                    .bigText(liveStatusText(resources, session, state, phase, time)),
            )
            .setContentIntent(
                PendingIntent.getActivity(
                    context,
                    REQUEST_OPEN,
                    Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
            .addAction(0, resources.getString(R.string.live_status_stop), stop)
            // Android 14 lets the user swipe an ongoing notification away;
            // the next check would bring it back. Dismissing it stops it.
            .setDeleteIntent(stop)
            .setOngoing(true)
            .setRequestPromotedOngoing(session.endsAtEpochMillis != null)
            .setOnlyAlertOnce(true)
            .setShowWhen(false)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            // It is what the user asked to see on the lock screen.
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // The end needs no running app: Android removes the notification
            // at the end time (FR21b).
            .apply {
                session.endsAtEpochMillis?.let { setTimeoutAfter((it - nowEpochMillis).coerceAtLeast(1L)) }
            }
            .build()
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    fun cancel(context: Context) {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    // Inexact and not waking the device: the marker only matters when
    // someone looks, and a pending alarm fires as soon as the device wakes.
    fun scheduleOverdueAlarm(context: Context, atEpochMillis: Long) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        alarms.set(AlarmManager.RTC, atEpochMillis, overdueIntent(context))
    }

    fun cancelOverdueAlarm(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(overdueIntent(context))
    }

    private fun stopIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_STOP,
        Intent(context, LiveStatusReceiver::class.java).setAction(LiveStatusReceiver.ACTION_STOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun overdueIntent(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST_OVERDUE,
        Intent(context, LiveStatusReceiver::class.java).setAction(LiveStatusReceiver.ACTION_OVERDUE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    // Low importance: it appears without a sound. Idempotent; re-registering
    // refreshes the localized name after a language change.
    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.live_status_channel),
                NotificationManager.IMPORTANCE_LOW,
            ),
        )
    }
}

// The texts over string resources, apart from the notification so a test can
// read them. `time` formats a moment as the device shows times.

// The title is often all that shows (status bar chip, lock screen, always-on
// display), so once a check is overdue it says so itself, in front, where a
// cut-off title keeps it: an old "Alle in Betrieb" never stands alone (FR21b).
internal fun liveStatusTitle(resources: Resources, summary: ElevatorSummary, phase: LiveStatusPhase): String {
    val status = when (summary.verdict) {
        ElevatorSummary.Verdict.NoFavorites -> resources.getString(R.string.no_favorites_title)
        ElevatorSummary.Verdict.Broken -> resources.getString(R.string.summary_broken, summary.brokenCount)
        ElevatorSummary.Verdict.Unknown -> resources.getString(R.string.summary_unknown, summary.unknownCount)
        ElevatorSummary.Verdict.AllWorking -> resources.getString(R.string.all_working)
        ElevatorSummary.Verdict.AwaitingSync -> resources.getString(R.string.status_unknown)
    }
    return if (phase == LiveStatusPhase.OUTDATED) {
        resources.getString(R.string.live_status_title_outdated, status)
    } else {
        status
    }
}

// Always names the check time, never a bare status (FR21b): "Stand 14:32",
// with "möglicherweise veraltet" once a check is overdue.
internal fun liveStatusCheckLine(
    resources: Resources,
    state: LiveStatusState,
    phase: LiveStatusPhase,
    time: (Long) -> String,
): String {
    val checkedAt = state.checkedAtEpochMillis
        ?: return resources.getString(R.string.live_status_never_checked)
    return resources.getString(
        if (phase == LiveStatusPhase.OUTDATED) R.string.live_status_checked_outdated else R.string.live_status_checked,
        time(checkedAt),
    )
}

internal fun liveStatusEndLine(resources: Resources, session: LiveStatusSession, time: (Long) -> String): String =
    session.endsAtEpochMillis?.let { resources.getString(R.string.live_status_ends_at, time(it)) }
        ?: resources.getString(R.string.live_status_ends_when_stopped)

// The expanded text: one line per affected favorite, station first, then
// the check time and the end.
internal fun liveStatusText(
    resources: Resources,
    session: LiveStatusSession,
    state: LiveStatusState,
    phase: LiveStatusPhase,
    time: (Long) -> String,
): String = buildList {
    for (row in state.rows) {
        add(
            resources.getString(
                R.string.live_status_row,
                row.stationName,
                row.elevatorDescription,
                resources.getString(if (row.isWorking == false) R.string.status_broken else R.string.status_unknown),
            ),
        )
    }
    if (state.hiddenRowCount > 0) {
        add(resources.getQuantityString(R.plurals.live_status_more, state.hiddenRowCount, state.hiddenRowCount))
    }
    add(liveStatusCheckLine(resources, state, phase, time))
    add(liveStatusEndLine(resources, session, time))
}.joinToString("\n")
