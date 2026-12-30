package com.a11yland.hissi.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

// The rules of the live status (FR21, FR21b): when it ends, what it lists and
// when it has to mark itself as possibly out of date.
class LiveStatusTest {
    private val start = 1_800_000_000_000L

    private fun elevator(id: String, isWorking: Boolean?, checkedAt: Long? = start) = MonitoredElevator(
        id = id,
        stationId = "s-$id",
        elevatorId = id,
        stationName = "Station $id",
        elevatorDescription = "Aufzug $id",
        isWorking = isWorking,
        lastCheckedEpochMillis = checkedAt,
    )

    private fun trip() = LiveStatusSession(LiveStatusMode.TRIP, start)
    private fun permanent() = LiveStatusSession(LiveStatusMode.PERMANENT, start)
    private val tripEnd = start + 2.hours.inWholeMilliseconds

    @Test
    fun aTripEndsAfterTwoHoursAndThePermanentOneHasNoEnd() {
        assertEquals(tripEnd, trip().endsAtEpochMillis)
        assertNull(permanent().endsAtEpochMillis)
    }

    @Test
    fun aTripRunsUntilItsEndWhateverTheStatus() {
        val allWorking = LiveStatusState.of(listOf(elevator("a", true)))
        assertFalse(LiveStatusRules.shouldEnd(trip(), allWorking, tripEnd - 1))
        assertTrue(LiveStatusRules.shouldEnd(trip(), allWorking, tripEnd))
    }

    @Test
    fun thePermanentOneRunsOnWhateverTheStatus() {
        val muchLater = start + 1000.hours.inWholeMilliseconds
        for (isWorking in listOf(true, false, null)) {
            val state = LiveStatusState.of(listOf(elevator("a", isWorking)))
            assertFalse(LiveStatusRules.shouldEnd(permanent(), state, muchLater))
        }
        assertTrue(LiveStatusRules.shouldEnd(permanent(), LiveStatusState.of(emptyList()), start))
    }

    // 2026-12-30 is a Wednesday: 02:00 in Berlin lies in the service break,
    // 05:00 no longer does.
    @Test
    fun onlyThePermanentOneIsQuietInTheServiceBreak() {
        val night = Instant.parse("2026-12-30T01:00:00Z")
        val morning = Instant.parse("2026-12-30T04:00:00Z")
        assertTrue(LiveStatusRules.alertsAt(LiveStatusMode.TRIP, night))
        assertFalse(LiveStatusRules.alertsAt(LiveStatusMode.PERMANENT, night))
        assertTrue(LiveStatusRules.alertsAt(LiveStatusMode.PERMANENT, morning))
    }

    @Test
    fun withoutFavoritesItEndsAtOnce() {
        assertTrue(LiveStatusRules.shouldEnd(trip(), LiveStatusState.of(emptyList()), start))
    }

    @Test
    fun itStartsOnlyWithFavorites() {
        assertTrue(LiveStatusRules.canStart(listOf(elevator("a", true))))
        assertFalse(LiveStatusRules.canStart(emptyList()))
    }

    @Test
    fun rowsAreTheAffectedFavoritesBrokenFirstAndCapped() {
        val elevators = listOf(
            elevator("w", true),
            elevator("u1", null),
            elevator("b1", false),
            elevator("b2", false),
            elevator("u2", null),
            elevator("b3", false),
        )
        val state = LiveStatusState.of(elevators)
        assertEquals(listOf("b1", "b2", "b3", "u1"), state.rows.map { it.id })
        assertEquals(1, state.hiddenRowCount)
    }

    @Test
    fun anAllClearHasNoRows() {
        val state = LiveStatusState.of(listOf(elevator("a", true)))
        assertTrue(state.rows.isEmpty())
        assertEquals(0, state.hiddenRowCount)
    }

    // The check time is the favorites' own, never "now".
    @Test
    fun checkedAtIsTheNewestCheckOfTheFavorites() {
        val state = LiveStatusState.of(listOf(elevator("a", true, start), elevator("b", true, start + 5)))
        assertEquals(start + 5, state.checkedAtEpochMillis)
        assertNull(LiveStatusState.of(listOf(elevator("a", null, checkedAt = null))).checkedAtEpochMillis)
    }

    @Test
    fun aCheckIsOverdueAfterTwoCycles() {
        val state = LiveStatusState.of(listOf(elevator("a", false)))
        val overdue = start + 30.minutes.inWholeMilliseconds
        assertEquals(overdue, LiveStatusRules.overdueAtEpochMillis(state.checkedAtEpochMillis))
        assertEquals(LiveStatusPhase.LIVE, LiveStatusRules.phase(trip(), state, overdue - 1))
        assertEquals(LiveStatusPhase.OUTDATED, LiveStatusRules.phase(trip(), state, overdue))
    }

    @Test
    fun aStatusThatWasNeverCheckedIsOutdated() {
        val state = LiveStatusState.of(listOf(elevator("a", null, checkedAt = null)))
        assertEquals(LiveStatusPhase.OUTDATED, LiveStatusRules.phase(trip(), state, start))
    }

    // The end outranks the out-of-date marker.
    @Test
    fun afterTheEndThePhaseIsEnded() {
        val state = LiveStatusState.of(listOf(elevator("a", false)))
        assertEquals(LiveStatusPhase.ENDED, LiveStatusRules.phase(trip(), state, tripEnd))
    }
}
