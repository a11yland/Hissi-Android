package com.a11yland.hissi.core

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

// Ported 1:1 from HissiTests/Tests/NearbyStationsTests.swift — the
// on-device sort behind the "In der Nähe" suggestions, and the status
// roll-up each row shows.
class NearbyStationsTest {
    private fun equipment(
        station: String,
        latitude: Double?,
        longitude: Double?,
        id: String? = null,
        isWorking: Boolean? = null,
    ) = AccessibilityCloudClient.Equipment(
        id = id ?: "$station-${latitude ?: 0.0}",
        stationId = "1",
        stationName = station,
        description = "Aufzug",
        isWorking = isWorking,
        latitude = latitude,
        longitude = longitude,
    )

    // Alexanderplatz → Hackescher Markt is a known ~800 m hop; haversine
    // must land in that ballpark (city-scale accuracy is what matters).
    @Test
    fun distanceIsMeterAccurateAtCityScale() {
        val meters = NearbyStations.distanceMeters(52.5219, 13.4132, 52.5225, 13.4021)
        assertTrue(meters > 600 && meters < 900)
    }

    @Test
    fun sortsStationsByTheirClosestElevator() {
        val catalog = listOf(
            equipment("S Hackescher Markt", 52.5225, 13.4021),
            // Two elevators, the near one decides the station's distance.
            equipment("S+U Alexanderplatz", 52.5219, 13.4132),
            equipment("S+U Alexanderplatz", 52.5210, 13.4150),
            equipment("S+U Jannowitzbrücke", 52.5152, 13.4185),
        )
        // Standing on Alexanderplatz:
        val nearest = NearbyStations.nearest(latitude = 52.5219, longitude = 13.4132, catalog = catalog)
        assertContentEquals(
            listOf("S+U Alexanderplatz", "S Hackescher Markt", "S+U Jannowitzbrücke"),
            nearest.map { it.name },
        )
        assertEquals(0.0, nearest.first().distanceMeters)
    }

    @Test
    fun skipsRecordsWithoutCoordinatesAndCapsAtLimit() {
        val catalog = listOf(
            equipment("Ohne Koordinaten", null, null),
            equipment("A", 52.52, 13.41),
            equipment("B", 52.523, 13.41),
            equipment("C", 52.526, 13.41),
        )
        val nearest = NearbyStations.nearest(latitude = 52.52, longitude = 13.41, catalog = catalog, limit = 2)
        assertContentEquals(listOf("A", "B"), nearest.map { it.name })
        assertFalse(nearest.any { it.name == "Ohne Koordinaten" })
    }

    // "Nearby" is what the user can walk to: a station beyond the radius stays
    // out even when it is the closest one there is, and the station's closest
    // elevator is what has to be within reach.
    @Test
    fun keepsOnlyStationsWithinWalkingDistance() {
        val catalog = listOf(
            // ~800 m north: in.
            equipment("S Nah", 52.5272, 13.41),
            // ~1.6 km north: out.
            equipment("S Fern", 52.5344, 13.41),
            // Two elevators, the near one (~500 m) puts the station in reach.
            equipment("S+U Zwei", 52.5245, 13.41),
            equipment("S+U Zwei", 52.54, 13.41),
        )
        val nearest = NearbyStations.nearest(latitude = 52.52, longitude = 13.41, catalog = catalog)
        assertContentEquals(listOf("S+U Zwei", "S Nah"), nearest.map { it.name })
        assertTrue(nearest.all { it.distanceMeters <= NearbyStations.WALKING_RADIUS_METERS })
    }

    // Nothing within reach yields nothing — the nearest station in the region
    // is not a walk, and the UI says so instead of listing it.
    @Test
    fun nothingWithinWalkingDistanceIsEmpty() {
        val catalog = listOf(equipment("S Fern", 52.5344, 13.41))
        assertTrue(NearbyStations.nearest(latitude = 52.52, longitude = 13.41, catalog = catalog).isEmpty())
        // The radius is a parameter, not a hidden constant.
        assertContentEquals(
            listOf("S Fern"),
            NearbyStations.nearest(latitude = 52.52, longitude = 13.41, catalog = catalog, withinMeters = 2_000.0)
                .map { it.name },
        )
    }

    // Broken outranks unknown outranks all-clear, and the ratio is what the
    // row says: "1 von 3" leaves the user an alternative.
    @Test
    fun brokenOutranksUnknownAndShowsTheRatio() {
        val catalog = listOf(
            equipment("S+U Pankow", 52.56, 13.41, id = "1", isWorking = false),
            equipment("S+U Pankow", 52.56, 13.41, id = "2", isWorking = null),
            equipment("S+U Pankow", 52.56, 13.41, id = "3", isWorking = true),
        )
        val station = NearbyStations.nearest(latitude = 52.56, longitude = 13.41, catalog = catalog)[0]
        assertEquals(3, station.total)
        assertEquals(1, station.brokenCount)
        assertEquals(1, station.unknownCount)
        assertEquals(ElevatorStatus.Broken, station.status)
        assertEquals("1 von 3 außer Betrieb", station.statusLabel)
    }

    // An elevator the seed has no coordinates for is still one of the lifts at
    // that station — it can't place the station, but it counts.
    @Test
    fun elevatorsWithoutCoordinatesStillCountTowardsTheStatus() {
        val catalog = listOf(
            equipment("U Spittelmarkt", 52.51, 13.40, id = "1", isWorking = true),
            equipment("U Spittelmarkt", null, null, id = "2", isWorking = false),
        )
        val station = NearbyStations.nearest(latitude = 52.51, longitude = 13.40, catalog = catalog)[0]
        assertEquals(2, station.total)
        assertEquals("1 von 2 außer Betrieb", station.statusLabel)
    }

    // One lift, no ratio to give — "1 von 1 außer Betrieb" reads absurd.
    @Test
    fun singleElevatorStationSpeaksTheElevatorVocabulary() {
        val catalog = listOf(equipment("S Grünau", 52.41, 13.58, id = "1", isWorking = false))
        val station = NearbyStations.nearest(latitude = 52.41, longitude = 13.58, catalog = catalog)[0]
        assertEquals(ElevatorStatus.Broken, station.status)
        assertEquals(ElevatorStatus.Broken.label, station.statusLabel)
    }

    // Statuses the catalog doesn't know (seed preview, offline) must never
    // round up to an all-clear.
    @Test
    fun unknownStatusesNeverReadAsAllClear() {
        val allUnknown = listOf(
            equipment("S Fredersdorf", 52.53, 13.75, id = "1"),
            equipment("S Fredersdorf", 52.53, 13.75, id = "2"),
        )
        val station = NearbyStations.nearest(latitude = 52.53, longitude = 13.75, catalog = allUnknown)[0]
        assertEquals(ElevatorStatus.Unknown, station.status)
        assertEquals(ElevatorStatus.Unknown.label, station.statusLabel)

        val partial = allUnknown + equipment("S Fredersdorf", 52.53, 13.75, id = "3", isWorking = true)
        val mixed = NearbyStations.nearest(latitude = 52.53, longitude = 13.75, catalog = partial)[0]
        assertEquals(ElevatorStatus.Unknown, mixed.status)
        assertEquals("2 von 3 unbekannt", mixed.statusLabel)
    }

    @Test
    fun allWorkingStationSaysSo() {
        val catalog = listOf(
            equipment("S Ostkreuz", 52.50, 13.46, id = "1", isWorking = true),
            equipment("S Ostkreuz", 52.50, 13.46, id = "2", isWorking = true),
        )
        val station = NearbyStations.nearest(latitude = 52.50, longitude = 13.46, catalog = catalog)[0]
        assertEquals(ElevatorStatus.Working, station.status)
        assertEquals("Alle in Betrieb", station.statusLabel)
    }

    @Test
    fun elevatorIdsCoverEveryShownStation() {
        val catalog = listOf(
            equipment("A", 52.52, 13.41, id = "1"),
            equipment("A", null, null, id = "2"),
            equipment("B", 52.523, 13.41, id = "3"),
            equipment("C", 52.526, 13.41, id = "4"),
        )
        val nearest = NearbyStations.nearest(latitude = 52.52, longitude = 13.41, catalog = catalog, limit = 2)
        assertEquals(setOf("1", "2", "3"), NearbyStations.elevatorIds(nearest))
    }

    // The refresh may answer for only some of the ids (a failed fetch degrades
    // to the seed overlay). Those it doesn't answer keep what they had — and
    // nothing about the list's order or distances may move.
    @Test
    fun restatedUpdatesStatusesWithoutMovingRows() {
        val catalog = listOf(
            equipment("A", 52.52, 13.41, id = "1", isWorking = true),
            equipment("A", 52.52, 13.41, id = "2", isWorking = true),
            equipment("B", 52.523, 13.41, id = "3", isWorking = true),
        )
        val before = NearbyStations.nearest(latitude = 52.52, longitude = 13.41, catalog = catalog)
        assertContentEquals(listOf("A", "B"), before.map { it.name })

        // "1" broke since the snapshot, "3" is still working, "2" unanswered.
        val fresh = mapOf(
            "1" to equipment("A", 52.52, 13.41, id = "1", isWorking = false),
            "3" to equipment("B", 52.523, 13.41, id = "3", isWorking = true),
        )
        val after = NearbyStations.restated(before, fresh)

        assertContentEquals(before.map { it.name }, after.map { it.name })
        assertContentEquals(before.map { it.distanceMeters }, after.map { it.distanceMeters })
        assertEquals(ElevatorStatus.Broken, after[0].status)
        assertEquals("1 von 2 außer Betrieb", after[0].statusLabel)
        // Unanswered "2" kept its working status instead of falling to unknown.
        assertEquals(0, after[0].unknownCount)
        assertEquals(ElevatorStatus.Working, after[1].status)
    }

    // A bridged seed favorite resolves to a record with a different (live) id;
    // the station must keep addressing it by the id it asked for, or the next
    // refresh would no longer find it.
    @Test
    fun restatedKeepsTheRequestedIds() {
        val catalog = listOf(equipment("A", 52.52, 13.41, id = "fasta-4711"))
        val before = NearbyStations.nearest(latitude = 52.52, longitude = 13.41, catalog = catalog)
        val fresh = mapOf(
            "fasta-4711" to equipment("A", 52.52, 13.41, id = "90210", isWorking = false),
        )
        val after = NearbyStations.restated(before, fresh)
        assertContentEquals(listOf("fasta-4711"), after[0].elevators.map { it.id })
        assertEquals(ElevatorStatus.Broken, after[0].status)
    }

    @Test
    fun restatedWithNothingFreshLeavesTheStationsAlone() {
        val catalog = listOf(equipment("A", 52.52, 13.41, id = "1", isWorking = true))
        val before = NearbyStations.nearest(latitude = 52.52, longitude = 13.41, catalog = catalog)
        assertContentEquals(before, NearbyStations.restated(before, emptyMap()))
    }

    // A failed status request answers for no one. The rows then only have the
    // snapshot's statuses, of any age — unknown, never an old "in Betrieb".
    @Test
    fun afterAFailedRefreshEveryStatusIsUnknown() {
        val catalog = listOf(
            equipment("A", 52.52, 13.41, id = "1", isWorking = true),
            equipment("A", 52.52, 13.41, id = "2", isWorking = false),
            equipment("B", 52.523, 13.41, id = "3", isWorking = true),
        )
        val before = NearbyStations.nearest(latitude = 52.52, longitude = 13.41, catalog = catalog)

        val after = NearbyStations.afterRefresh(before, emptyMap())

        assertContentEquals(before.map { it.name }, after.map { it.name })
        assertContentEquals(before.map { it.distanceMeters }, after.map { it.distanceMeters })
        assertContentEquals(before.map { s -> s.elevators.map { it.id } }, after.map { s -> s.elevators.map { it.id } })
        assertEquals(listOf(2, 1), after.map { it.unknownCount })
        assertEquals(listOf(ElevatorStatus.Unknown, ElevatorStatus.Unknown), after.map { it.status })
    }

    // An answer is folded in as before: what it doesn't resolve keeps its status.
    @Test
    fun afterAnAnsweredRefreshTheStatusesAreRestated() {
        val catalog = listOf(
            equipment("A", 52.52, 13.41, id = "1", isWorking = true),
            equipment("A", 52.52, 13.41, id = "2", isWorking = true),
        )
        val before = NearbyStations.nearest(latitude = 52.52, longitude = 13.41, catalog = catalog)
        val fresh = mapOf("1" to equipment("A", 52.52, 13.41, id = "1", isWorking = false))

        assertContentEquals(NearbyStations.restated(before, fresh), NearbyStations.afterRefresh(before, fresh))
        assertEquals(0, NearbyStations.afterRefresh(before, fresh)[0].unknownCount)
    }

    // MARK: Station view

    private fun record(
        id: String,
        description: String,
        networks: Set<TransitNetwork> = emptySet(),
        isWorking: Boolean?,
        reason: String? = null,
        since: Long? = null,
    ) = AccessibilityCloudClient.Equipment(
        id = id, stationId = "1", stationName = "A", stationNetworks = networks,
        description = description, isWorking = isWorking, lastUpdateEpochMillis = since,
        statusSinceEpochMillis = since, stateExplanation = reason, latitude = 52.52, longitude = 13.41,
    )

    private fun nearest(records: Map<String, AccessibilityCloudClient.Equipment>) =
        NearbyStations.nearest(latitude = 52.52, longitude = 13.41, catalog = records.values.toList()).first()

    private fun byId(vararg records: AccessibilityCloudClient.Equipment) = records.associateBy { it.id }

    // Tapping a row opens exactly the elevators it counted, grouped like the
    // search results.
    @Test
    fun stationGroupsTheRowsElevatorsByNetwork() {
        val records = byId(
            record("1", "Bahnsteig S-Bahn", isWorking = true),
            record("2", "Bahnsteig U8", isWorking = false, reason = "Defekt"),
            record("3", "Bahnsteig U8", isWorking = null),
        )
        val group = SearchGrouping.station(nearest(records), records)

        assertEquals("A", group.station.name)
        assertEquals(listOf(TransitNetwork.UBahn, TransitNetwork.SBahn), group.networks)
        assertEquals(listOf("2", "3"), group.sections[0].elevators.map { it.id })
        assertEquals(listOf(false, null), group.sections[0].elevators.map { it.isWorking })
        assertEquals("Defekt", group.sections[0].elevators[0].stateExplanation)
        assertEquals(listOf("1"), group.sections[1].elevators.map { it.id })
    }

    // A targeted answer has no transport modes: it changes the status and its
    // reason, never the section the elevator sits in.
    @Test
    fun freshStatusDoesNotMoveElevatorsBetweenSections() {
        val records = byId(record("1", "Straße", networks = setOf(TransitNetwork.SBahn), isWorking = true))
        val before = nearest(records)
        val fresh = byId(record("1", "Straße", isWorking = false, reason = "Defekt", since = 1_000_000))
        val after = NearbyStations.afterRefresh(listOf(before), fresh).single()

        val group = SearchGrouping.station(after, records, fresh)
        assertEquals(SearchGrouping.station(before, records).networks, group.networks)
        val elevator = group.sections.single().elevators.single()
        assertEquals(false, elevator.isWorking)
        assertEquals("Defekt", elevator.stateExplanation)
        assertEquals(1_000_000, elevator.statusSinceEpochMillis)
    }

    // After a failed refresh the row is unknown; the snapshot's reason and
    // dates belong to a status that is no longer shown.
    @Test
    fun failedRefreshDropsTheSnapshotsDetails() {
        val records = byId(record("1", "Straße", isWorking = false, reason = "Defekt", since = 1_000_000))
        val station = NearbyStations.afterRefresh(listOf(nearest(records)), emptyMap()).single()

        val elevator = SearchGrouping.station(station, records).sections.single().elevators.single()
        assertEquals(null, elevator.isWorking)
        assertEquals(null, elevator.stateExplanation)
        assertEquals(null, elevator.statusSinceEpochMillis)
        assertEquals(null, elevator.lastUpdatedEpochMillis)
    }

    // What the detail fetched goes back into the station's row.
    @Test
    fun replacingUpdatesOneElevatorOfTheStation() {
        val records = byId(record("1", "Straße", isWorking = true), record("2", "Straße", isWorking = true))
        val group = SearchGrouping.station(nearest(records), records)
        val broken = group.sections.single().elevators.first().copy(isWorking = false)

        val after = SearchGrouping.replacing(group, id = "1", elevator = broken)
        assertEquals(listOf("1", "2"), after.sections.flatMap { it.elevators }.map { it.id })
        assertEquals(listOf(false, true), after.sections.flatMap { it.elevators }.map { it.isWorking })
    }
}
