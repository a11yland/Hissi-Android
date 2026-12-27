package com.a11yland.hissi.core

import java.time.Instant
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Ported from HissiTests/Tests/StandingAlertsTests.swift (a11yland/Hissi#40,
// FR21a): every scenario of the fixture both apps share, plus the rules the
// fixture does not spell out.
class StandingAlertsTest {
    @Serializable
    private data class Fixture(val scenarios: List<Scenario>) {
        @Serializable
        data class Scenario(val name: String, val checks: List<Check>)

        @Serializable
        data class Check(val at: String, val elevators: List<Elevator>, val expect: Expected? = null)

        @Serializable
        data class Elevator(val id: String, val station: String, val working: Boolean? = null)

        // `others` counts the further elevators of the same check; the app's
        // alert carries the total (`count`).
        @Serializable
        data class Expected(val kind: String, val station: String, val others: Int)
    }

    private fun elevator(id: String, station: String, working: Boolean?) = MonitoredElevator(
        id = id,
        stationId = id,
        elevatorId = "1",
        stationName = station,
        elevatorDescription = "",
        isWorking = working,
    )

    private fun instant(text: String): Instant = OffsetDateTime.parse(text).toInstant()

    private fun expectedAlert(expect: Fixture.Expected?): DisruptionAlert? = expect?.let {
        when (it.kind) {
            "broke" -> DisruptionAlert.Broke(it.station, it.others + 1)
            "repaired" -> DisruptionAlert.Repaired(it.station, it.others + 1)
            else -> error("unknown kind ${it.kind}")
        }
    }

    @Test
    fun scenariosFollowTheFixture() {
        val fixture = Json { ignoreUnknownKeys = true }
            .decodeFromString<Fixture>(fixtureData("standing_alerts"))
        assertTrue(fixture.scenarios.isNotEmpty())

        for (scenario in fixture.scenarios) {
            var baseline: AlertBaseline? = null
            for (check in scenario.checks) {
                val current = check.elevators.map { elevator(it.id, it.station, it.working) }
                val result = StandingAlerts.evaluate(baseline, current, instant(check.at))
                assertEquals(expectedAlert(check.expect), result.alert, "${scenario.name} at ${check.at}")
                baseline = result.baseline
            }
        }
    }

    // The service break is quiet and keeps the baseline, with or without one.
    @Test
    fun theServiceBreakIsQuietAndKeepsTheBaseline() {
        val seeded = AlertBaseline(known = setOf("a"), broken = emptySet())
        val broken = listOf(elevator("a", "S", working = false))
        val night = instant("2026-12-21T04:30:00+01:00")

        val kept = StandingAlerts.evaluate(seeded, broken, night)
        assertNull(kept.alert)
        assertEquals(seeded, kept.baseline)

        val none = StandingAlerts.evaluate(null, broken, night)
        assertNull(none.alert)
        assertNull(none.baseline)
    }

    @Test
    fun aFirstCheckSeedsTheBaselineFromTheCurrentState() {
        val result = StandingAlerts.evaluate(
            baseline = null,
            current = listOf(
                elevator("a", "S", working = true),
                elevator("b", "T", working = false),
                elevator("c", "U", working = null),
            ),
            now = instant("2026-12-19T12:00:00+01:00"),
        )
        assertNull(result.alert)
        assertEquals(AlertBaseline(known = setOf("a", "b", "c"), broken = setOf("b")), result.baseline)
    }

    // A break seen at 04:30 neither alerts nor moves the baseline, so the 05:10
    // check decides on the pre-break state.
    @Test
    fun aBreakSeenInTheServiceBreakIsAnnouncedOnlyIfStillThereAfterward() {
        val seeded = AlertBaseline(known = setOf("a"), broken = emptySet())
        val broken = listOf(elevator("a", "S", working = false))

        val atNight = StandingAlerts.evaluate(seeded, broken, instant("2026-12-21T04:30:00+01:00"))
        assertNull(atNight.alert)
        assertEquals(seeded, atNight.baseline)

        val morning = StandingAlerts.evaluate(atNight.baseline, broken, instant("2026-12-21T05:10:00+01:00"))
        assertEquals(DisruptionAlert.Broke("S", 1), morning.alert)
    }

    @Test
    fun badNewsWinsOverGoodNewsAndOnlyOneAlertIsPosted() {
        val result = StandingAlerts.evaluate(
            baseline = AlertBaseline(known = setOf("a", "b"), broken = setOf("a")),
            current = listOf(elevator("a", "S", working = true), elevator("b", "T", working = false)),
            now = Instant.ofEpochSecond(1_800_000_000),
        )
        assertEquals(DisruptionAlert.Broke("T", 1), result.alert)
    }

    @Test
    fun aNewFavoriteNeverAlertsButEntersTheBaseline() {
        val result = StandingAlerts.evaluate(
            baseline = AlertBaseline(known = setOf("a"), broken = emptySet()),
            current = listOf(elevator("a", "S", working = true), elevator("d", "D", working = false)),
            now = Instant.ofEpochSecond(1_800_000_000),
        )
        assertNull(result.alert)
        assertEquals(AlertBaseline(known = setOf("a", "d"), broken = setOf("d")), result.baseline)
    }

    @Test
    fun aRemovedFavoriteLeavesTheBaseline() {
        val result = StandingAlerts.evaluate(
            baseline = AlertBaseline(known = setOf("a", "b"), broken = setOf("b")),
            current = listOf(elevator("a", "S", working = true)),
            now = Instant.ofEpochSecond(1_800_000_000),
        )
        assertNull(result.alert)
        assertEquals(AlertBaseline(known = setOf("a"), broken = emptySet()), result.baseline)
    }

    // The bad news wins this check, so the repair of "a" is not announced; it
    // still leaves `broken`.
    @Test
    fun aRepairThatIsNotAnnouncedLeavesTheBrokenSet() {
        val result = StandingAlerts.evaluate(
            baseline = AlertBaseline(known = setOf("a", "b"), broken = setOf("a")),
            current = listOf(elevator("a", "S", working = true), elevator("b", "T", working = false)),
            now = Instant.ofEpochSecond(1_800_000_000),
        )
        assertEquals(setOf("b"), result.baseline?.broken)
    }

    @Test
    fun severalRepairedInOneCheckAlertOnceWithTheOthersCounted() {
        val result = StandingAlerts.evaluate(
            baseline = AlertBaseline(known = setOf("a", "b"), broken = setOf("a", "b")),
            current = listOf(elevator("a", "S", working = true), elevator("b", "T", working = true)),
            now = Instant.ofEpochSecond(1_800_000_000),
        )
        assertEquals(DisruptionAlert.Repaired("S", 2), result.alert)
    }
}
