package com.a11yland.hissi.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.a11yland.hissi.R
import com.a11yland.hissi.core.NearbyStations

// Recent searches as tappable chips while the search field is focused and
// empty — the Android counterpart of RecentSearchChips: 44 dp tall like the
// nearby button, so the screen's targets are one size. The bulk delete is
// the "Letzte Suchen löschen" button ContentScreen pins above the search
// field.
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RecentsContent(
    search: SearchViewModel,
    nearby: NearbyListState,
    onOpenStation: (NearbyStations.Station) -> Unit,
    onPick: (String) -> Unit,
) {
    val recents by search.recents.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        NearbySection(search = search, nearby = nearby, onSelect = onOpenStation)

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
        }
    }
}
