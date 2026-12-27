package com.a11yland.hissi.core

import java.time.Instant
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Ported from HissiTests/Tests/ServiceBreakTests.swift: the one definition of
// the service break (FR21a, FR27), checked against the fixture both apps
// share.
class ServiceBreakTest {
    @Serializable
    private data class Fixture(val contains: List<Moment>, val covers: List<Period>) {
        @Serializable
        data class Moment(val name: String, val date: String, val expected: Boolean)

        @Serializable
        data class Period(val name: String, val start: String, val end: String, val expected: Boolean)
    }

    private val fixture: Fixture =
        Json { ignoreUnknownKeys = true }.decodeFromString(fixtureData("service_break"))

    private fun instant(text: String): Instant = OffsetDateTime.parse(text).toInstant()

    @Test
    fun containsFollowsTheFixture() {
        assertTrue(fixture.contains.isNotEmpty())
        for (moment in fixture.contains) {
            assertEquals(moment.expected, ServiceBreak.contains(instant(moment.date)), moment.name)
        }
    }

    @Test
    fun coversFollowsTheFixture() {
        assertTrue(fixture.covers.isNotEmpty())
        for (period in fixture.covers) {
            assertEquals(
                period.expected,
                ServiceBreak.covers(instant(period.start), instant(period.end)),
                period.name,
            )
        }
    }

    @Test
    fun intervalIsFiveHoursFromMidnightInBerlin() {
        val night = assertNotNull(ServiceBreak.interval(instant("2026-12-22T02:00:00+01:00")))
        assertEquals(instant("2026-12-22T00:00:00+01:00"), night.start)
        assertEquals(instant("2026-12-22T05:00:00+01:00"), night.end)
    }

    @Test
    fun aPeriodThatEndsBeforeItStartsIsNotCovered() {
        assertFalse(
            ServiceBreak.covers(instant("2026-12-21T03:00:00+01:00"), instant("2026-12-21T02:00:00+01:00")),
        )
    }
}
