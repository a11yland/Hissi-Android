package com.a11yland.hissi

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

// The sheet behind the bell (FR28): its title, the standing alerts as one
// switch whose name is the title and the hint, and the live status card.
class AlertsSheetUiTest : HissiUiTest() {
    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private fun bell(label: Int) = hasContentDescription(string(label)) and hasRole(Role.Button)

    private fun openSheet() {
        waitForFavorites()
        compose.onNode(bell(R.string.notifications_title)).performClick()
        waitFor(hasText(string(R.string.notifications_title)) and isHeading)
    }

    @Test
    fun alertsToggleIsOneNamedSwitch() = launch(favorites = true) {
        openSheet()

        val toggle = isToggleable() and hasRole(Role.Switch) and
            hasText(string(R.string.alerts_standing_title)) and hasText(string(R.string.alerts_hint))
        waitFor(toggle)
        checkScreen()
        compose.onNode(toggle).assertIsOff()
    }

    @Test
    fun liveStatusCardHasAHeadingAndTwoStartButtonsSideBySide() = launch(favorites = true) {
        openSheet()

        compose.onNode(hasText(string(R.string.live_status_title)) and isHeading).assertExists()
        val trip = compose.onNode(hasContentDescription(string(R.string.live_status_start_trip_spoken)) and hasRole(Role.Button))
            .fetchSemanticsNode().boundsInRoot
        val permanent = compose.onNode(hasContentDescription(string(R.string.live_status_start_permanent_spoken)) and hasRole(Role.Button))
            .fetchSemanticsNode().boundsInRoot
        assertEquals(trip.top, permanent.top)
        // The visible "2h" is not read out.
        compose.onNode(hasText(string(R.string.live_status_start_trip))).assertDoesNotExist()
        assertEquals(trip.height, permanent.height)
        assertTrue(trip.right < permanent.left)
        // The live status comes first, the standing alerts below it (FR28).
        val toggle = compose.onNode(isToggleable() and hasRole(Role.Switch)).fetchSemanticsNode().boundsInRoot
        assertTrue(trip.bottom < toggle.top)
        checkScreen()
    }

    // Half the width does not hold "Dauerhaft" any more: no word is broken,
    // the buttons go below each other.
    @Test
    @Config(qualifiers = "de-w320dp-h891dp-port")
    fun withALargeFontTheStartButtonsStack() {
        RuntimeEnvironment.setFontScale(2f)
        launch(favorites = true) { assertStartButtonsStack() }
    }

    @Test
    @Config(qualifiers = "de-w240dp-h891dp-port")
    fun inANarrowWindowTheStartButtonsStack() = launch(favorites = true) { assertStartButtonsStack() }

    private fun assertStartButtonsStack() {
        // The narrow app bar moves the bell into its menu.
        waitForFavorites()
        if (compose.onAllNodes(bell(R.string.notifications_title)).fetchSemanticsNodes().isEmpty()) {
            compose.onNode(hasContentDescription(string(R.string.more_options))).performClick()
            waitFor(hasText(string(R.string.notifications_title)))
            compose.onNode(hasText(string(R.string.notifications_title))).performClick()
        } else {
            compose.onNode(bell(R.string.notifications_title)).performClick()
        }
        waitFor(hasContentDescription(string(R.string.live_status_start_permanent_spoken)))
        val trip = compose.onNode(hasContentDescription(string(R.string.live_status_start_trip_spoken)) and hasRole(Role.Button))
            .fetchSemanticsNode()
        val permanent = compose.onNode(hasContentDescription(string(R.string.live_status_start_permanent_spoken)) and hasRole(Role.Button))
            .fetchSemanticsNode()
        assertEquals(trip.positionInRoot.x, permanent.positionInRoot.x)
        assertTrue(trip.positionInRoot.y + trip.size.height <= permanent.positionInRoot.y)
        checkScreen()
    }

    @Test
    fun thePermanentLiveStatusRunsWithoutAnEndTime() = launch(favorites = true) {
        openSheet()
        compose.onNode(hasContentDescription(string(R.string.live_status_start_permanent_spoken)) and hasRole(Role.Button))
            .performScrollTo().performClick()
        waitFor(hasText(string(R.string.live_status_ends_when_stopped), substring = true))
        val session = app.container.liveStatus.session.value
        assertNotNull(session)
        assertNull(session?.endsAtEpochMillis)
        checkScreen()
    }

    // Start and stop are seen in the card and on the bell, in words.
    @Test
    fun startingAndStoppingTheLiveStatusShowsInTheCardAndOnTheBell() = launch(favorites = true) {
        openSheet()
        val start = hasContentDescription(string(R.string.live_status_start_trip_spoken)) and hasRole(Role.Button)
        val stop = hasText(string(R.string.live_status_stop)) and hasRole(Role.Button)

        compose.onNode(start).performScrollTo().performClick()
        waitFor(stop)
        waitFor(hasText(string(R.string.live_status_running, "").trim(), substring = true))
        assertNotNull(app.container.liveStatus.session.value)
        compose.onNode(bell(R.string.alerts_bell_live_status)).assertExists()
        checkScreen()

        compose.onNode(stop).performScrollTo().performClick()
        waitFor(start)
        assertNull(app.container.liveStatus.session.value)
        compose.onNode(bell(R.string.notifications_title)).assertExists()
    }
}
