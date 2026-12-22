package com.a11yland.hissi

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

// SemanticsChecks itself: each check fires on the mistake it exists for and
// stays quiet on a correct control, so a green UI test means something.
@RunWith(AndroidJUnit4::class)
class SemanticsChecksTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun iconButtonWithoutContentDescriptionHasNoName() {
        compose.setContent {
            IconButton(onClick = {}) { Icon(Icons.Filled.Star, contentDescription = null) }
        }
        val findings = SemanticsChecks.findings(compose)
        assertEquals(findings.toString(), 1, findings.size)
        assertEquals("no accessible name", findings.single().problem)
    }

    @Test
    fun clickableBelow44DpIsTooSmall() {
        compose.setContent {
            Box(
                Modifier
                    .size(20.dp)
                    .semantics { contentDescription = "Klein" }
                    .clickable {},
            )
        }
        val findings = SemanticsChecks.findings(compose)
        assertEquals(findings.toString(), 1, findings.size)
        assertEquals("Klein", findings.single().node)
        assertTrue(findings.single().problem, findings.single().problem.startsWith("target 20 × 20 dp"))
    }

    @Test
    fun namedButtonOf48DpPasses() {
        compose.setContent {
            Button(onClick = {}, modifier = Modifier.heightIn(min = 48.dp)) { Text("Schließen") }
        }
        assertEquals(emptyList<SemanticsChecks.Finding>(), SemanticsChecks.findings(compose))
    }
}
