package com.a11yland.hissi

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.ComposeTestRule

// Checks over the merged semantics tree — what TalkBack, Switch Access and
// Voice Access see. They stand in for the Accessibility Test Framework's
// name and target-size checks, which do not evaluate composable content
// under Robolectric ("Composable content is not evaluated in this
// environment"): every actionable node has a name, and every actionable node
// that lies wholly on screen is at least MIN_TARGET_DP in both directions. A
// node scrolled partly out of view is skipped, not judged by its visible
// part; its size is checked on a screen where it is whole.
object SemanticsChecks {
    // WCAG 2.5.5 (AAA) as ACCESSIBILITY.md sets the goal; 2.5.8 (AA) needs 24.
    const val MIN_TARGET_DP = 44f

    data class Finding(val node: String, val problem: String)

    fun findings(compose: ComposeTestRule): List<Finding> {
        val roots = compose.onAllNodes(isRoot()).fetchSemanticsNodes(atLeastOneRootRequired = true)
        val density = compose.density.density
        return roots.flatMap { root -> root.descendants() }.flatMap { node -> check(node, density) }
    }

    private fun check(node: SemanticsNode, density: Float): List<Finding> {
        val config = node.config
        val actionable = SemanticsActions.OnClick in config || SemanticsProperties.ToggleableState in config ||
            SemanticsActions.SetText in config
        if (!actionable || SemanticsProperties.InvisibleToUser in config) return emptyList()
        val name = (
            config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text }
            ).joinToString().trim()
        val describe = name.ifEmpty { "node #${node.id} (${config.getOrNull(SemanticsProperties.Role)})" }
        val result = mutableListOf<Finding>()
        if (name.isEmpty()) result += Finding(describe, "no accessible name")
        // The space the control's layout takes, padding and
        // minimumInteractiveComponentSize included (an IconButton: 40 dp
        // drawn, 48 dp reserved). Not touchBoundsInRoot: Compose widens any
        // small clickable's hit area to 48 dp, which would pass a 20 dp
        // control whose neighbours may well take that space.
        if (isWhollyOnScreen(node)) {
            val width = node.layoutInfo.width / density
            val height = node.layoutInfo.height / density
            if (width < MIN_TARGET_DP || height < MIN_TARGET_DP) {
                result += Finding(describe, "target %.0f × %.0f dp".format(width, height))
            }
        }
        return result
    }

    // boundsInRoot is clipped by the scroll container and the window, size
    // is not: when they differ (half a pixel of rounding aside), part of the
    // node is out of view.
    private fun isWhollyOnScreen(node: SemanticsNode): Boolean {
        val clipped = node.boundsInRoot
        return node.size.width > 0 && node.size.height > 0 &&
            clipped.width >= node.size.width - 0.5f && clipped.height >= node.size.height - 0.5f
    }

    private fun SemanticsNode.descendants(): List<SemanticsNode> =
        listOf(this) + children.flatMap { it.descendants() }
}
