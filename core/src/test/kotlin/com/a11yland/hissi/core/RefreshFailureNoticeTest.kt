package com.a11yland.hissi.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// The notice the favorites list shows while a refresh couldn't reach some
// favorites. Ported from `RefreshFailureNoticeTests.swift`; the wording lives
// in the app's string resources, so these tests pin the numbers behind it.
class RefreshFailureNoticeTest {
    private val now: Instant = Instant.ofEpochSecond(1_800_000_000)

    private fun elevator(id: String, checkedMinutesAgo: Long?) = MonitoredElevator(
        id = id, stationId = id, elevatorId = "1",
        stationName = id, elevatorDescription = "",
        isWorking = true,
        lastCheckedEpochMillis = checkedMinutesAgo?.let { now.minusSeconds(it * 60).toEpochMilli() },
    )

    @Test
    fun nothingFailedShowsNothing() {
        assertNull(RefreshFailureNotice.of(listOf(elevator("a", 5)), emptySet()))
    }

    // A favorite removed meanwhile no longer counts.
    @Test
    fun failedIdsOfRemovedFavoritesShowNothing() {
        assertNull(RefreshFailureNotice.of(listOf(elevator("a", 5)), setOf("gone")))
    }

    @Test
    fun allFailedNamesTheOldestStatus() {
        val notice = assertNotNull(
            RefreshFailureNotice.of(listOf(elevator("a", 30), elevator("b", 150)), setOf("a", "b")),
        )
        assertTrue(notice.allFailed)
        assertEquals(now.minusSeconds(150 * 60), notice.lastChecked)
    }

    @Test
    fun partialFailureCountsTheAffected() {
        val elevators = listOf(elevator("a", 30), elevator("b", 30), elevator("c", 30))
        val one = assertNotNull(RefreshFailureNotice.of(elevators, setOf("a")))
        assertEquals(1, one.failedCount)
        assertFalse(one.allFailed)
        val two = assertNotNull(RefreshFailureNotice.of(elevators, setOf("a", "b")))
        assertEquals(2, two.failedCount)
        assertEquals(3, two.totalCount)
    }

    @Test
    fun neverCheckedHasNoTime() {
        val notice = assertNotNull(RefreshFailureNotice.of(listOf(elevator("a", null)), setOf("a")))
        assertNull(notice.lastChecked)
    }

    // Announced when it appears and whenever the user asked; a routine poll
    // that fails again stays silent.
    @Test
    fun announcementRules() {
        val notice = assertNotNull(RefreshFailureNotice.of(listOf(elevator("a", 5)), setOf("a")))
        assertTrue(RefreshFailureNotice.shouldAnnounce(notice, wasShown = false, requestedByUser = false))
        assertTrue(RefreshFailureNotice.shouldAnnounce(notice, wasShown = true, requestedByUser = true))
        assertFalse(RefreshFailureNotice.shouldAnnounce(notice, wasShown = true, requestedByUser = false))
        assertFalse(RefreshFailureNotice.shouldAnnounce(null, wasShown = true, requestedByUser = true))
    }

    // The per-row mark (FR10): only favorites still in the list, and gone
    // once a refresh reached them (the next refresh's failed set).
    @Test
    fun notUpdatedIdsMarkOnlyFailedFavorites() {
        val elevators = listOf(elevator("a", 5), elevator("b", 5))
        assertEquals(setOf("b"), RefreshFailureNotice.notUpdatedIds(elevators, setOf("b", "gone")))
        assertEquals(emptySet(), RefreshFailureNotice.notUpdatedIds(elevators, emptySet()))
    }
}
