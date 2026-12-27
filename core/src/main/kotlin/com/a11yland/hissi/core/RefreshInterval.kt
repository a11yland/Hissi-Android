package com.a11yland.hissi.core

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/**
 * Refresh cadence shared by the app, the widget and the disruption-alert worker.
 *
 * Ported from `Shared/RefreshInterval.swift`.
 */
object RefreshInterval {
    const val MINUTES: Int = 30
    val interval: Duration = MINUTES.minutes

    // While a live status runs (FR21). 15 minutes is WorkManager's minimum
    // for periodic work; iOS asks for 10.
    const val LIVE_STATUS_MINUTES: Int = 15
    val liveStatus: Duration = LIVE_STATUS_MINUTES.minutes

    // A widget reload landing right after something else wrote the cache
    // (the app's refresh, a worker run) answers from it instead of fetching
    // again — otherwise every reload would repeat the same request.
    val cacheReuse: Duration = 90.seconds

    // How long a status stays presentable without a successful check before
    // the widgets show it as unknown (FR14a, StatusExpiry). Four cycles: the
    // system throttles widget updates well beyond the cadence, and a tighter
    // limit would read "unknown" in normal operation.
    const val STATUS_EXPIRY_INTERVALS: Int = 4
    val statusExpiry: Duration = interval * STATUS_EXPIRY_INTERVALS
}
