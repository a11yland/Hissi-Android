package com.a11yland.hissi

import android.content.Intent
import android.net.Uri
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isFocused
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Test

// The printed QR code https://hissi.app/app: with the app installed it opens
// the station search, from a cold start and from any open screen. Whether
// Android hands the link to the app at all is settled by the verification
// against hissi.app and needs a device.
class AppLinkUiTest : HissiUiTest() {
    private fun link(url: String = "https://hissi.app/app") =
        Intent(Intent.ACTION_VIEW, Uri.parse(url))
            .addCategory(Intent.CATEGORY_BROWSABLE)
            .setPackage(app.packageName)

    @Test
    fun onlyThePrintedAddressIsClaimed() {
        fun claimed(url: String) = app.packageManager.queryIntentActivities(link(url), 0).size
        for (url in listOf("https://hissi.app/app", "https://hissi.app/app/", "https://hissi.app/app?a=b")) {
            assertEquals(url, 1, claimed(url))
        }
        for (url in listOf("https://hissi.app/", "https://hissi.app/apple", "https://hissi.app/app/x")) {
            assertEquals(url, 0, claimed(url))
        }
    }

    @Test
    fun coldStartOpensTheSearch() = launch(
        favorites = true,
        intent = link().setClass(app, MainActivity::class.java),
    ) {
        waitForOpenSearch()
        checkScreen()
    }

    @Test
    fun leavesAnOpenElevatorAndDropsTheQuery() = launch(favorites = true) { scenario ->
        waitForFavorites()
        val field = compose.onNode(hasSetTextAction() and hasText(string(R.string.search_prompt)))
        field.performClick()
        field.performTextInput("Alexanderplatz")
        waitFor(isElevatorRow())
        compose.onAllNodes(isElevatorRow()).onFirst().performClick()
        waitFor(hasText(string(R.string.field_elevator)))

        scan(scenario)
        waitForOpenSearch()
        compose.onNode(hasSetTextAction() and hasText("Alexanderplatz")).assertDoesNotExist()
    }

    @Test
    fun closesAnOpenSheet() = launch(favorites = true) { scenario ->
        waitForFavorites()
        compose.onNode(hasContentDescription(string(R.string.about_open)) and hasRole(Role.Button))
            .performClick()
        val about = hasText(string(R.string.about_support))
        waitFor(about)

        scan(scenario)
        waitForOpenSearch()
        compose.onNode(about).assertDoesNotExist()
    }

    // A rotation starts the activity again with the intent it still holds.
    @Test
    fun rotationDoesNotOpenTheSearchAgain() = launch(
        favorites = true,
        intent = link().setClass(app, MainActivity::class.java),
    ) { scenario ->
        waitForOpenSearch()
        compose.onNode(hasContentDescription(string(R.string.show_favorites))).performClick()
        val favorites = hasText(string(R.string.title_favorites)) and isHeading()
        waitFor(favorites)
        scenario.recreate()
        waitForFavorites()
        compose.onNode(favorites).assertExists()
    }

    private fun scan(scenario: ActivityScenario<MainActivity>) = scenario.onActivity {
        InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(it, link())
    }

    private fun waitForOpenSearch() {
        waitFor(hasSetTextAction() and hasText(string(R.string.search_prompt)) and isFocused())
        compose.onNode(hasText(string(R.string.title_search)) and isHeading()).assertExists()
    }
}
