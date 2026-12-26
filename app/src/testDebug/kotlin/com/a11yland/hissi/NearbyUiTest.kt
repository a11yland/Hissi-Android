package com.a11yland.hissi

import android.Manifest
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf

// The nearby screen at Alexanderplatz: a screen of its own (FR19a), whose
// rows open the station, not the search.
class NearbyUiTest : HissiUiTest() {
    @Before
    fun standOnAlexanderplatz() {
        shadowOf(app).grantPermissions(
            Manifest.permission.ACCESS_FINE_LOCATION,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        )
        val manager = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        shadowOf(manager).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(manager).setLastKnownLocation(
            LocationManager.GPS_PROVIDER,
            Location(LocationManager.GPS_PROVIDER).apply {
                latitude = 52.5219
                longitude = 13.4132
                time = System.currentTimeMillis()
                elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            },
        )
    }

    @Test
    fun rowOpensTheStationAndBackReturnsToTheList() = launch(favorites = true) {
        openNearby()
        nearbyRow(ALEXANDERPLATZ).performClick()

        // Announced as a new screen, named by a heading, all six elevators.
        waitFor(hasPaneTitle(ALEXANDERPLATZ), useUnmergedTree = true)
        checkScreen()
        compose.onNode(isHeading() and hasText(ALEXANDERPLATZ)).assertExists()
        compose.onAllNodes(isElevatorRow()).assertCountEquals(6)

        // An elevator opens on top; back leads to the station, then the list.
        compose.onAllNodes(isElevatorRow()).onFirst().performClick()
        waitFor(hasText(string(R.string.field_elevator)))
        back().performClick()
        waitFor(isElevatorRow())
        compose.onAllNodes(isElevatorRow()).assertCountEquals(6)
        back().performClick()
        assertNearbyListWithoutKeyboard()

        // The search was not used, so nothing entered it.
        compose.onNode(hasSetTextAction() and hasText(ALEXANDERPLATZ)).assertDoesNotExist()
    }

    @Test
    fun stationWithOneElevatorOpensItsDetail() = launch(favorites = true) {
        openNearby()
        nearbyRow(SCHILLINGSTRASSE).performClick()

        waitFor(hasPaneTitle(SCHILLINGSTRASSE), useUnmergedTree = true)
        compose.onNode(hasText(string(R.string.field_elevator))).assertExists()
        back().performClick()
        assertNearbyListWithoutKeyboard()
    }

    @Test
    fun closingTheNearbyScreenAfterAStationLeadsToTheFavorites() = launch(favorites = true) {
        openNearby()
        nearbyRow(ALEXANDERPLATZ).performClick()
        waitFor(hasPaneTitle(ALEXANDERPLATZ), useUnmergedTree = true)
        back().performClick()
        waitFor(isNearbyRow(ALEXANDERPLATZ))

        compose.onNode(hasContentDescription(string(R.string.show_favorites)) and hasRole(Role.Button)).performClick()
        waitFor(hasText(string(R.string.title_favorites)) and isHeading() and isFocused())
    }

    // Titled "In deiner Nähe" with the radius below, as one heading; no
    // recent searches, and the search field stays out of focus.
    @Test
    fun nearbyIsAScreenOfItsOwn() = launch(favorites = true) {
        openNearby()
        // It has the focus: the nearby button that was tapped is gone (2.4.3).
        waitFor(
            isHeading() and hasText(string(R.string.title_nearby)) and
                hasText(string(R.string.nearby_within, "1 km")) and isFocused(),
        )
        compose.onNode(hasText(string(R.string.title_recents))).assertDoesNotExist()
        compose.onNode(hasText(string(R.string.title_favorites))).assertDoesNotExist()
        compose.onNode(hasSetTextAction()).assertIsNotFocused()
        // The logo belongs to the favorites, the home screen (FR24).
        compose.onNode(hasContentDescription(string(R.string.about_open))).assertDoesNotExist()
        checkScreen()

        // Opening the search leaves it.
        compose.onNode(hasSetTextAction()).performClick()
        waitFor(hasText(string(R.string.title_search)) and isHeading())
        assertTrue(compose.onAllNodes(isNearbyRow(ALEXANDERPLATZ)).fetchSemanticsNodes().isEmpty())
    }

    private fun openNearby() {
        waitForFavorites()
        compose.onNode(hasContentDescription(string(R.string.nearby_show)) and hasRole(Role.Button)).performClick()
        waitFor(isNearbyRow(ALEXANDERPLATZ))
    }

    private fun assertNearbyListWithoutKeyboard() {
        waitFor(isNearbyRow(ALEXANDERPLATZ))
        assertTrue(compose.onAllNodes(isElevatorRow()).fetchSemanticsNodes().isEmpty())
        compose.onNode(hasSetTextAction()).assertIsNotFocused()
        checkScreen()
    }

    private fun back() = compose.onNode(hasContentDescription(string(R.string.action_back)) and hasRole(Role.Button))

    private fun isNearbyRow(station: String): SemanticsMatcher =
        hasText(station) and SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick)

    private fun nearbyRow(station: String) = compose.onNode(isNearbyRow(station))

    private companion object {
        const val ALEXANDERPLATZ = "Alexanderplatz Bahnhof (Berlin)"
        const val SCHILLINGSTRASSE = "Schillingstraße (Berlin)"
    }
}
