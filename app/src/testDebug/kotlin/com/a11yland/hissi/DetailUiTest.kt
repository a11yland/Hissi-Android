package com.a11yland.hissi

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import org.junit.Test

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
        compose.onNode(isHeading() and hasContentDescription(station), useUnmergedTree = true).assertExists()
        compose.onNode(hasContentDescription(string(R.string.action_back)) and hasRole(Role.Button))
            .assertHasClickAction()
        compose.onNode(hasContentDescription(string(R.string.fav_remove)) and hasRole(Role.Button))
            .assertHasClickAction()

        // Back lands on the favorites again.
        compose.onNode(hasContentDescription(string(R.string.action_back)) and hasRole(Role.Button)).performClick()
        waitFor(hasText(string(R.string.title_favorites)) and isHeading())
    }
}
