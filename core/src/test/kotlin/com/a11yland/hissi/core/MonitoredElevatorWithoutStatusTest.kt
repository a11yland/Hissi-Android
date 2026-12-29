package com.a11yland.hissi.core

import kotlin.test.Test
import kotlin.test.assertEquals

// What leaves the device carries no status (FR4a): the iOS `withoutStatus`.
class MonitoredElevatorWithoutStatusTest {
    @Test
    fun dropsTheStatusAndKeepsIdentityAndPlacement() {
        val identity = MonitoredElevator(
            id = "1",
            stationId = "s",
            elevatorId = "1",
            elevatorIndex = 2,
            stationName = "S+U Pankow",
            elevatorDescription = "Aufzug zum Bahnsteig",
            sourceName = "BVG Elevators",
            organizationName = "BVG",
            latitude = 52.567,
            longitude = 13.412,
            fastaEquipmentNumber = 10_001,
            addedAtEpochMillis = 1_700_000_000_000L,
        )
        val checked = identity.copy(
            isWorking = false,
            lastCheckedEpochMillis = 1_800_000_000_000L,
            lastUpdatedEpochMillis = 1_800_000_000_000L,
            statusSinceEpochMillis = 1_799_000_000_000L,
            stateExplanation = "Wartung",
        )

        assertEquals(identity, checked.withoutStatus)
    }
}
