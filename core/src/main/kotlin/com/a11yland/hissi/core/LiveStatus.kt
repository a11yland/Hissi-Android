package com.a11yland.hissi.core

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlinx.serialization.Serializable

// The "Live-Status" (FR21, FR21b): one running report over all favorites that
// the user starts for a trip — on Android an ongoing notification (a Live
// Update from Android 16), on iOS a Live Activity. Ported from the iOS
// `Shared/LiveStatus.swift`; everything here is pure, the notification side
// stays a thin shell in `:app` (`alerts/LiveStatus*.kt`).

// How a live status ends — chosen when the user starts it, fixed for its
// lifetime.
@Serializable
enum class LiveStatusMode {
    // "Für die Fahrt": runs until a fixed end time.
    TRIP,

    // "Bis alles wieder läuft": runs until no favorite is broken any more.
    UNTIL_REPAIRED,
    ;

    // Two hours cover a cross-town trip with changes. "Until repaired" gets a
    // cap of its own: iOS ends a Live Activity after some hours by itself,
    // Android would keep the notification for days.
    val maxDuration: Duration
        get() = when (this) {
            TRIP -> 2.hours
            UNTIL_REPAIRED -> 8.hours
        }
}

// A running live status as it is stored. Times are epoch millis, as in
// MonitoredElevator.
@Serializable
data class LiveStatusSession(
    val mode: LiveStatusMode,
    val startedAtEpochMillis: Long,
) {
    val endsAtEpochMillis: Long
        get() = startedAtEpochMillis + mode.maxDuration.inWholeMilliseconds
}

// What the notification shows: the aggregate verdict and the most urgent
// favorites. The rows are the elevators that are not working — broken first,
// then unknown; a working elevator is no news, so an all-clear carries none.
data class LiveStatusState(
    val summary: ElevatorSummary,
    val rows: List<MonitoredElevator>,
    // When the app last asked (MonitoredElevator.lastChecked semantics) —
    // taken from the elevators, not from "now": a state built when nothing
    // was polled (the start, a failed refresh) must not claim a fresh check.
    // Null when no favorite was ever checked.
    val checkedAtEpochMillis: Long?,
) {
    // Affected favorites beyond the row cap — the "+ n weitere" line.
    val hiddenRowCount: Int
        get() = maxOf(0, summary.brokenCount + summary.unknownCount - rows.size)

    companion object {
        // As many as an expanded notification shows without cutting text.
        const val MAX_ROWS = 4

        fun of(elevators: List<MonitoredElevator>): LiveStatusState = LiveStatusState(
            summary = ElevatorSummary.of(elevators),
            rows = ElevatorRanking.byUrgency(elevators)
                .filter { it.isWorking != true }
                .take(MAX_ROWS),
            checkedAtEpochMillis = elevators.mapNotNull { it.lastCheckedEpochMillis }.maxOrNull(),
        )
    }
}

// Where a running live status stands. Without a push server a check can be
// late and the end can pass before the app gets to remove the notification —
// both are said, never shown as a live, current status (FR21b).
enum class LiveStatusPhase {
    LIVE,

    // A check is overdue: the status shown may no longer hold.
    OUTDATED,

    // The end time has passed or the end rule holds.
    ENDED,
}

object LiveStatusRules {
    // Why a live status stops: its time is up, the news is good again, or
    // there is nothing left to report on.
    fun shouldEnd(session: LiveStatusSession, state: LiveStatusState, nowEpochMillis: Long): Boolean {
        if (state.summary.verdict == ElevatorSummary.Verdict.NoFavorites) return true
        if (nowEpochMillis >= session.endsAtEpochMillis) return true
        return session.mode == LiveStatusMode.UNTIL_REPAIRED &&
            state.summary.verdict == ElevatorSummary.Verdict.AllWorking
    }

    // "Until repaired" needs something to wait for: started with nothing
    // broken it would end at its first check.
    fun canStart(mode: LiveStatusMode, elevators: List<MonitoredElevator>): Boolean = when (mode) {
        LiveStatusMode.TRIP -> elevators.isNotEmpty()
        LiveStatusMode.UNTIL_REPAIRED -> elevators.any { it.isWorking == false }
    }

    // When a check counts as overdue: two live-status cycles after the last
    // one, as on iOS. A status that was never checked is overdue at once.
    fun overdueAtEpochMillis(checkedAtEpochMillis: Long?): Long =
        (checkedAtEpochMillis ?: 0L) + RefreshInterval.liveStatus.inWholeMilliseconds * 2

    fun phase(session: LiveStatusSession, state: LiveStatusState, nowEpochMillis: Long): LiveStatusPhase = when {
        shouldEnd(session, state, nowEpochMillis) -> LiveStatusPhase.ENDED
        nowEpochMillis >= overdueAtEpochMillis(state.checkedAtEpochMillis) -> LiveStatusPhase.OUTDATED
        else -> LiveStatusPhase.LIVE
    }
}
