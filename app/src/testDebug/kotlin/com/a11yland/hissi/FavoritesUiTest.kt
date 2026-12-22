package com.a11yland.hissi

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import com.a11yland.hissi.core.DemoFixtures
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

// The favorites screen: rows, headline, toolbar and the move actions that
// stand in for the drag.
class FavoritesUiTest : HissiUiTest() {
    private val favoriteCount get() = DemoFixtures.favoritePicks.size

    @Test
    fun rowsSpeakTheStatusFirstAndCarryTheirActions() = launch(favorites = true) {
        waitForFavorites()
        checkScreen()

        compose.onNode(hasText(string(R.string.title_favorites)) and isHeading()).assertExists()

        val rows = compose.onAllNodes(isElevatorRow())
        rows.assertCountEquals(favoriteCount)
        val labels = rows.fetchSemanticsNodes().map {
            it.config[SemanticsProperties.ContentDescription].joinToString()
        }
        DemoFixtures.favoritePicks.forEach { pick ->
            assertTrue("no row for ${pick.station}", labels.any { pick.station in it })
        }
        // Every row opens its detail and offers the moves a drag would do:
        // the first only down, the last only up.
        val moveUp = string(R.string.move_up)
        val moveDown = string(R.string.move_down)
        for (index in 0 until favoriteCount) {
            val row = rows[index]
            row.assertHasClickAction()
            if (index > 0) row.assert(hasCustomAction(moveUp))
            if (index < favoriteCount - 1) row.assert(hasCustomAction(moveDown))
        }
        rows[0].assert(!hasCustomAction(moveUp))
        rows[favoriteCount - 1].assert(!hasCustomAction(moveDown))

        // One star per row, a named button (not an unlabeled icon).
        compose.onAllNodes(hasContentDescription(string(R.string.fav_remove)) and hasRole(Role.Button))
            .assertCountEquals(favoriteCount)
    }

    @Test
    fun toolbarButtonsHaveNamesAndRoles() = launch(favorites = true) {
        waitForFavorites()
        listOf(
            R.string.about_open,
            R.string.sort,
            R.string.action_refresh,
            R.string.appearance_dark,
            R.string.alerts_title,
        ).forEach { label ->
            compose.onNode(hasContentDescription(string(label)) and hasRole(Role.Button))
                .assertHasClickAction()
        }
        // The nearby entry above the search field: visible text is the name.
        compose.onNode(hasText(string(R.string.nearby_show)) and hasRole(Role.Button)).assertHasClickAction()
    }

    @Test
    fun moveActionReordersAndAnnouncesThePosition() = launch(favorites = true) {
        waitForFavorites()
        val rows = compose.onAllNodes(isElevatorRow())
        val first = rows[0].label()
        val second = rows[1].label()
        val station = storedFavorites().first().stationName

        rows[0].performCustomAction(string(R.string.move_down))
        compose.waitUntil(TIMEOUT) { rows[0].label() == second }
        assertEquals(first, rows[1].label())

        // Spoken through the polite live region above the list.
        waitFor(
            hasContentDescription(string(R.string.moved_announcement, station, 2, favoriteCount)),
            useUnmergedTree = true,
        )
    }

    @Test
    fun emptyListShowsNoListActions() = launch(favorites = false) {
        waitFor(hasText(string(R.string.title_favorites)))
        checkScreen()
        compose.onAllNodesWithContentDescription(string(R.string.action_refresh)).assertCountEquals(0)
        compose.onAllNodesWithContentDescription(string(R.string.alerts_title)).assertCountEquals(0)
    }

    private fun SemanticsNodeInteraction.performCustomAction(label: String) {
        val action = fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == label }
        compose.runOnUiThread { action.action() }
        compose.waitForIdle()
    }
}
