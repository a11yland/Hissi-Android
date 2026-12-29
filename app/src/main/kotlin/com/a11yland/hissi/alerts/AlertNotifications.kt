package com.a11yland.hissi.alerts

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.res.Resources
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.a11yland.hissi.MainActivity
import com.a11yland.hissi.R
import com.a11yland.hissi.core.DisruptionAlert

// One channel, one notification id: the shade shows the latest transition,
// not a history — the app itself is the history. :core's German alert
// vocabulary maps onto string resources here so it follows the app language.
object AlertNotifications {
    private const val CHANNEL_ID = "disruption-alerts"
    private const val NOTIFICATION_ID = 1

    fun post(context: Context, alert: DisruptionAlert) {
        val manager = NotificationManagerCompat.from(context)
        // Covers the runtime permission (33+) and the app-level toggle alike;
        // the worker keeps evaluating either way, so the baseline stays
        // truthful for when notifications come back.
        if (!manager.areNotificationsEnabled()) return
        ensureChannel(context)

        val title = alertTitle(context.resources, alert)
        val body = alertBody(context.resources, alert)

        val tapIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            // The themed-icon layer doubles as the status-bar glyph — same
            // silhouette the launcher shows, already monochrome.
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(tapIntent)
            .setAutoCancel(true)
            .build()
        // The permission can be revoked between the check above and here.
        // An explicit catch, not runCatching: lint (MissingPermission) only
        // accepts a handled SecurityException.
        try {
            manager.notify(NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
    }

    // Idempotent; re-registering also refreshes the localized channel name
    // after a language change.
    private fun ensureChannel(context: Context) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.alerts_title),
                NotificationManager.IMPORTANCE_DEFAULT,
            ),
        )
    }
}

// DisruptionAlert's title and body over string resources (the :core literals
// are the German test vocabulary). Shared with the in-app announcement after a
// refresh, so the app says what the notification would. Resources rather
// than a Context: the app passes LocalResources, which follows a
// configuration change (lint LocalContextGetResourceValueCall).
internal fun alertTitle(resources: Resources, alert: DisruptionAlert): String = when (alert) {
    is DisruptionAlert.Broke -> resources.getString(R.string.alert_broke_title)
    is DisruptionAlert.Repaired -> resources.getString(R.string.alert_repaired_title)
}

internal fun alertBody(resources: Resources, alert: DisruptionAlert): String = when (alert) {
    is DisruptionAlert.Broke -> withOthers(resources, alert.station, alert.count)
    is DisruptionAlert.Repaired -> withOthers(resources, alert.station, alert.count)
}

private fun withOthers(resources: Resources, station: String, count: Int): String =
    if (count > 1) resources.getString(R.string.alert_and_more, station, count - 1) else station
