package com.a11yland.hissi

import android.content.Intent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assertHasClickAction
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.robolectric.Shadows.shadowOf

// "Über Hissi": section headings, and the way to report a barrier
// (Hissi#10) — a row whose visible text is its name (Voice Access: "Barriere
// melden"), announced as opening the browser. The rows promise 48 dp
// (LinkRow, the Material minimum for list rows), so that is what is asserted
// here; SemanticsChecks only enforces the 44 dp goal for every control.
// The expected URLs are literals, not the production constants or
// resources: a wrong link in the app must fail the test, not move with it.
class AboutSheetUiTest : HissiUiTest() {
    // "Hissi bewerten" (FR18a): first row of Feedback, above the barrier row,
    // a button that says it opens the Play Store. The market: link is the
    // literal the store must get; the https fallback is FeedbackLinksTest's.
    @Test
    fun rateRowIsFirstInFeedbackAndOpensThePlayStore() = launch(favorites = false) {
        openAbout()
        val row = compose.onNode(
            hasText(string(R.string.about_rate)) and hasRole(Role.Button) and
                hasOnClickLabel(string(R.string.link_open_play_store)),
        )
        val barrier = compose.onNode(hasText(string(R.string.about_report_barrier)) and hasRole(Role.Button))
        row.performScrollTo()
        checkScreen()
        row.assertHasClickAction().assertHeightIsAtLeast(48.dp)
        assertTrue(row.fetchSemanticsNode().boundsInRoot.top < barrier.fetchSemanticsNode().boundsInRoot.top)

        row.performClick()
        assertEquals("market://details?id=com.a11yland.Hissi", nextViewUri())
    }

    @Test
    fun reportBarrierRowOpensTheIssueFormInTheAppLanguage() = launch(favorites = false) {
        openAbout()
        val row = compose.onNode(
            hasText(string(R.string.about_report_barrier)) and hasRole(Role.Button) and
                hasOnClickLabel(string(R.string.link_open_browser)),
        )
        row.performScrollTo()
        checkScreen()
        row.assertHasClickAction().assertHeightIsAtLeast(48.dp)
        compose.onNode(hasText(string(R.string.about_feedback_title)) and isHeading()).assertExists()

        row.performClick()
        // The German form (the tests' locale) with app, device and system
        // prefilled; the exact value is FeedbackLinksTest's job in :core.
        val uri = nextViewUri().orEmpty()
        assertTrue(
            uri,
            uri.startsWith("https://github.com/a11yland/Hissi/issues/new?template=barriere-melden.yml&app=Hissi%20"),
        )
    }

    @Test
    fun supportRowOpensTheSupportPage() = launch(favorites = false) {
        openAbout()
        val row = compose.onNode(hasText(string(R.string.about_support)) and hasRole(Role.Button))
        row.performScrollTo().assertHeightIsAtLeast(48.dp).performClick()
        // German, the tests' locale (HissiUiTest).
        assertEquals("https://hissi.app/support/", nextViewUri())
    }

    @Test
    fun sectionTitlesAreHeadings() = launch(favorites = false) {
        openAbout()
        listOf(R.string.about_features_title, R.string.about_data_title, R.string.about_privacy_title)
            .forEach { compose.onNode(hasText(string(it)) and isHeading()).assertExists() }
    }

    private fun openAbout() {
        waitFor(hasContentDescription(string(R.string.about_open)))
        compose.onNode(hasContentDescription(string(R.string.about_open)) and hasRole(Role.Button)).performClick()
        waitFor(hasText(string(R.string.about_report_barrier)))
    }

    private fun nextViewUri(): String? {
        val intent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW, intent?.action)
        return intent?.dataString
    }
}
