package com.a11yland.hissi

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.performClick
import org.junit.Test

// The alerts sheet behind the bell: one switch whose name is the title and
// the hint, instead of a bare switch beside a text read separately.
class AlertsSheetUiTest : HissiUiTest() {
    @Test
    fun alertsToggleIsOneNamedSwitch() = launch(favorites = true) {
        waitForFavorites()
        compose.onNode(hasContentDescription(string(R.string.alerts_title)) and hasRole(Role.Button)).performClick()

        val toggle = isToggleable() and hasRole(Role.Switch) and
            hasText(string(R.string.alerts_title)) and hasText(string(R.string.alerts_hint))
        waitFor(toggle)
        checkScreen()
        compose.onNode(toggle).assertIsOff()
    }
}
