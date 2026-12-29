package com.a11yland.hissi.alerts

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.a11yland.hissi.HissiApplication
import kotlinx.coroutines.launch

// The two events of a live status that arrive without a check: the user
// stops it from the notification (its action, or by dismissing it), and the
// alarm that marks it as possibly out of date (FR21b).
class LiveStatusReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val container = (context.applicationContext as HissiApplication).container
        val pending = goAsync()
        container.appScope.launch {
            try {
                when (intent.action) {
                    ACTION_STOP -> container.liveStatus.stop()
                    ACTION_OVERDUE -> container.liveStatus.present(container.favorites.load())
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val ACTION_STOP = "com.a11yland.hissi.LIVE_STATUS_STOP"
        const val ACTION_OVERDUE = "com.a11yland.hissi.LIVE_STATUS_OVERDUE"
    }
}
