package com.a11yland.hissi

import androidx.annotation.StringRes
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.test.platform.app.InstrumentationRegistry
import com.a11yland.hissi.core.DemoFixtures
import com.a11yland.hissi.core.FavoriteFeedback
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.annotation.Config

// The favorites screen: rows, headline, toolbar and the move actions that
// stand in for the drag.
class FavoritesUiTest : HissiUiTest() {
    private val favoriteCount get() = DemoFixtures.favoritePicks.size

    @Test
    fun rowsSpeakStationThenStatusAndCarryTheirActions() = launch(favorites = true) {
        waitForFavorites()
        checkScreen()

        compose.onNode(hasText(string(R.string.title_favorites)) and isHeading()).assertExists()

        val rows = compose.onAllNodes(isElevatorRow())
        rows.assertCountEquals(favoriteCount)
        val labels = rows.fetchSemanticsNodes().map {
            it.config[SemanticsProperties.ContentDescription].joinToString()
        }
        DemoFixtures.favoritePicks.forEach { pick ->
            // Which elevator first, then its status, as on iOS.
            val label = labels.firstOrNull { it.startsWith(pick.station) }
            assertTrue("no row starting with ${pick.station}: $labels", label != null)
            assertTrue("no status after the station: $label", statusWords.any { ", $it" in label!! })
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
            R.string.notifications_title,
            // Icon only in the app bar; the name is the former button text.
            R.string.nearby_show,
        ).forEach { label ->
            compose.onNode(hasContentDescription(string(label)) and hasRole(Role.Button))
                .assertHasClickAction()
        }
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
        waitForAnnouncement(string(R.string.moved_announcement, station, 2, favoriteCount))
    }

    // "Reihenfolge ändern" (Hissi#14): arrows in every row, usable by tap and
    // keyboard, instead of the star.
    @Test
    fun reorderModeMovesRowsWithNamedButtons() = launchForKeyboard {
        waitForFavorites()
        compose.onNode(hasContentDescription(string(R.string.sort)) and hasRole(Role.Button)).performClick()
        compose.onNode(hasText(string(R.string.reorder_start))).performClick()
        waitFor(hasText(string(R.string.reorder_hint)))
        checkScreen()

        // No star next to the arrows, so a mistap removes nothing.
        compose.onAllNodes(button(R.string.fav_remove)).assertCountEquals(0)
        // Each arrow names its row.
        val up = compose.onAllNodes(arrow(R.string.move_up_named))
        val down = compose.onAllNodes(arrow(R.string.move_down_named))
        up.assertCountEquals(favoriteCount)
        down.assertCountEquals(favoriteCount)
        up[0].assertIsNotEnabled()
        down[0].assertIsEnabled()
        up[favoriteCount - 1].assertIsEnabled()
        down[favoriteCount - 1].assertIsNotEnabled()

        val rows = compose.onAllNodes(isElevatorRow())
        val first = rows[0].label()
        val second = rows[1].label()
        val station = storedFavorites().first().stationName
        down[0].performClick()
        compose.waitUntil(TIMEOUT) { rows[0].label() == second }
        assertEquals(first, rows[1].label())
        waitForAnnouncement(string(R.string.moved_announcement, station, 2, favoriteCount))

        // Back at the top the up arrow is disabled: the focus goes to the
        // row's other arrow instead of being lost.
        up[1].pressEnter()
        compose.waitUntil(TIMEOUT) { rows[0].label() == first }
        waitForAnnouncement(string(R.string.moved_announcement, station, 1, favoriteCount))
        waitForFocus(down[0])

        compose.onNode(hasText(string(R.string.reorder_done)) and hasRole(Role.Button)).performClick()
        compose.onAllNodes(arrow(R.string.move_up_named)).assertCountEquals(0)
        compose.onAllNodes(button(R.string.fav_remove)).assertCountEquals(favoriteCount)
    }

    // Removing by the star (Hissi#28): announced, undoable, and the focus
    // goes on to the next row instead of being lost with the removed one.
    @Test
    fun removalIsAnnouncedAndCanBeUndone() = launchForKeyboard {
        waitForFavorites()
        val rows = compose.onAllNodes(isElevatorRow())
        val labels = List(favoriteCount) { rows[it].label() }
        val removed = storedFavorites().first()
        val subject = FavoriteFeedback.subject(removed)

        compose.onAllNodes(button(R.string.fav_remove))[0].pressEnter()
        val undo = hasText(string(R.string.undo)) and hasRole(Role.Button)
        waitFor(undo)
        waitForAnnouncement(string(R.string.fav_removed_announcement, subject))
        checkScreen()
        rows.assertCountEquals(favoriteCount - 1)
        assertEquals(labels[1], rows[0].label())
        waitForFocus(rows[0])
        assertTrue("still stored", storedFavorites().none { it.id == removed.id })

        compose.onNode(undo).pressEnter()
        compose.waitUntil(TIMEOUT) { rows.fetchSemanticsNodes().size == favoriteCount }
        waitForAnnouncement(string(R.string.fav_added_announcement, subject))
        assertEquals(labels, List(favoriteCount) { rows[it].label() })
        waitForFocus(rows[0])
        compose.onAllNodes(undo).assertCountEquals(0)
        assertTrue("not stored again", storedFavorites().any { it.id == removed.id })
    }

    // Too narrow for every action: appearance and alerts move into "Weitere
    // Optionen", sort, refresh and nearby stay (FR19a).
    @Test
    @Config(qualifiers = "de-w280dp-h653dp-port")
    fun narrowScreenMovesActionsIntoTheOverflowMenu() = launch(favorites = true) {
        waitForFavorites()
        checkScreen()
        listOf(R.string.sort, R.string.action_refresh, R.string.nearby_show).forEach { label ->
            compose.onNode(button(label)).assertHasClickAction()
        }
        compose.onAllNodes(button(R.string.appearance_dark)).assertCountEquals(0)
        compose.onAllNodes(button(R.string.notifications_title)).assertCountEquals(0)

        compose.onNode(button(R.string.more_options)).performClick()
        waitFor(hasText(string(R.string.appearance_dark)))
        checkScreen()
        compose.onNode(hasText(string(R.string.notifications_title))).performClick()
        waitFor(hasText(string(R.string.alerts_standing_title)) and hasText(string(R.string.alerts_hint)))
    }

    @Test
    fun emptyListShowsNoListActions() = launch(favorites = false) {
        waitFor(hasText(string(R.string.title_favorites)))
        checkScreen()
        compose.onAllNodesWithContentDescription(string(R.string.action_refresh)).assertCountEquals(0)
        compose.onAllNodesWithContentDescription(string(R.string.notifications_title)).assertCountEquals(0)
    }

    private fun button(@StringRes label: Int) =
        hasContentDescription(string(label)) and hasRole(Role.Button)

    // An arrow of the reorder mode: a button named after one of the favorites.
    private fun arrow(@StringRes label: Int): SemanticsMatcher {
        val names = storedFavorites().map { string(label, FavoriteFeedback.subject(it)) }.toSet()
        return SemanticsMatcher("arrow button named after its row") { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it in names } == true
        } and hasRole(Role.Button)
    }

    private fun waitForAnnouncement(text: String) =
        waitFor(hasContentDescription(text), useUnmergedTree = true)

    // The app moves the focus for keyboard and screen reader users only, and
    // in touch mode (Robolectric's default) buttons take none. Set before the
    // launch: Robolectric applies it to new windows only.
    private fun launchForKeyboard(block: () -> Unit) {
        InstrumentationRegistry.getInstrumentation().setInTouchMode(false)
        launch(favorites = true) { block() }
    }

    @OptIn(ExperimentalTestApi::class)
    private fun SemanticsNodeInteraction.pressEnter() {
        requestFocus()
        assertIsFocused()
        performKeyInput { pressKey(Key.Enter) }
    }

    private fun waitForFocus(node: SemanticsNodeInteraction) {
        compose.waitUntil(TIMEOUT) {
            node.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Focused) == true
        }
    }

    private fun SemanticsNodeInteraction.performCustomAction(label: String) {
        val action = fetchSemanticsNode().config[SemanticsActions.CustomActions].first { it.label == label }
        compose.runOnUiThread { action.action() }
        compose.waitForIdle()
    }
}
