package com.a11yland.hissi.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.a11yland.hissi.R
import com.a11yland.hissi.core.MonitoredElevator

// All elevators of one station, opened from "In der Nähe": grouped by network
// like in the search results, each with its status and favorite star. The
// Android counterpart of the iOS StationView.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StationScreen(
    search: SearchViewModel,
    monitor: MonitorViewModel,
    listState: LazyListState,
    onOpen: (MonitoredElevator) -> Unit,
    onBack: () -> Unit,
) {
    val open by search.station.collectAsState()
    val station = open ?: return
    val group = station.group
    val favorites by monitor.favorites.collectAsState()
    val favoriteIds = favorites.map { it.id }.toSet()

    LaunchedEffect(station.row.id) { search.refreshStation() }

    Scaffold(
        // Announces the switch to this screen, like the detail's pane title.
        modifier = Modifier.semantics { paneTitle = group.station.name },
        topBar = {
            CenterAlignedTopAppBar(
                // Empty on purpose: the name is the headline below the bar,
                // where it can wrap at any font size (as on the detail).
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(state = listState, modifier = Modifier.padding(padding).fillMaxSize()) {
            item(key = "station") {
                Text(
                    group.station.name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .semantics { heading() },
                )
            }
            // The rows are up but their statuses may be the snapshot's.
            if (station.isRefreshing) {
                item(key = "refreshing") { RefreshingNotice() }
            }
            for (section in group.sections) {
                if (group.sections.size > 1) {
                    item(key = "network-${section.id}") { NetworkSubheader(network = section.network) }
                }
                items(section.elevators, key = { "row-${it.id}" }) { elevator ->
                    ElevatorResultRow(
                        elevator = elevator,
                        isFavorite = elevator.id in favoriteIds,
                        onToggleFavorite = { monitor.toggleFavorite(elevator) },
                        onOpen = { onOpen(elevator) },
                    )
                }
            }
        }
    }
}
