package com.a11yland.hissi.core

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
    private fun untilRepaired() = LiveStatusSession(LiveStatusMode.UNTIL_REPAIRED, start)

    @Test
    fun aTripEndsAfterTwoHoursAndUntilRepairedAfterEightAtTheLatest() {
        assertEquals(start + 2.hours.inWholeMilliseconds, trip().endsAtEpochMillis)
        assertEquals(start + 8.hours.inWholeMilliseconds, untilRepaired().endsAtEpochMillis)
    }

    @Test
    fun aTripRunsUntilItsEndWhateverTheStatus() {
        val allWorking = LiveStatusState.of(listOf(elevator("a", true)))
        assertFalse(LiveStatusRules.shouldEnd(trip(), allWorking, trip().endsAtEpochMillis - 1))
        assertTrue(LiveStatusRules.shouldEnd(trip(), allWorking, trip().endsAtEpochMillis))
    }

    @Test
    fun untilRepairedEndsOnceNothingIsBroken() {
        val broken = LiveStatusState.of(listOf(elevator("a", false), elevator("b", true)))
        val repaired = LiveStatusState.of(listOf(elevator("a", true), elevator("b", true)))
        assertFalse(LiveStatusRules.shouldEnd(untilRepaired(), broken, start + 1))
        assertTrue(LiveStatusRules.shouldEnd(untilRepaired(), repaired, start + 1))
    }

    // Unknown is not good news: the live status keeps waiting.
    @Test
    fun untilRepairedKeepsRunningWhileAStatusIsUnknown() {
        val unknown = LiveStatusState.of(listOf(elevator("a", null), elevator("b", true)))
        assertFalse(LiveStatusRules.shouldEnd(untilRepaired(), unknown, start + 1))
    }

    @Test
    fun untilRepairedEndsAfterEightHoursEvenIfStillBroken() {
        val broken = LiveStatusState.of(listOf(elevator("a", false)))
        assertTrue(LiveStatusRules.shouldEnd(untilRepaired(), broken, untilRepaired().endsAtEpochMillis))
    }

    @Test
    fun withoutFavoritesItEndsAtOnce() {
        assertTrue(LiveStatusRules.shouldEnd(trip(), LiveStatusState.of(emptyList()), start))
    }

    @Test
    fun untilRepairedStartsOnlyWhileSomethingIsBroken() {
        val working = listOf(elevator("a", true), elevator("b", null))
        val broken = working + elevator("c", false)
        assertFalse(LiveStatusRules.canStart(LiveStatusMode.UNTIL_REPAIRED, working))
        assertTrue(LiveStatusRules.canStart(LiveStatusMode.UNTIL_REPAIRED, broken))
        assertTrue(LiveStatusRules.canStart(LiveStatusMode.TRIP, working))
        assertFalse(LiveStatusRules.canStart(LiveStatusMode.TRIP, emptyList()))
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
        assertEquals(LiveStatusPhase.ENDED, LiveStatusRules.phase(trip(), state, trip().endsAtEpochMillis))
    }
}
