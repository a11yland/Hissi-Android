package com.a11yland.hissi.core

import java.time.Duration
import java.time.Instant
import java.time.OffsetDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// Ported from HissiTests/Tests/DisruptionHistoryTests.swift: every case of the
// shared fixture (the rules, in the issue's order), the duration split. The
// German texts are the app's string resources and are tested in the UI tests.
class DisruptionHistoryTest {
    @Serializable
    private data class Fixture(val cases: List<Case>)

    @Serializable
    private data class Case(
        val name: String,
        val now: String,
        // The elevator's current status; absent when the case does not say.
        val isWorking: Boolean? = null,
        val spans: List<SpanCase>,
        val expected: ExpectedCase,
    )

    @Serializable
    private data class SpanCase(val status: String, val start: String, val end: String? = null)

    @Serializable
    private data class ExpectedCase(
        val shown: String,
        val count: Int,
        val totalSeconds: Double,
        val disruptions: List<DisruptionCase>,
    )

    @Serializable
    private data class DisruptionCase(val start: String, val end: String? = null)

    private val fixture: Fixture =
        Json { ignoreUnknownKeys = true }.decodeFromString(fixtureData("disruption_history"))

    private fun instant(text: String): Instant = OffsetDateTime.parse(text).toInstant()

    private fun spans(cases: List<SpanCase>) = cases.map { span ->
        DisruptionHistory.Span(
            status = if (span.status == "unknown") DisruptionHistory.Status.UNKNOWN else DisruptionHistory.Status.OUT_OF_SERVICE,
            start = instant(span.start),
            end = span.end?.let(::instant),
        )
    }

    @Test
    fun evaluatesEveryFixtureCase() {
        assertTrue(fixture.cases.isNotEmpty())
        for (case in fixture.cases) {
            val result = DisruptionHistory.evaluate(spans(case.spans), case.isWorking, instant(case.now))
            val expected = case.expected
            when (expected.shown) {
                "nothing" -> assertEquals(DisruptionHistory.Display.Hidden, result, case.name)
                "clear" -> assertEquals(DisruptionHistory.Display.Clear, result, case.name)
                else -> {
                    val summary = checkNotNull((result as? DisruptionHistory.Display.Disruptions)?.summary) { case.name }
                    assertEquals(expected.count, summary.count, case.name)
                    assertEquals(expected.totalSeconds, summary.total.seconds.toDouble(), case.name)
                    assertEquals(
                        expected.disruptions.map { instant(it.start) to it.end?.let(::instant) },
                        summary.disruptions.map { it.start to it.end },
                        case.name,
                    )
                }
            }
        }
    }

    @Test
    fun partsSplitDaysAndWholeHours() {
        fun parts(seconds: Long) = DisruptionHistory.parts(Duration.ofSeconds(seconds))
        assertEquals(DisruptionHistory.Parts(0, 5), parts(5 * 3_600))
        assertEquals(DisruptionHistory.Parts(0, 1), parts(3_600))
        assertEquals(DisruptionHistory.Parts(1, 0), parts(86_400))
        assertEquals(DisruptionHistory.Parts(2, 4), parts(2 * 86_400 + 4 * 3_600))
        assertEquals(DisruptionHistory.Parts(12, 0), parts(12 * 86_400))
        assertEquals(DisruptionHistory.Parts(1, 1), parts(86_400 + 3_600))
        // Rounds down to whole hours.
        assertEquals(DisruptionHistory.Parts(0, 23), parts(86_399))
        assertEquals(DisruptionHistory.Parts(1, 1), parts(25 * 3_600 + 1_800))
    }
}
