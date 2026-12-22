package com.a11yland.hissi

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher

// Matchers the Compose test API lacks, shared by the UI tests.
fun hasRole(role: Role): SemanticsMatcher = SemanticsMatcher.expectValue(SemanticsProperties.Role, role)

fun isHeading(): SemanticsMatcher = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

fun hasPaneTitle(title: String): SemanticsMatcher =
    SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, title)

fun hasCustomAction(label: String): SemanticsMatcher =
    SemanticsMatcher("has custom action \"$label\"") { node ->
        node.config.getOrElseNullable(SemanticsActions.CustomActions) { null }
            ?.any { it.label == label } == true
    }

fun hasOnClickLabel(label: String): SemanticsMatcher =
    SemanticsMatcher("has onClick label \"$label\"") { node ->
        node.config.getOrElseNullable(SemanticsActions.OnClick) { null }
            ?.label == label
    }
