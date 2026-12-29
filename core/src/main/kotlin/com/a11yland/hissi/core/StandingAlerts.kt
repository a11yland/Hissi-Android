package com.a11yland.hissi.core

import java.time.Instant
import kotlinx.serialization.Serializable

// Standing disruption alerts (a11yland/Hissi#40, FR21a): the background check
// tells the user when a favorite breaks or is repaired, without a push server.
// Ported from the iOS `Shared/StandingAlerts.swift`; both apps are checked
// against `fixtures/standing_alerts.json`.
//
// The baseline is the state the app last announced, per elevator id. Only
// transitions against it alert; a standing disruption never repeats itself.
// The in-app announcement after a refresh keeps the plain `DisruptionAlert`
// transition, which diffs against the favorites on screen instead.
@Serializable
data class AlertBaseline(
    // The favorites the app knew (`known`) and the ones it announced as out of
    // service (`broken`).
    val known: Set<String>,
    val broken: Set<String>,
) {
    companion object {
        // Also the silent first check's seed: nothing was announced before, so
        // nothing the user has not been told about can count as news. Also
        // how an older build's stored favorites list is read.
        fun of(elevators: List<MonitoredElevator>): AlertBaseline = AlertBaseline(
            known = elevators.map { it.id }.toSet(),
            broken = elevators.filter { it.isWorking == false }.map { it.id }.toSet(),
        )
    }
}

object StandingAlerts {
    data class Evaluation(val alert: DisruptionAlert?, val baseline: AlertBaseline?)

    // Decides on one check: whether it alerts and the baseline to keep. The
    // service break (ServiceBreak, FR21a) is quiet and keeps the baseline, so a
    // break seen at 04:30 is neither announced nor remembered: the first check
    // after 05:00 compares with the state from before the break.
    fun evaluate(
        baseline: AlertBaseline?,
        current: List<MonitoredElevator>,
        now: Instant,
    ): Evaluation {
        if (ServiceBreak.contains(now)) return Evaluation(null, baseline)
        return advance(baseline, current)
    }

    // The comparison itself, whatever the time: what differs from the
    // baseline and the baseline that follows. A running live status uses it
    // directly — it alerts at night too (FR21a).
    fun advance(baseline: AlertBaseline?, current: List<MonitoredElevator>): Evaluation {
        if (baseline == null) return Evaluation(null, AlertBaseline.of(current))

        val currentIds = current.map { it.id }.toSet()
        val brokenNow = current.filter { it.isWorking == false }.map { it.id }.toSet()

        // A favorite added since the last check is not news, and neither is an
        // unknown reading (source failure): both only enter or stay as they were.
        val newlyBroken = current.filter {
            it.isWorking == false && it.id in baseline.known && it.id !in baseline.broken
        }
        val repaired = current.filter { it.isWorking == true && it.id in baseline.broken }

        // Bad news outranks good news; one alert per check.
        val alert = newlyBroken.firstOrNull()?.let { DisruptionAlert.Broke(it.stationName, newlyBroken.size) }
            ?: repaired.firstOrNull()?.let { DisruptionAlert.Repaired(it.stationName, repaired.size) }

        // A repair that is not announced is still a repair: it leaves `broken`
        // here, so the same elevator is not announced later either.
        val repairedIds = repaired.map { it.id }.toSet()
        val stillBroken = baseline.broken.intersect(currentIds) - repairedIds + brokenNow

        return Evaluation(alert, AlertBaseline(known = currentIds, broken = stillBroken))
    }
}
