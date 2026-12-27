package com.a11yland.hissi

import android.content.Context
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.accessibility.enableAccessibilityChecks
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.tryPerformAccessibilityChecks
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.a11yland.hissi.core.DisruptionHistory
import com.a11yland.hissi.ui.DisruptionHistorySection
import java.time.Duration
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

// The section alone, with a fixed history: the wording of the rows (German,
// the test's locale), the reveal behind "Alle anzeigen" and back, and the good case.
// The detail screen's own test is DetailUiTest.disruptionHistoryIsTheLastSectionAndAHeading.
// Own compose rule, not HissiUiTest's: the section is composed directly.
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "de-w411dp-h891dp-port")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DisruptionHistorySectionUiTest {
    @get:Rule
    val compose = createComposeRule()

    private val app: Context get() = ApplicationProvider.getApplicationContext()

    private val start = Instant.parse("2026-12-03T07:00:00Z") // 3 Dec, 08:00 Berlin

    @Before
    fun enableChecks() {
        compose.enableAccessibilityChecks()
    }

    // The same check HissiUiTest.checkScreen runs on the screens: ATF and
    // SemanticsChecks (names, target sizes).
    private fun checkScreen() {
        compose.onRoot().tryPerformAccessibilityChecks()
        val findings = SemanticsChecks.findings(compose)
        assertTrue("accessibility findings:\n" + findings.joinToString("\n"), findings.isEmpty())
    }

    private fun show(display: DisruptionHistory.Display) {
        compose.setContent {
            MaterialTheme { DisruptionHistorySection(display) }
        }
    }

    private fun disruptions(count: Int) = DisruptionHistory.Display.Disruptions(
        DisruptionHistory.Summary(
            disruptions = (0 until count).map { offset ->
                val begin = start.plus(Duration.ofDays(offset.toLong()))
                DisruptionHistory.Disruption(begin, begin.plus(Duration.ofHours(2)))
            }.reversed(),
            total = Duration.ofHours(2L * count),
        ),
    )

    @Test
    fun rowsSpeakTheDayAndTheDuration() {
        val ended = DisruptionHistory.Disruption(start, start.plus(Duration.ofHours(52)))
        show(
            DisruptionHistory.Display.Disruptions(
                DisruptionHistory.Summary(listOf(ended), Duration.ofHours(52)),
            ),
        )
        compose.onNode(hasText("Ab 3. Dezember, 2 Tage 4 Stunden")).assertIsDisplayed()
        compose.onNode(hasText("1 Störung in 90 Tagen, zusammen 2 Tage 4 Stunden")).assertIsDisplayed()
    }

    @Test
    fun aRunningDisruptionSaysSince() {
        val running = DisruptionHistory.Disruption(start, end = null)
        show(
            DisruptionHistory.Display.Disruptions(
                DisruptionHistory.Summary(listOf(running), Duration.ofHours(5)),
            ),
        )
        compose.onNode(hasText("Seit 3. Dezember, dauert an")).assertIsDisplayed()
    }

    @Test
    fun goodCaseSaysNoDisruption() {
        show(DisruptionHistory.Display.Clear)
        compose.onNode(hasText(title()) and isHeading()).assertIsDisplayed()
        compose.onNode(hasText("Keine Störung gemeldet in 90 Tagen")).assertIsDisplayed()
        checkScreen()
    }

    // Five rows show; "Alle anzeigen" (48 dp) reveals the rest and stays in
    // place as "Weniger anzeigen", so the focus is not lost.
    @Test
    fun showAllRevealsTheRestAndTurnsIntoShowFewer() {
        show(disruptions(7))
        val rows = hasText("Ab ", substring = true)
        assertEquals(5, compose.onAllNodes(rows).fetchSemanticsNodes().size)
        compose.onNode(hasText(showAll()) and hasRole(Role.Button))
            .performClick()
        assertEquals(7, compose.onAllNodes(rows).fetchSemanticsNodes().size)
        compose.onAllNodes(hasText(showAll())).assertCountEquals(0)
        checkScreen()
        compose.onNode(hasText(showFewer()) and hasRole(Role.Button))
            .performClick()
        assertEquals(5, compose.onAllNodes(rows).fetchSemanticsNodes().size)
        compose.onNode(hasText(showAll()) and hasRole(Role.Button)).assertIsDisplayed()
    }

    // Up to five disruptions need no button.
    @Test
    fun fiveDisruptionsShowNoButton() {
        show(disruptions(5))
        compose.onAllNodes(hasText(showAll())).assertCountEquals(0)
        compose.onAllNodes(hasText(showFewer())).assertCountEquals(0)
    }

    private fun title() = app.getString(R.string.history_title)

    private fun showAll() = app.getString(R.string.history_show_all)

    private fun showFewer() = app.getString(R.string.history_show_fewer)

    @Test
    fun hiddenDrawsNothing() {
        show(DisruptionHistory.Display.Hidden)
        compose.onAllNodes(hasText(title())).assertCountEquals(0)
    }
}
