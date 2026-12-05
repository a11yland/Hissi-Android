package com.a11yland.hissi.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.hours

// Ported from HissiTests/Tests/StatusExpiryTests.swift (FR14a), without the
// timeline cases: Glance has no scheduled entries.
class StatusExpiryTest {
    private val now: Instant = Instant.ofEpochSecond(1_800_000_000)
    private val limitMillis = RefreshInterval.statusExpiry.inWholeMilliseconds

    private fun elevator(name: String, isWorking: Boolean?, checkedAgoMillis: Long?) = MonitoredElevator(
        id = name,
        stationId = name,
        elevatorId = name,
        stationName = name,
        elevatorDescription = "",
        isWorking = isWorking,
        lastCheckedEpochMillis = checkedAgoMillis?.let { now.toEpochMilli() - it },
        statusSinceEpochMillis = if (isWorking == false) now.toEpochMilli() - 86_400_000 else null,
        stateExplanation = if (isWorking == false) "Außer Betrieb" else null,
    )

    @Test
    fun limitIsFourRefreshIntervals() {
        assertEquals(RefreshInterval.interval * 4, RefreshInterval.statusExpiry)
        assertEquals(2.hours, RefreshInterval.statusExpiry)
    }

    @Test
    fun freshStatusStays() {
        val fresh = elevator("A", true, limitMillis - 1000)
        assertFalse(StatusExpiry.isExpired(fresh, now))
        assertEquals(listOf(fresh), StatusExpiry.apply(listOf(fresh), now))
    }

    // An old all-clear is the case the rule exists for.
    @Test
    fun oldAllClearBecomesUnknown() {
        val old = listOf(elevator("A", true, limitMillis), elevator("B", true, limitMillis + 3_600_000))
        assertEquals(ElevatorSummary.Verdict.AllWorking, ElevatorSummary.of(old).verdict)
        assertEquals(ElevatorSummary.Verdict.Unknown, ElevatorSummary.of(StatusExpiry.apply(old, now)).verdict)
    }

    // An old disruption is just as unconfirmed — and its reason and "seit …"
    // go with it, they only describe the status.
    @Test
    fun oldDisruptionBecomesUnknownAndLosesItsDescription() {
        val expired = StatusExpiry.apply(listOf(elevator("A", false, limitMillis)), now).single()
        assertNull(expired.isWorking)
        assertNull(expired.stateExplanation)
        assertNull(expired.statusSinceEpochMillis)
        assertEquals(now.toEpochMilli() - limitMillis, expired.lastCheckedEpochMillis)
    }

    // Each elevator answers for its own check: a partly failed refresh must
    // not drag the freshly confirmed disruption down to unknown.
    @Test
    fun expiresPerElevator() {
        val mixed = listOf(elevator("A", false, 60_000), elevator("B", true, limitMillis + 60_000))
        val summary = ElevatorSummary.of(StatusExpiry.apply(mixed, now))
        assertEquals(ElevatorSummary.Verdict.Broken, summary.verdict)
        assertEquals(1, summary.brokenCount)
        assertEquals(1, summary.unknownCount)
    }

    @Test
    fun unknownAndUncheckedAreLeftAlone() {
        val unknown = elevator("A", null, limitMillis * 10)
        val unchecked = elevator("B", true, null)
        assertFalse(StatusExpiry.isExpired(unknown, now))
        assertFalse(StatusExpiry.isExpired(unchecked, now))
        assertEquals(listOf(unknown, unchecked), StatusExpiry.apply(listOf(unknown, unchecked), now))
    }

    // A check time ahead of the clock (clock change) is not old.
    @Test
    fun checkInTheFutureIsNotExpired() {
        assertFalse(StatusExpiry.isExpired(elevator("A", true, -600_000), now))
    }
}
