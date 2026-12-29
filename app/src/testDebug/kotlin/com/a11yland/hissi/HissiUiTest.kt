package com.a11yland.hissi

import android.content.Intent
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isEnabled
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.testing.WorkManagerTestInitHelper
import com.a11yland.hissi.core.DemoFixtures
import com.a11yland.hissi.data.DemoMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// Compose UI tests on the JVM (Robolectric) for the core flows — the
// automated half of the accessibility checks (Hissi#15); the manual
// checklist is in ACCESSIBILITY.md. Each test starts MainActivity in demo
// mode (DemoMode: the bundled seed with fixed statuses, no network), like
// the Play screenshot tests. Three layers: the Accessibility Test Framework
// on every action (enableAccessibilityChecks — under Robolectric it
// evaluates Views only, not composables, so for this app it checks next to
// nothing; it is on so that a View-based screen is covered when one
// appears), SemanticsChecks over every screen a test visits (names of all
// actionable nodes, target sizes of those wholly on screen), and the
// semantics the app promises asserted explicitly. German, the source
// language; strings are read from the resources, so a reworded label does
// not break a test.
//
// Debug only (app/src/testDebug): release builds ignore DemoMode.
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "de-w411dp-h891dp-port")
// Native graphics only so ATF does not crash: before every check it takes a
// screenshot of the window, and drawing Compose vector icons into a bitmap
// fails under Robolectric's legacy graphics (Bitmap.createBitmap returns
// null). Nothing reads the pixels — ATF evaluates no composables here.
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class HissiUiTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    protected val app: HissiApplication
        get() = ApplicationProvider.getApplicationContext()

    protected fun string(@StringRes id: Int, vararg args: Any): String = app.getString(id, *args)

    @Before
    fun setUpUiTest() {
        DemoMode.requested = true
        // launch() switches the alerts off, which cancels their work.
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        compose.enableAccessibilityChecks()
    }

    // Stored state before the activity starts: the demo favorites or none,
    // alerts and live status off, onboarding done (or not). Set explicitly every time — the
    // DataStore instances outlive a single test in Robolectric's sandbox.
    protected fun launch(
        favorites: Boolean,
        onboarded: Boolean = true,
        intent: Intent = Intent(app, MainActivity::class.java),
        block: (ActivityScenario<MainActivity>) -> Unit,
    ) {
        runBlocking {
            val container = app.container
            container.favorites.replaceAll(
                if (favorites) {
                    DemoFixtures.favorites(container.demoCatalog(), System.currentTimeMillis())
                } else {
                    emptyList()
                },
            )
            container.alerts.setEnabled(false)
            container.liveStatus.stop()
            if (onboarded) container.onboarding.markWelcomeSeen()
        }
        ActivityScenario.launch<MainActivity>(intent).use { scenario ->
            compose.waitForIdle()
            block(scenario)
        }
    }

    protected fun waitFor(matcher: SemanticsMatcher, useUnmergedTree: Boolean = false) {
        compose.waitUntil(TIMEOUT) {
            compose.onAllNodes(matcher, useUnmergedTree).fetchSemanticsNodes().isNotEmpty()
        }
    }

    // The stored favorites in the order the list shows them.
    protected fun storedFavorites() = runBlocking { app.container.favorites.load() }

    // The demo favorites on screen and the refresh on launch done: it writes
    // the list back when it lands, which would undo a move made meanwhile.
    // The refresh button is disabled while it runs.
    protected fun waitForFavorites() {
        waitFor(mentions(DemoFixtures.favoritePicks.first().station))
        waitFor(hasContentDescription(string(R.string.action_refresh)) and isEnabled())
    }

    // The whole screen as it stands: ATF (actions run it on their own too)
    // and the semantics checks that cover composables (SemanticsChecks).
    protected fun checkScreen() {
        compose.onRoot().tryPerformAccessibilityChecks()
        val findings = SemanticsChecks.findings(compose)
        assertTrue("accessibility findings:\n" + findings.joinToString("\n"), findings.isEmpty())
    }

    // Elevator rows and search headers replace their children's text with one
    // spoken contentDescription (clearAndSetSemantics), so a text-only
    // matcher never sees a station name there.
    protected fun mentions(text: String): SemanticsMatcher =
        hasText(text, substring = true) or hasContentDescription(text, substring = true)

    protected val statusWords: List<String>
        get() = listOf(R.string.status_working, R.string.status_broken, R.string.status_unknown)
            .map(::string)

    // An elevator row: one node whose spoken label names the elevator and
    // then its status (ElevatorRow).
    protected fun isElevatorRow(): SemanticsMatcher =
        SemanticsMatcher("elevator row, station before status") { node ->
            val label = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
            label != null && statusWords.any { ", $it" in label }
        }

    protected fun SemanticsNodeInteraction.label(): String =
        fetchSemanticsNode().config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
            ?: fetchSemanticsNode().config.getOrNull(SemanticsProperties.Text)?.joinToString().orEmpty()

    protected companion object {
        const val TIMEOUT = 10_000L
    }
}
