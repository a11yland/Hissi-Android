package com.a11yland.hissi.core

import java.time.Duration
import java.time.Instant

// Past disruptions of one elevator (FR27, a11yland/Hissi#39): the rules that
// turn its raw status spans into what the elevator detail shows. Pure; ported
// from `Shared/DisruptionHistory.swift`, both tested against
// `fixtures/disruption_history.json`.
//
// The rules apply in the issue's order: window, merge, service break, minimum
// length, union. A running span ends at `now` for all arithmetic. The texts
// are not here: the dates and the German/English wording are the UI's
// (string resources), so this file only carries the numbers.
//
// A span without an end, or with a planned end still ahead, is not always
// running: the source leaves some open after the elevator was repaired
// (AccessibilityCloudClient.currentSpan). It runs only while it is the
// elevator's newest span and the elevator is not reported as working.
// Otherwise its real end is not on record; it is left out and counts as a
// gap, never as a guess (D3).
object DisruptionHistory {
    val window: Duration = Duration.ofDays(90)

    // Out-of-service spans less than this far apart are one disruption.
    val mergeGap: Duration = Duration.ofHours(1)

    // A disruption shorter than this does not count.
    val minimum: Duration = Duration.ofHours(1)

    enum class Status { OUT_OF_SERVICE, UNKNOWN }

    // One raw span as the source reports it. `end` null: no end on record.
    data class Span(val status: Status, val start: Instant, val end: Instant?)

    // One counted disruption, real start and end. `end` null: still running.
    data class Disruption(val start: Instant, val end: Instant?)

    // `disruptions` newest first; `total` the union of them, clipped to the window.
    data class Summary(val disruptions: List<Disruption>, val total: Duration) {
        val count: Int get() = disruptions.size
    }

    sealed interface Display {
        // `unknown` in the window but no disruption: the section is left out.
        data object Hidden : Display

        // No disruption and no `unknown`: the good case.
        data object Clear : Display

        data class Disruptions(val summary: Summary) : Display
    }

    // Whole days and hours of a duration, rounded down to whole hours. The UI
    // writes "2 Tage 4 Stunden", "1 Tag", "5 Stunden" and picks the plural
    // forms from these numbers (string resources, not here).
    data class Parts(val days: Int, val hours: Int)

    fun parts(duration: Duration): Parts {
        val hours = maxOf(0L, duration.toHours()).toInt()
        return Parts(days = hours / 24, hours = hours % 24)
    }

    // An out-of-service span with its end resolved to `now` while running.
    private data class Period(val start: Instant, val end: Instant, val isRunning: Boolean)

    // The rules, in the issue's order. Pure and unit-tested. `isWorking` is
    // the elevator's current status, null when unknown.
    fun evaluate(spans: List<Span>, isWorking: Boolean? = null, now: Instant): Display {
        val windowStart = now.minus(window)
        // The newest start on record: a span not yet ended that began before
        // it has been superseded.
        val newestStart = spans.map { it.start }.filter { !it.isAfter(now) }.maxOrNull()
        var unknownSeen = false
        val periods = mutableListOf<Period>()
        for (span in spans) {
            // Rule 1 and the window: only spans that overlap it matter, and
            // `unknown` never counts, it only sets the flag.
            val isRunning = span.end == null || span.end.isAfter(now)
            val end = if (isRunning) now else checkNotNull(span.end)
            if (!span.start.isBefore(now) || !end.isAfter(windowStart)) continue
            when (span.status) {
                Status.UNKNOWN -> unknownSeen = true
                Status.OUT_OF_SERVICE -> {
                    // Not ended on record, but a newer span or a working elevator
                    // says it is over: when, nobody knows. A gap, like `unknown`.
                    val superseded = newestStart != null && newestStart.isAfter(span.start)
                    if (isRunning && (isWorking == true || superseded)) {
                        unknownSeen = true
                    } else {
                        periods += Period(span.start, end, isRunning)
                    }
                }
            }
        }

        // Rule 2: overlapping or less than an hour apart is one disruption.
        // Rule 3: a disruption inside the service break does not count.
        // Rule 4: a disruption shorter than an hour does not count.
        val remaining = merge(periods.sortedBy { it.start }).filter { period ->
            !ServiceBreak.covers(period.start, period.end) &&
                Duration.between(period.start, period.end) >= minimum
        }

        if (remaining.isEmpty()) return if (unknownSeen) Display.Hidden else Display.Clear
        val disruptions = remaining
            .map { Disruption(start = it.start, end = if (it.isRunning) null else it.end) }
            .sortedByDescending { it.start }
        // Rule 5: the union of the remaining periods, clipped to the window.
        val total = unionLength(remaining.map { maxOf(it.start, windowStart) to it.end })
        return Display.Disruptions(Summary(disruptions, total))
    }

    // Sorted by start. Rule 2: a period that overlaps the previous one or
    // starts less than `mergeGap` after it joins it. A merged period is
    // running when any of its spans is — its end is then `now`.
    private fun merge(sorted: List<Period>): List<Period> {
        val merged = mutableListOf<Period>()
        for (period in sorted) {
            val last = merged.lastOrNull()
            if (last != null && Duration.between(last.end, period.start) < mergeGap) {
                merged[merged.lastIndex] = Period(
                    start = last.start,
                    end = maxOf(last.end, period.end),
                    isRunning = last.isRunning || period.isRunning,
                )
            } else {
                merged += period
            }
        }
        return merged
    }

    // Total length of the intervals, counting overlaps once.
    private fun unionLength(intervals: List<Pair<Instant, Instant>>): Duration {
        var total = Duration.ZERO
        var open: Pair<Instant, Instant>? = null
        for ((start, end) in intervals.sortedBy { it.first }) {
            if (end <= start) continue
            val current = open
            if (current != null && start <= current.second) {
                open = current.first to maxOf(current.second, end)
            } else {
                if (current != null) total = total.plus(Duration.between(current.first, current.second))
                open = start to end
            }
        }
        open?.let { total = total.plus(Duration.between(it.first, it.second)) }
        return total
    }
}
