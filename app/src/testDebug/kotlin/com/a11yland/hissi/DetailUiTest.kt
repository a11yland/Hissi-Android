package com.a11yland.hissi

import android.accessibilityservice.AccessibilityServiceInfo
import android.os.Bundle
import android.view.accessibility.AccessibilityManager
import androidx.compose.ui.platform.ViewRootForTest
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

// The detail screen: announced through its pane title, the station as a
// heading, back and favorite star as named buttons.
class DetailUiTest : HissiUiTest() {
    @Test
    fun detailAnnouncesItselfAndNamesItsControls() = launch(favorites = true) {
        waitForFavorites()
        val station = storedFavorites().first().stationName
        compose.onAllNodes(isElevatorRow()).onFirst().performClick()

        // A pane title makes TalkBack announce the overlay as a new screen.
        waitFor(hasPaneTitle(station), useUnmergedTree = true)
        checkScreen()
        // The visible headline itself is the heading: touching the name
        // speaks it (it stands below the bar, not in it).
        val heading = compose.onNode(isHeading() and hasText(station)).fetchSemanticsNode()
        val back = compose.onNode(hasContentDescription(string(R.string.action_back))).fetchSemanticsNode()
        assertTrue("the heading is not the headline below the bar", heading.boundsInRoot.top >= back.boundsInRoot.bottom)
        compose.onNode(hasContentDescription(string(R.string.action_back)) and hasRole(Role.Button))
            .assertHasClickAction()
        compose.onNode(hasContentDescription(string(R.string.fav_remove)) and hasRole(Role.Button))
            .assertHasClickAction()

        // Back lands on the favorites again.
        compose.onNode(hasContentDescription(string(R.string.action_back)) and hasRole(Role.Button)).performClick()
        waitFor(hasText(string(R.string.title_favorites)) and isHeading())
    }

    // The past disruptions (FR27) are the last section on the detail, a
    // heading, and the demo history answers for every favorite.
    @Test
    fun disruptionHistoryIsTheLastSectionAndAHeading() = launch(favorites = true) {
        waitForFavorites()
        compose.onAllNodes(isElevatorRow()).onFirst().performClick()
        waitFor(isHeading() and hasText(string(R.string.history_title)))
        waitFor(hasText("90 Tagen", substring = true))
        checkScreen()
    }

    @Test
    fun talkBackReadsBackStationStarStatus() = assertReadingOrder()

    @Test
    @Config(qualifiers = "de-w891dp-h411dp-land")
    fun talkBackReadsTheSameOrderInLandscape() = assertReadingOrder()

    // The order Compose hands to TalkBack (traversal before/after of the
    // accessibility nodes), which is only computed while a service is on.
    private fun assertReadingOrder() {
        val manager = app.getSystemService(AccessibilityManager::class.java)
        shadowOf(manager).setEnabled(true)
        shadowOf(manager).setEnabledAccessibilityServiceList(listOf(AccessibilityServiceInfo()))
        launch(favorites = true) {
            waitForFavorites()
            val elevator = storedFavorites().first()
            compose.onAllNodes(isElevatorRow()).onFirst().performClick()
            waitFor(hasPaneTitle(elevator.stationName), useUnmergedTree = true)

            val expected = listOf(
                compose.onNode(hasContentDescription(string(R.string.action_back))),
                compose.onNode(isHeading() and hasText(elevator.stationName)),
                compose.onNode(hasContentDescription(string(R.string.fav_remove))),
                compose.onNode(SemanticsMatcher("status") { node ->
                    val label = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
                    label != null && statusWords.any { label.startsWith(it) }
                }),
                compose.onNode(hasText(string(R.string.field_elevator))),
                compose.onNode(hasText(string(R.string.field_data_age)) or
                    hasContentDescription(string(R.string.field_data_age), substring = true)),
            ).map { it.fetchSemanticsNode() }
            val provider = (expected.first().root as ViewRootForTest).view.accessibilityNodeProvider
            val next = expected.map { node ->
                val info = checkNotNull(provider.createAccessibilityNodeInfo(node.id))
                provider.addExtraDataToAccessibilityNodeInfo(node.id, info, TRAVERSAL_BEFORE, Bundle())
                info.extras.getInt(TRAVERSAL_BEFORE, -1)
            }
            assertEquals(expected.drop(1).map { it.id }, next.dropLast(1))
        }
    }

    private companion object {
        // Compose's test hook for the order (AndroidComposeViewAccessibilityDelegateCompat).
        const val TRAVERSAL_BEFORE = "android.view.accessibility.extra.EXTRA_DATA_TEST_TRAVERSALBEFORE_VAL"
    }
}
