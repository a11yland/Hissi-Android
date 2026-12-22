package com.a11yland.hissi.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.outlined.SyncProblem
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.a11yland.hissi.R
import com.a11yland.hissi.core.ElevatorStatus
import com.a11yland.hissi.core.MonitoredElevator

// One elevator: status shape + colour, station, description, status line,
// data age, stale warning — the Android counterpart of ElevatorRowView. The
// whole row is one TalkBack element (station spoken first).
@Composable
fun ElevatorRow(
    elevator: MonitoredElevator,
    modifier: Modifier = Modifier,
    // The last refresh could not reach this favorite (FR10): it keeps its
    // last status, and the row says so — the favorites list only.
    notUpdated: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    val status = ElevatorStatus.from(elevator.isWorking)
    val color = statusColor(status)
    val statusText = statusLabel(status)
    // How long the status has held; left out while the source doesn't say —
    // never a data age dressed up as a duration.
    val sinceText = elevator.shownStatusSince?.let { sinceText(it) }
    val context = LocalContext.current
    val staleText = if (elevator.isDataStale) stringResource(R.string.status_stale) else null
    val notUpdatedText = if (notUpdated) stringResource(R.string.status_not_updated) else null
    // One TalkBack element, spoken in the visual order: which elevator, then
    // its status — mirrors the iOS spokenRow and the widget. The name is what
    // tells the rows apart when swiping through the list. "Nicht
    // aktualisiert" right after the status it qualifies.
    val spokenRow = listOfNotNull(
        elevator.stationName,
        elevator.elevatorDescription.takeIf { it.isNotEmpty() },
        statusSentence(context, statusText, elevator.shownStatusSince),
        if (notUpdated) stringResource(R.string.status_not_updated_spoken) else null,
        staleText,
    ).joinToString(", ")

    Row(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Icon(
            imageVector = status.icon.vector(),
            contentDescription = null,
            tint = statusSymbolColor(status),
            modifier = Modifier.padding(top = 2.dp),
        )
        Column(
            modifier = Modifier
                .weight(1f)
                .clearAndSetSemantics { contentDescription = spokenRow },
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(elevator.stationName, style = MaterialTheme.typography.bodyLarge)
            if (elevator.elevatorDescription.isNotEmpty()) {
                Text(
                    elevator.elevatorDescription,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                statusText,
                style = MaterialTheme.typography.labelMedium,
                color = color,
            )
            // The metadata line: how long the status has held, and the
            // not-updated mark beside it — icon and word, in the secondary
            // text colour, never colour alone. Wraps at large font sizes.
            if (sinceText != null || notUpdatedText != null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (sinceText != null) {
                        Text(
                            sinceText,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.outline,
                        )
                    }
                    if (notUpdatedText != null) {
                        NotUpdatedMark(notUpdatedText)
                    }
                }
            }
            if (staleText != null) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(
                        Icons.Filled.Warning,
                        contentDescription = null,
                        tint = staleWarningColor(),
                        modifier = Modifier.padding(top = 1.dp),
                    )
                    Text(
                        staleText,
                        style = MaterialTheme.typography.labelSmall,
                        color = staleWarningColor(),
                    )
                }
            }
        }
        trailing?.invoke()
    }
}

// "Nicht aktualisiert" with its sync-problem symbol, the symbol sized to the
// text so it grows with the font.
@Composable
private fun NotUpdatedMark(text: String) {
    val style = MaterialTheme.typography.labelSmall
    val iconSize = with(LocalDensity.current) { (style.fontSize * 1.25f).toDp() }
    Row(
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Outlined.SyncProblem,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(iconSize),
        )
        Text(text, style = style, color = MaterialTheme.colorScheme.outline)
    }
}

// Per-elevator favorite toggle, mirroring the iOS star. The label sits on the
// icon, which the button merges: clearing the button's semantics instead
// would drop its click action and Button role with them.
@Composable
fun FavoriteStar(isFavorite: Boolean, modifier: Modifier = Modifier, onToggle: () -> Unit) {
    val label = stringResource(if (isFavorite) R.string.fav_remove else R.string.fav_add)
    IconButton(onClick = onToggle, modifier = modifier) {
        Icon(
            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Filled.StarBorder,
            contentDescription = label,
            // Lilac, never yellow — yellow means "unbekannt" in this palette.
            tint = if (isFavorite) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
