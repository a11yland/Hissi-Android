package com.a11yland.hissi.core

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

// Ported 1:1 from HissiTests/Tests/SeedCatalogTests.swift.

private val seedJSON = """
{
"version":2,
"generatedAt":"2026-11-21T20:00:00Z",
"elevators":[
 {"id":"6696","inventoryId":"5279","stationId":"900130002","stationName":"Pankow (Berlin)","stationModes":[1,2],"region":"berlin","description":"Vorhalle ↔ Bahnsteig U2","latitude":52.567,"longitude":13.412,"sourceName":"BVG","organizationName":"Berliner Verkehrsbetriebe (BVG)"},
 {"id":"6697","stationId":"900130002","stationName":"Pankow (Berlin)","stationModes":[1,2],"region":"berlin","description":"Vorhalle ↔ S-Bahnsteig","sourceName":"BVG","organizationName":"Berliner Verkehrsbetriebe (BVG)"},
 {"id":"3910","inventoryId":"10855569","stationId":"name:Dinslaken Bahnhof","stationName":"Dinslaken Bahnhof","stationModes":[],"region":"nordrhein-westfalen","description":"→ Bahnsteig 2","latitude":51.567681,"longitude":6.738101,"sourceName":"DB FaSta","organizationName":"DB InfraGO"},
 {"id":"4011","stationId":"name:Wernau (N)","stationName":"Wernau (N)","description":"→ Gleis 1"}
],
"stations":[
 {"stationId":"900130002","dhid":"de:11000:900130002","name":"Pankow (Berlin)","region":"berlin","latitude":52.5671,"longitude":13.4121},
 {"stationId":"name:Wernau (N)","name":"Wernau (N)","region":"baden-wuerttemberg","latitude":48.6890,"longitude":9.4160}
],
"legacyIds":{
 "fasta-10855569":"3910",
 "z87ZFWJs5aB2seuYf":"6696"
}
}
"""

class SeedCatalogTest {
    @Test
    fun parsesAllRecordsWithOptionalFields() {
        val records = SeedCatalog.parse(seedJSON)
        assertEquals(4, records.size)
        val pankow = records.first()
        assertEquals("6696", pankow.id)
        assertEquals("5279", pankow.inventoryId)
        assertEquals(setOf(TransitNetwork.SBahn, TransitNetwork.UBahn), pankow.networks)
        assertEquals(TransitRegion.Berlin, pankow.transitRegion)
        // Missing fields decode to their empty values.
        val bare = records.last()
        assertNull(bare.inventoryId)
        assertTrue(bare.stationModes.isEmpty())
        assertNull(bare.region)
        assertNull(bare.latitude)
        assertTrue(bare.sourceName.isEmpty())
    }

    @Test
    fun parsesStationsAndLegacyIds() {
        val stations = SeedCatalog.parseStations(seedJSON)
        assertEquals(listOf("900130002", "name:Wernau (N)"), stations.map { it.stationId })
        assertNull(stations[1].dhid)
        assertEquals(
            mapOf("fasta-10855569" to "3910", "z87ZFWJs5aB2seuYf" to "6696"),
            SeedCatalog.parseLegacyIds(seedJSON),
        )
    }

    @Test
    fun unparseableDataYieldsEmpty() {
        assertTrue(SeedCatalog.parse("nonsense").isEmpty())
        assertTrue(SeedCatalog.parseStations("{}").isEmpty())
        assertTrue(SeedCatalog.parseLegacyIds("{}").isEmpty())
    }

    // The bundled seed itself: live ids only, every record at a station, and
    // every station known to the coordinate list. Gradle runs the tests in
    // the module directory.
    @Test
    fun bundledSeedIsConsistent() {
        val data = File("../app/src/main/assets/seed-catalog.json").readText()
        val records = SeedCatalog.parse(data)
        val stations = SeedCatalog.parseStations(data).map { it.stationId }.toSet()
        assertTrue(records.size > 1000)
        assertTrue(records.all { it.id.toLongOrNull() != null })
        assertEquals(records.size, records.map { it.id }.toSet().size)
        assertTrue(records.all { it.stationName.isNotEmpty() && it.stationId in stations })
        assertTrue(records.all { it.transitRegion != null })
        val ids = records.map { it.id }.toSet()
        assertTrue(SeedCatalog.parseLegacyIds(data).values.all { it in ids })
    }

    // Issue a11yland/Hissi#12 on the real data: whatever coordinates the
    // generation picked up, no station is nearby from more than the walking
    // radius plus the tolerance away — every station appears only where its
    // own coordinate is. Catches a seed whose stations list no longer covers
    // an elevator's station, and a tolerance that stopped applying.
    @Test
    fun bundledSeedPlacesEveryElevatorAtItsStation() {
        val data = File("../app/src/main/assets/seed-catalog.json").readText()
        val stations = SeedCatalog.parseStations(data)
        val stationsById = stations.associateBy { it.stationId }
        val merged = EquipmentCatalog.overlaid(live = emptyList(), seed = SeedCatalog.parse(data), stations = stations)
        val strays = merged.filter { record ->
            val station = stationsById[record.stationId]
            station == null || EquipmentCatalog.isMisplaced(record, station)
        }
        assertTrue(strays.isEmpty(), "elevators away from their station: ${strays.map { it.id }}")
        // The known upstream error, as long as the seed still has it:
        // Leopoldplatz is not at Wittenbergplatz.
        val atWittenbergplatz = NearbyStations.nearest(52.501781, 13.343567, merged, limit = 50)
        assertTrue(atWittenbergplatz.none { it.name.startsWith("Leopoldplatz") })
        val atLeopoldplatz = NearbyStations.nearest(52.546493, 13.359395, merged, limit = 50)
        assertEquals("Leopoldplatz (Berlin)", atLeopoldplatz.first().name)
    }
}

class CatalogOverlayTest {
    private val seed get() = SeedCatalog.parse(seedJSON)
    private val stations get() = SeedCatalog.parseStations(seedJSON)

    private fun live(
        id: String,
        stationId: String = "",
        stationName: String = "",
        description: String = "",
        latitude: Double? = null,
        longitude: Double? = null,
    ) = AccessibilityCloudClient.Equipment(
        id = id, stationId = stationId, stationName = stationName,
        description = description, isWorking = true,
        latitude = latitude, longitude = longitude,
    )

    // An elevator upstream hasn't linked to a stop place arrives without a
    // station — the seed's (assigned) station makes it searchable.
    @Test
    fun unlinkedLiveRecordTakesTheSeedStation() {
        val merged = EquipmentCatalog.overlaid(
            live = listOf(live(id = "3910", description = "→ Bahnsteig 2", latitude = 51.5, longitude = 6.7)),
            seed = seed, stations = stations,
        )
        val record = merged.single()
        assertEquals("name:Dinslaken Bahnhof", record.stationId)
        assertEquals("Dinslaken Bahnhof", record.stationName)
        assertEquals(TransitRegion.NordrheinWestfalen, record.region)
        assertEquals("DB FaSta", record.sourceName)
        assertEquals("DB InfraGO", record.organizationName)
        assertEquals("10855569", record.inventoryId)
        // Live wins where it has a value.
        assertEquals(51.5, record.latitude)
        assertEquals(true, record.isWorking)
    }

    // A linked live record keeps its own station; the seed only fills the
    // rest.
    @Test
    fun linkedLiveRecordKeepsItsStation() {
        val merged = EquipmentCatalog.overlaid(
            live = listOf(
                live(id = "6696", stationId = "900130002", stationName = "Pankow (Berlin)",
                    description = "Vorhalle ↔ Bahnsteig U2"),
            ),
            seed = seed, stations = stations,
        )
        val record = merged.single()
        assertEquals("Pankow (Berlin)", record.stationName)
        assertEquals(setOf(TransitNetwork.SBahn, TransitNetwork.UBahn), record.stationNetworks)
        assertEquals(52.567, record.latitude)
        assertEquals("BVG", record.sourceName)
    }

    // With live data, a seed record live doesn't answer for is gone upstream
    // and stays out — no duplicates, no ghosts.
    @Test
    fun seedRecordsMissingLiveAreNotAppended() {
        val merged = EquipmentCatalog.overlaid(live = listOf(live(id = "3910")), seed = seed, stations = stations)
        assertEquals(listOf("3910"), merged.map { it.id })
    }

    @Test
    fun offlineFallbackServesWholeSeedUnknown() {
        val merged = EquipmentCatalog.overlaid(live = emptyList(), seed = seed, stations = stations)
        assertEquals(listOf("6696", "6697", "3910", "4011"), merged.map { it.id })
        assertTrue(merged.all { it.isWorking == null })
    }

    // No centroid: the station's coordinate (and region) from the list.
    @Test
    fun stationListPlacesRecordsWithoutCoordinates() {
        val merged = EquipmentCatalog.overlaid(live = emptyList(), seed = seed, stations = stations)
        assertEquals(52.5671, assertNotNull(merged.first { it.id == "6697" }).latitude)
        val wernau = merged.first { it.id == "4011" }
        assertEquals(48.6890, wernau.latitude)
        assertEquals(TransitRegion.BadenWuerttemberg, wernau.region)
    }

    // Issue a11yland/Hissi#12: a live coordinate far from the station (a
    // Leopoldplatz lift at Wittenbergplatz, 5 km off) is a data error — the
    // station's own coordinate stands in, so the station stays where it is.
    @Test
    fun misplacedLiveCoordinateFallsBackToTheStation() {
        val merged = EquipmentCatalog.overlaid(
            live = listOf(
                live(
                    id = "6696", stationId = "900130002", stationName = "Pankow (Berlin)",
                    latitude = 52.501781, longitude = 13.343567,
                ),
            ),
            seed = seed, stations = stations,
        )
        val record = merged.first()
        assertEquals(52.5671, record.latitude)
        assertEquals(13.4121, record.longitude)
        // Everything else is still the live record's.
        assertEquals(true, record.isWorking)
        assertEquals("Pankow (Berlin)", record.stationName)
    }

    // The seed's own coordinate is checked the same way: offline, and for a
    // live record without a centroid.
    @Test
    fun misplacedSeedCoordinateFallsBackToTheStation() {
        val misplaced = SeedCatalog.parse(
            """
            {"version":2,"elevators":[
             {"id":"6696","stationId":"900130002","stationName":"Pankow (Berlin)","region":"berlin","latitude":52.501781,"longitude":13.343567}
            ]}
            """.trimIndent(),
        )
        val offline = EquipmentCatalog.overlaid(live = emptyList(), seed = misplaced, stations = stations).first()
        assertEquals(52.5671, offline.latitude)
        val online = EquipmentCatalog.overlaid(
            live = listOf(live(id = "6696", stationId = "900130002", stationName = "Pankow (Berlin)")),
            seed = misplaced, stations = stations,
        ).first()
        assertEquals(52.5671, online.latitude)
    }

    // A lift at the far end of a large station is not an error: within the
    // tolerance the elevator's own coordinate wins, as before.
    @Test
    fun coordinateWithinToleranceIsKept() {
        // About 900 m north of the station's coordinate.
        val merged = EquipmentCatalog.overlaid(
            live = listOf(
                live(
                    id = "6696", stationId = "900130002", stationName = "Pankow (Berlin)",
                    latitude = 52.5752, longitude = 13.4121,
                ),
            ),
            seed = seed, stations = stations,
        )
        assertEquals(52.5752, merged.first().latitude)
        assertEquals(NearbyStations.WALKING_RADIUS_METERS, EquipmentCatalog.STATION_COORDINATE_TOLERANCE_METERS)
    }

    // Without a station coordinate there is no reference: the elevator's
    // coordinate stays, however far off it may be.
    @Test
    fun coordinateWithoutAStationReferenceIsKept() {
        val merged = EquipmentCatalog.overlaid(
            live = listOf(
                live(id = "9002", stationId = "900000000", stationName = "Nirgendwo", latitude = 10.0, longitude = 10.0),
            ),
            seed = seed, stations = stations,
        )
        assertEquals(10.0, merged.first().latitude)
    }

    // The case from the issue, end to end: one of two lifts carries another
    // station's coordinate. Standing there, the station must not be nearby;
    // standing at the station, it is.
    @Test
    fun misplacedElevatorDoesNotMoveItsStationInNearby() {
        val merged = EquipmentCatalog.overlaid(
            live = listOf(
                live(
                    id = "6696", stationId = "900130002", stationName = "Pankow (Berlin)",
                    latitude = 52.567, longitude = 13.412,
                ),
                live(
                    id = "6697", stationId = "900130002", stationName = "Pankow (Berlin)",
                    latitude = 52.501781, longitude = 13.343567,
                ),
            ),
            seed = seed, stations = stations,
        )
        assertTrue(NearbyStations.nearest(52.501781, 13.343567, merged).isEmpty())
        val atTheStation = NearbyStations.nearest(52.5671, 13.4121, merged)
        assertEquals(listOf("Pankow (Berlin)"), atTheStation.map { it.name })
        assertEquals(2, atTheStation.first().total)
    }

    // An elevator added upstream after the generation: its station's seed
    // records answer for coordinates, region and the unanimous operator.
    @Test
    fun unknownLiveRecordIsBackfilledFromItsStation() {
        val merged = EquipmentCatalog.overlaid(
            live = listOf(live(id = "9001", stationId = "900130002", stationName = "Pankow (Berlin)")),
            seed = seed, stations = stations,
        )
        val record = merged.single()
        assertEquals(52.567, record.latitude)
        assertEquals(TransitRegion.Berlin, record.region)
        assertEquals("BVG", record.sourceName)
        assertEquals("Berliner Verkehrsbetriebe (BVG)", record.organizationName)
    }

    @Test
    fun stationFallbackNeverReachesAcrossStations() {
        val merged = EquipmentCatalog.overlaid(
            live = listOf(live(id = "9003", stationName = "Ostkreuz (Berlin)")),
            seed = seed, stations = stations,
        )
        val record = merged.single()
        assertNull(record.latitude)
        assertTrue(record.sourceName.isEmpty())
        assertNull(record.region)
    }

    // Station names differ by the network prefix between operator feeds;
    // everything else must keep stations apart.
    @Test
    fun stationKeyFoldsOnlyTheNetworkPrefix() {
        assertEquals(
            EquipmentCatalog.stationKey("U Spittelmarkt (Berlin)"),
            EquipmentCatalog.stationKey("Spittelmarkt (Berlin)"),
        )
        assertEquals(
            EquipmentCatalog.stationKey("S+U Pankow (Berlin)"),
            EquipmentCatalog.stationKey("Pankow (Berlin)"),
        )
        assertEquals(
            EquipmentCatalog.stationKey("S Ostkreuz (Berlin)"),
            EquipmentCatalog.stationKey("ostkreuz (berlin)"),
        )
        assertNotEquals(
            EquipmentCatalog.stationKey("Pankow (Berlin)"),
            EquipmentCatalog.stationKey("Pankow-Heinersdorf (Berlin)"),
        )
        assertNotEquals(EquipmentCatalog.stationKey("Ostkreuz"), EquipmentCatalog.stationKey("Ostkreuz (Berlin)"))
        assertTrue(EquipmentCatalog.stationKey("").isEmpty())
    }
}
