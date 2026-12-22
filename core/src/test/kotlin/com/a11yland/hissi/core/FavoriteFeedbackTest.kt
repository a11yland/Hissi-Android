package com.a11yland.hissi.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

// Announcement subject and focus target after adding or removing a favorite
// (a11yland/Hissi#28).
class FavoriteFeedbackTest {
    private fun favorite(id: String, station: String = "S Teststadt", description: String = "Aufzug $id") =
        MonitoredElevator(
            id = id, stationId = station, elevatorId = id,
            stationName = station, elevatorDescription = description,
            isWorking = true,
        )

    // Station and elevator, as in the row; station only without a
    // description.
    @Test
    fun subjectIsStationAndElevator() {
        assertEquals("S Teststadt, Aufzug Gleis 1", FavoriteFeedback.subject(favorite("1", description = "Aufzug Gleis 1")))
        assertEquals("S Teststadt", FavoriteFeedback.subject(favorite("3", description = "")))
    }

    @Test
    fun focusGoesToTheNextRowThenThePreviousThenNowhere() {
        val list = listOf(favorite("a"), favorite("b"), favorite("c"))
        assertEquals("b", FavoriteFeedback.focusAfterRemoval(list, "a"))
        assertEquals("c", FavoriteFeedback.focusAfterRemoval(list, "b"))
        assertEquals("b", FavoriteFeedback.focusAfterRemoval(list, "c"))
        assertNull(FavoriteFeedback.focusAfterRemoval(listOf(favorite("a")), "a"))
        assertNull(FavoriteFeedback.focusAfterRemoval(list, "gone"))
    }
}
