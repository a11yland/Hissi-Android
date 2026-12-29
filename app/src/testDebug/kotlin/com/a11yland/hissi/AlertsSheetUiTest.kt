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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

// The sheet behind the bell (FR28): its title, the standing alerts as one
// switch whose name is the title and the hint, and the live status card.
class AlertsSheetUiTest : HissiUiTest() {
    private val isHeading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private fun bell(label: Int) = hasContentDescription(string(label)) and hasRole(Role.Button)

    private fun openSheet() {
        waitForFavorites()
        compose.onNode(bell(R.string.alerts_title)).performClick()
        waitFor(hasText(string(R.string.alerts_title)) and isHeading)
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
    fun liveStatusCardHasAHeadingAndAStartButton() = launch(favorites = true) {
        openSheet()

        compose.onNode(hasText(string(R.string.live_status_title)) and isHeading).assertExists()
        compose.onNode(hasText(string(R.string.live_status_start_trip)) and hasRole(Role.Button)).assertExists()
        checkScreen()
    }

    // Start and stop are seen in the card and on the bell, in words.
    @Test
    fun startingAndStoppingTheLiveStatusShowsInTheCardAndOnTheBell() = launch(favorites = true) {
        openSheet()
        val start = hasText(string(R.string.live_status_start_trip)) and hasRole(Role.Button)
        val stop = hasText(string(R.string.live_status_stop)) and hasRole(Role.Button)

        compose.onNode(start).performScrollTo().performClick()
        waitFor(stop)
        waitFor(hasText(string(R.string.alerts_bell_live_status), substring = true))
        assertNotNull(app.container.liveStatus.session.value)
        compose.onNode(bell(R.string.alerts_bell_live_status)).assertExists()
        checkScreen()

        compose.onNode(stop).performScrollTo().performClick()
        waitFor(start)
        assertNull(app.container.liveStatus.session.value)
        compose.onNode(bell(R.string.alerts_title)).assertExists()
    }
}
