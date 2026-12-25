package com.a11yland.hissi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.a11yland.hissi.R

// The search before a query is typed (FR17a): the recent searches and
// nothing else, collapsed by default — ContentScreen holds the state and
// collapses it again whenever the search opens or a search runs. The header
// is the toggle; the chips (44 dp tall, the Android counterpart of
// RecentSearchChips) and the bulk delete "Letzte Suchen löschen" belong to
// the section, so both are hidden while it is collapsed.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecentsContent(
    search: SearchViewModel,
    expanded: Boolean,
    onToggle: () -> Unit,
    onPick: (String) -> Unit,
) {
    val recents by search.recents.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // One element: a heading that is also the toggle, with its state
        // spoken ("Letzte Suchen, eingeklappt") and the action named.
        val state = stringResource(if (expanded) R.string.recents_expanded else R.string.recents_collapsed)
        val action = stringResource(if (expanded) R.string.recents_collapse else R.string.recents_expand)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                // 48 dp tall — the platform's touch target.
                .heightIn(min = 48.dp)
                .clickable(onClickLabel = action, role = Role.Button, onClick = onToggle)
                .semantics(mergeDescendants = true) {
                    heading()
                    stateDescription = state
                },
        ) {
            Text(
                stringResource(R.string.title_recents),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (expanded) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (!expanded) return@Column
        if (recents.isEmpty()) {
            NoticeCard(text = stringResource(R.string.no_recents_hint), icon = Icons.Filled.History)
        } else {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                for (term in recents) {
                    AssistChip(
                        onClick = { onPick(term) },
                        // At least 44 dp — WCAG 2.5.5 (AAA) target size, the
                        // nearby button's height; the default chip is 32 dp.
                        // A minimum, not a fixed height: at large font sizes
                        // the label grows past it instead of being clipped.
                        modifier = Modifier.heightIn(min = 44.dp),
                        label = { Text(term, style = MaterialTheme.typography.bodyLarge) },
                        trailingIcon = {
                            val removeLabel = stringResource(R.string.recent_remove, term)
                            // The tap target fills the chip height — a bare
                            // 16 dp icon is untappable.
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clickable(onClickLabel = removeLabel) {
                                        search.removeRecent(term)
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = removeLabel,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        },
                    )
                }
            }
            // 44 dp tall — WCAG 2.5.5 (AAA) target size; the default
            // outlined button is 40 dp.
            OutlinedButton(onClick = search::clearRecents, modifier = Modifier.heightIn(min = 44.dp)) {
                Icon(Icons.Filled.Delete, contentDescription = null)
                Text(stringResource(R.string.recents_clear), modifier = Modifier.padding(start = 8.dp))
            }
        }
    }
}
