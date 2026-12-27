package com.a11yland.hissi.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// The matrix lives in core/src/test/fixtures/review_gate.json, shared with
// Hissi-iOS (ReviewGateTests). The calm-moment rule is tested here: every
// condition must hold. Ported from HissiTests/Tests/ReviewGateTests.swift.
class ReviewGateTest {
    @Serializable
    private data class FixtureFile(val cases: List<Case>)

    @Serializable
    private data class Case(val name: String, val inputs: Inputs, val expected: Boolean)

    @Serializable
    private data class Inputs(
        val now: String,
        val starts: Int,
        val firstStart: String? = null,
        val favorites: Int,
        val lastRequest: String? = null,
        val versionAsked: String? = null,
        val currentVersion: String,
        val calm: Boolean,
    )

    private fun moment(
        refreshSucceeded: Boolean = true,
        allFavoritesWorking: Boolean = true,
        appInForeground: Boolean = true,
        onFavorites: Boolean = true,
        sheetOpen: Boolean = false,
        undoShowing: Boolean = false,
        detailOpen: Boolean = false,
    ) = ReviewGate.Moment(
        refreshSucceeded = refreshSucceeded,
        allFavoritesWorking = allFavoritesWorking,
        appInForeground = appInForeground,
        onFavorites = onFavorites,
        sheetOpen = sheetOpen,
        undoShowing = undoShowing,
        detailOpen = detailOpen,
    )

    @Test
    fun fixtureMatrix() {
        val file = Json { ignoreUnknownKeys = true }
            .decodeFromString<FixtureFile>(fixtureData("review_gate"))
        assertTrue(file.cases.size >= 10)
        for (case in file.cases) {
            val input = case.inputs
            val mayAsk = ReviewGate.mayAsk(
                starts = input.starts,
                firstStart = input.firstStart?.let(Instant::parse),
                favorites = input.favorites,
                lastRequest = input.lastRequest?.let(Instant::parse),
                versionAsked = input.versionAsked,
                currentVersion = input.currentVersion,
                now = Instant.parse(input.now),
                isCalm = input.calm,
            )
            assertEquals(case.expected, mayAsk, case.name)
        }
    }

    @Test
    fun everyCalmConditionIsRequired() {
        assertTrue(ReviewGate.isCalm(moment()))
        assertFalse(ReviewGate.isCalm(moment(refreshSucceeded = false)))
        assertFalse(ReviewGate.isCalm(moment(allFavoritesWorking = false)))
        assertFalse(ReviewGate.isCalm(moment(appInForeground = false)))
        assertFalse(ReviewGate.isCalm(moment(onFavorites = false)))
        assertFalse(ReviewGate.isCalm(moment(sheetOpen = true)))
        assertFalse(ReviewGate.isCalm(moment(undoShowing = true)))
        assertFalse(ReviewGate.isCalm(moment(detailOpen = true)))
    }
}
