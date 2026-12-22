package com.a11yland.hissi

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertTrue
import org.junit.Test

// The search: a labelled field, station headers as headings with the
// networks spelled out, result rows status first with a named star.
class SearchUiTest : HissiUiTest() {
    @Test
    fun resultsAreHeadedByStationAndSpeakTheStatusFirst() = launch(favorites = true) {
        waitForFavorites()
        // The label is the field's name and stays once text is entered.
        val field = compose.onNode(hasSetTextAction() and hasText(string(R.string.search_prompt)))
        field.performClick()
        compose.onNode(hasContentDescription(string(R.string.close_search)) and hasRole(Role.Button))
            .assertHasClickAction()

        field.performTextInput("Alexanderplatz")
        waitFor(isHeading() and hasContentDescription("Alexanderplatz", substring = true))
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodes(isElevatorRow()).fetchSemanticsNodes().isNotEmpty()
        }
        checkScreen()

        compose.onNode(hasText(string(R.string.title_search)) and isHeading()).assertExists()
        compose.onNode(hasSetTextAction() and hasText(string(R.string.search_prompt))).assertExists()
        compose.onNode(hasContentDescription(string(R.string.clear_search)) and hasRole(Role.Button))
            .assertHasClickAction()

        // The header spells the networks out instead of the badge letters.
        val header = compose.onAllNodes(isHeading() and hasContentDescription("Alexanderplatz", substring = true))[0]
        val label = header.label()
        assertTrue("header \"$label\" names no network", "-Bahn" in label || "Regional" in label)

        // Each result row carries exactly one star, a named button of its own
        // (not merged into the row's label).
        val star = (hasContentDescription(string(R.string.fav_add)) or hasContentDescription(string(R.string.fav_remove))) and
            hasRole(Role.Button)
        val rows = compose.onAllNodes(isElevatorRow())
        val rowCount = rows.fetchSemanticsNodes().size
        assertTrue("no result rows", rowCount > 0)
        for (index in 0 until rowCount) {
            rows[index].onChildren().filter(star).assertCountEquals(1)
        }
    }
}
