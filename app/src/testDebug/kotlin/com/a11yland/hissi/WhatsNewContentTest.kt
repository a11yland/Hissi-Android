package com.a11yland.hissi

import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.a11yland.hissi.core.WelcomeGate
import com.a11yland.hissi.ui.WhatsNewContent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// WelcomeGate.curatedVersions decides whether "Was ist neu" shows,
// WhatsNewContent what it says. A version in one but not in the other gives
// an empty sheet or none at all, without an error.
@RunWith(AndroidJUnit4::class)
class WhatsNewContentTest {
    @get:Rule
    val compose = createComposeRule()

    // Title and version are always there; the rows come on top.
    private fun rows(): Int =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text))
            .fetchSemanticsNodes().size - 2

    @Test
    fun everyCuratedVersionHasRows() {
        var version by mutableStateOf(WelcomeGate.curatedVersions.first())
        compose.setContent { Column { WhatsNewContent(version) } }
        for (curated in WelcomeGate.curatedVersions) {
            version = curated
            compose.waitForIdle()
            assertTrue("no rows for $curated", rows() > 0)
        }
    }

    @Test
    fun versionWithoutNotesHasNoRows() {
        compose.setContent { Column { WhatsNewContent("0.0") } }
        assertEquals(0, rows())
    }
}
