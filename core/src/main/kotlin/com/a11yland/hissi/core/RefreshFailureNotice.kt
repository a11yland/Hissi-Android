package com.a11yland.hissi.core

import java.time.Instant

// What the favorites list says while a refresh could not reach some or all
// favorites: they keep the status they showed (CatalogCache.equipment answers
// a failed request for no one), so the notice names how many are affected and
// how old their status is — rather than a bare "something failed". Pure and
// unit-tested; the app words it from its string resources and draws it as a
// fixed card above the list. Ported from `Shared/RefreshFailureNotice.swift`.
data class RefreshFailureNotice(
    val failedCount: Int,
    val totalCount: Int,
    // The oldest poll time among the failed favorites — the age of the
    // oldest status still on screen. Null when none of them ever had one.
    val lastChecked: Instant?,
) {
    // Every favorite failed: "Aktualisierung fehlgeschlagen" instead of a count.
    val allFailed: Boolean get() = failedCount == totalCount

    companion object {
        // Null when nothing failed (or the failed favorites are gone meanwhile).
        fun of(elevators: List<MonitoredElevator>, failedIds: Set<String>): RefreshFailureNotice? {
            val failed = elevators.filter { it.id in failedIds }
            if (failed.isEmpty()) return null
            return RefreshFailureNotice(
                failedCount = failed.size,
                totalCount = elevators.size,
                lastChecked = failed.mapNotNull { it.lastChecked }.minOrNull(),
            )
        }

        // The favorites to mark "Nicht aktualisiert" in their rows (FR10,
        // a11yland/Hissi#31): the notice says that and how much failed, the
        // mark says where. Each mark goes with the next refresh that reaches
        // its elevator — `failedIds` is replaced by every refresh.
        fun notUpdatedIds(elevators: List<MonitoredElevator>, failedIds: Set<String>): Set<String> =
            elevators.mapTo(mutableSetOf()) { it.id }.apply { retainAll(failedIds) }

        // Whether this refresh should announce the notice: when it appears,
        // and after every refresh the user asked for (the pull needs an
        // answer). A routine poll that fails again while the notice stands
        // stays silent — offline, that would otherwise repeat every 30
        // minutes and on every return to the app.
        fun shouldAnnounce(notice: RefreshFailureNotice?, wasShown: Boolean, requestedByUser: Boolean): Boolean =
            notice != null && (!wasShown || requestedByUser)
    }
}
