package com.a11yland.hissi.core

// Which hint the alerts section shows under its toggle: one at a time, the
// most blocking first. Android only, no iOS counterpart — the iOS live status
// is user-started and shows its own state.
enum class AlertsHint {
    NONE,
    NOTIFICATIONS, // the permission is missing: nothing can arrive
    OEM_AUTOSTART, // an OemFamily device: its autostart manager may drop the job
    BATTERY, // not exempt from battery optimisation: alerts may arrive late
    ;

    companion object {
        // oemHintHiddenAt and installedAt are epoch millis, 0 for "never" and
        // "unknown". A hiding older than the installation came in with a
        // restored backup — on a new device the vendor setting is off again,
        // so it does not count.
        fun of(
            enabled: Boolean,
            notificationsAllowed: Boolean,
            oemFamily: OemFamily?,
            oemHintHiddenAt: Long,
            installedAt: Long,
            exemptFromBatteryOptimization: Boolean,
        ): AlertsHint = when {
            !enabled -> NONE
            !notificationsAllowed -> NOTIFICATIONS
            oemFamily != null && oemHintHiddenAt <= installedAt -> OEM_AUTOSTART
            !exemptFromBatteryOptimization -> BATTERY
            else -> NONE
        }
    }
}
