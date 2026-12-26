package com.a11yland.hissi

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.filter
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import org.junit.Assert.assertTrue
import org.junit.Test

// The search: a labelled field, station headers as headings with the
// networks spelled out, result rows station first with a named star.
class SearchUiTest : HissiUiTest() {
    @Test
    fun resultsAreHeadedByStationAndSpeakTheStation() = launch(favorites = true) {
        waitForFavorites()
        // The label is the field's name and stays once text is entered.
        val field = compose.onNode(hasSetTextAction() and hasText(string(R.string.search_prompt)))
        field.performClick()
        // The back arrow stands where the favorites have the logo (FR24).
        val backToFavorites = hasContentDescription(string(R.string.show_favorites)) and hasRole(Role.Button)
        val logo = hasContentDescription(string(R.string.about_open)) and hasRole(Role.Button)
        waitFor(backToFavorites)
        compose.onNode(logo).assertDoesNotExist()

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

        // A heading spells the network out instead of the badge letter: the
        // station's title, or — where the station has several networks and is
        // titled by its name alone (FR2) — each network's subheader.
        val named = compose.onAllNodes(
            isHeading() and
                (hasContentDescription("-Bahn", substring = true) or hasContentDescription("Regional", substring = true)),
        )
        assertTrue("no heading names a network", named.fetchSemanticsNodes().isNotEmpty())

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

        // From the results it leads to the favorites and drops the query.
        compose.onNode(logo).assertDoesNotExist()
        compose.onNode(backToFavorites).performClick()
        // The arrow is gone; the favorites' headline has the focus (2.4.3).
        waitFor(hasText(string(R.string.title_favorites)) and isHeading() and isFocused())
        compose.onNode(logo).assertHasClickAction()
        compose.onNode(hasSetTextAction() and hasText("Alexanderplatz")).assertDoesNotExist()
    }

    // FR17a: before a query is typed the search shows the recent searches
    // only, collapsed, with their bulk delete hidden; a search collapses them
    // again.
    @Test
    fun recentSearchesAreCollapsedUntilOpened() = launch(favorites = true) {
        waitForFavorites()
        val field = compose.onNode(hasSetTextAction() and hasText(string(R.string.search_prompt)))
        field.performClick()
        field.performTextInput("Alexanderplatz")
        field.performImeAction()
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodes(isElevatorRow()).fetchSemanticsNodes().isNotEmpty()
        }

        val recents = isHeading() and hasText(string(R.string.title_recents))
        val clear = hasText(string(R.string.recents_clear)) and hasRole(Role.Button)
        val chip = hasText("Alexanderplatz") and !hasSetTextAction() and hasRole(Role.Button)
        repeat(2) {
            compose.onNode(hasContentDescription(string(R.string.clear_search)) and hasRole(Role.Button)).performClick()
            field.performClick()
            waitFor(recents and hasStateDescription(string(R.string.recents_collapsed)))
            compose.onNode(hasText(string(R.string.title_search)) and isHeading()).assertExists()
            compose.onNode(clear).assertDoesNotExist()
            compose.onNode(chip).assertDoesNotExist()
            checkScreen()

            compose.onNode(recents).performClick()
            waitFor(recents and hasStateDescription(string(R.string.recents_expanded)))
            compose.onNode(clear).assertHasClickAction()
            checkScreen()

            // Running a search and coming back collapses them again.
            compose.onNode(chip).performClick()
            compose.waitUntil(TIMEOUT) {
                compose.onAllNodes(isElevatorRow()).fetchSemanticsNodes().isNotEmpty()
            }
        }
    }
}
