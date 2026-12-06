package com.a11yland.hissi.alerts

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build

// When the app was last force-stopped (epoch millis), 0 if never or unknown.
// A force-stop is what cancels the scheduled jobs; an ordinary process kill
// (low memory, AOSP's swipe from the recents) is reported under other reasons
// and leaves them alone. On the skins of an OemFamily a force-stop after the
// hint was dismissed is the sign that their autostart setting is missing.
// The system keeps only the most recent exits, and the record exists from
// API 30 on.
fun lastForceStop(context: Context): Long {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return 0L
    val activityManager = context.getSystemService(ActivityManager::class.java) ?: return 0L
    return runCatching {
        activityManager.getHistoricalProcessExitReasons(null, 0, 0)
            .filter { it.reason == ApplicationExitInfo.REASON_USER_REQUESTED }
            .maxOfOrNull { it.timestamp }
    }.getOrNull() ?: 0L
}
