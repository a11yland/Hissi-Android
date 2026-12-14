package com.a11yland.hissi.core

import java.time.Instant

/**
 * A status nobody has confirmed for too long is no longer a status (FR14a).
 *
 * Ported from `Shared/StatusExpiry.swift`. The widgets show no time (FR14)
 * and fall back to the stored statuses when a refresh fails — without this
 * rule the small tile would keep saying "OK" for hours while nothing reaches
 * the network, the false all-clear D3 rules out. Past the limit a known
 * status reads as unknown; the vocabulary for that already exists.
 *
 * The clock is `lastChecked` — the last *successful* poll (StatusMerge sets
 * it; a failed refresh keeps the old value) — not `lastUpdated`, which is the
 * source's own freshness and has its own warning (`isDataStale`, FR9).
 *
 * The nearby widget has no per-elevator check time and expires as a whole
 * by its last successful status request (FR19c, `applyNearby`).
 *
 * Pure, unit-tested; the widgets apply it when they render. The app's own
 * list doesn't: it shows "Geprüft vor …" instead (FR9). Unlike an iOS
 * timeline, Glance cannot schedule the flip ahead — a widget turns to
 * unknown on its next render, which the 30-minute update period triggers.
 */
object StatusExpiry {
    fun isExpired(elevator: MonitoredElevator, asOf: Instant): Boolean {
        // Unknown has nothing left to expire. A status without a check time
        // carries no evidence of its age either way and stays as it is.
        if (elevator.isWorking == null) return false
        val checked = elevator.lastCheckedEpochMillis ?: return false
        return isPastLimit(checked, asOf)
    }

    // The elevators as a surface may present them at `asOf`: expired ones
    // lose their status and everything that only describes it — a reason or
    // a "seit …" on an unknown status would be as stale as the status. Check
    // and source times stay, they are what the expiry is measured against.
    fun apply(elevators: List<MonitoredElevator>, asOf: Instant): List<MonitoredElevator> =
        elevators.map { elevator ->
            if (!isExpired(elevator, asOf)) {
                elevator
            } else {
                elevator.copy(
                    isWorking = null,
                    statusSinceEpochMillis = null,
                    stateExplanation = null,
                )
            }
        }

    // The nearby widget (FR19c). Its rows carry no check time per elevator,
    // so the clock is the last successful nearby status request: once that
    // is as old as the limit, every station reads as unknown — names,
    // distances and order stay. Unlike a favorite, no request time at all
    // counts as expired: the rows then carry nothing but the catalog
    // snapshot's statuses, which nobody confirmed for this widget (D3).
    fun isNearbyExpired(lastRequestEpochMillis: Long?, asOf: Instant): Boolean =
        lastRequestEpochMillis == null || isPastLimit(lastRequestEpochMillis, asOf)

    fun applyNearby(
        stations: List<NearbyStations.Station>,
        lastRequestEpochMillis: Long?,
        asOf: Instant,
    ): List<NearbyStations.Station> =
        if (isNearbyExpired(lastRequestEpochMillis, asOf)) NearbyStations.unconfirmed(stations) else stations

    // A time ahead of the clock (clock change) is not old.
    private fun isPastLimit(epochMillis: Long, asOf: Instant): Boolean =
        asOf.toEpochMilli() - epochMillis >= RefreshInterval.statusExpiry.inWholeMilliseconds
}
