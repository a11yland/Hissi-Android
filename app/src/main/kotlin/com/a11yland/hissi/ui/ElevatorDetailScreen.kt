package com.a11yland.hissi.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.content.res.Configuration
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.a11yland.hissi.HissiApplication
import com.a11yland.hissi.R
import com.a11yland.hissi.core.DisruptionHistory
import com.a11yland.hissi.core.ElevatorStatus
import com.a11yland.hissi.core.MonitoredElevator
import java.time.Instant

// Detail view of one elevator, the Android counterpart of the iOS
// ElevatorDetailView: status header, labeled fields, favorite toggle in the
// top bar, and — with coordinates — the map snippet (lite mode, tap hands the
// location to the user's maps app via a geo: intent). Landscape mirrors the
// iOS split: fields and map side by side.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElevatorDetailScreen(
    elevator: MonitoredElevator,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val hasCoordinates = elevator.latitude != null && elevator.longitude != null
    // Street View coverage at the station, reported by the snippet's probe.
    // False keeps the snippet at one invisible pixel — still composed and
    // laid out, which the panorama needs to initialize and answer the probe
    // (at zero size it never does) — so the layout never shows an empty
    // frame, like the iOS row that only appears once a Look Around scene
    // loaded.
    var streetViewCovered by remember { mutableStateOf(false) }
    val streetViewHeight by animateDpAsState(
        if (streetViewCovered) 160.dp else 1.dp,
        label = "streetViewReveal",
    )
    // Past disruptions (FR27), requested once when the screen opens for this
    // elevator and kept for the refresh interval (DisruptionHistoryStore). Null
    // while loading, offline or after a failed request: the section is then
    // left out, with no error and no spinner (iOS ElevatorDetailView).
    val container = (context.applicationContext as HissiApplication).container
    var historySpans by remember(elevator.id) { mutableStateOf<List<DisruptionHistory.Span>?>(null) }
    LaunchedEffect(elevator.id) {
        historySpans = container.disruptionHistory.spans(elevator.id)
    }
    // Derived: the rules read the current status, which a refresh may change
    // while the screen is open.
    val history = remember(historySpans, elevator.isWorking) {
        historySpans?.let { DisruptionHistory.evaluate(it, elevator.isWorking, Instant.now()) }
    }

    Scaffold(
        // A pane title makes TalkBack announce the switch to this screen —
        // it is a state-based overlay, not an activity or a nav destination
        // that would say so on its own.
        // One traversal group, so that the reading order below (READ_*) stays
        // within the screen and does not mix with the app's live region.
        modifier = Modifier.semantics {
            paneTitle = elevator.stationName
            isTraversalGroup = true
        },
        topBar = {
            CenterAlignedTopAppBar(
                // Empty on purpose: the station name is the headline below
                // the bar (DetailFields), where it can wrap at any font size
                // — a one-line bar title cut long names off.
                title = {},
                // TalkBack reads the iOS order — back, station (heading),
                // favorite star, then the status — although the headline
                // stands below the bar. For that the bar is no traversal
                // group of its own (Material makes it one), and neither is
                // the scrolling column (below): back, headline
                // and star are then sorted together, by READ_* below.
                modifier = Modifier.semantics { isTraversalGroup = false },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.semantics { traversalIndex = READ_BACK },
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                        )
                    }
                },
                actions = {
                    FavoriteStar(
                        isFavorite = isFavorite,
                        modifier = Modifier.semantics { traversalIndex = READ_STAR },
                        onToggle = onToggleFavorite,
                    )
                },
            )
        },
    ) { padding ->
        if (landscape && hasCoordinates) {
            Row(modifier = Modifier.padding(padding).fillMaxSize()) {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        // Before verticalScroll, which would set it to true.
                        .semantics { isTraversalGroup = false }
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    DetailFields(elevator)
                    history?.let { DisruptionHistorySection(it) }
                }
                // Where Street View has coverage the column splits in half,
                // like the iOS map column — the map keeps the context, the
                // street-level view shows what the elevator looks like.
                // Read as a whole after the fields beside it, not in between.
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .semantics {
                            isTraversalGroup = true
                            traversalIndex = READ_MAP_COLUMN
                        },
                ) {
                    MapSnippet(
                        latitude = elevator.latitude!!,
                        longitude = elevator.longitude!!,
                        stationName = elevator.stationName,
                        onOpen = { openInMaps(context, elevator) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                    StreetViewSnippet(
                        latitude = elevator.latitude!!,
                        longitude = elevator.longitude!!,
                        stationName = elevator.stationName,
                        onCoverage = { streetViewCovered = it },
                        modifier = if (streetViewCovered) {
                            Modifier.weight(1f).fillMaxWidth()
                        } else {
                            Modifier.height(1.dp)
                        },
                    )
                }
            }
        } else {
            Column(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    // Before verticalScroll, which would set it to true.
                    .semantics { isTraversalGroup = false }
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DetailFields(elevator)
                if (hasCoordinates) {
                    MapSnippet(
                        latitude = elevator.latitude!!,
                        longitude = elevator.longitude!!,
                        stationName = elevator.stationName,
                        onOpen = { openInMaps(context, elevator) },
                        // At least 160 dp, more when the capsules need it
                        // at large font sizes (MapSnippet stacks them).
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 160.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                    StreetViewSnippet(
                        latitude = elevator.latitude!!,
                        longitude = elevator.longitude!!,
                        stationName = elevator.stationName,
                        onCoverage = { streetViewCovered = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(streetViewHeight)
                            .clip(RoundedCornerShape(12.dp)),
                    )
                }
                history?.let { DisruptionHistorySection(it) }
            }
        }
    }
}

// TalkBack's reading order on this screen; everything else is 0 and follows
// from top to bottom.
private const val READ_BACK = -3f
private const val READ_STATION = -2f
private const val READ_STAR = -1f
private const val READ_MAP_COLUMN = 1f

@Composable
private fun DetailFields(elevator: MonitoredElevator) {
    val status = ElevatorStatus.from(elevator.isWorking)
    val color = statusColor(status)

    // The screen's heading, like the favorites headline below the app bar.
    // It carries its own semantics, so that touching the name speaks it;
    // the traversal index puts it before the favorite star, as on iOS.
    Text(
        elevator.stationName,
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.semantics {
            heading()
            traversalIndex = READ_STATION
        },
    )

    // Status and duration are one statement: the duration stands right
    // under the status, in the list row's words, and TalkBack hears one
    // sentence with the units written out ("Außer Betrieb seit 9 Stunden").
    val statusText = statusLabel(status)
    val since = elevator.shownStatusSince
    val spokenStatus = statusSentence(LocalContext.current, statusText, since)
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clearAndSetSemantics { contentDescription = spokenStatus },
    ) {
        Icon(status.icon.vector(), contentDescription = null, tint = statusSymbolColor(status))
        Column {
            Text(
                statusText,
                style = MaterialTheme.typography.titleMedium,
                color = color,
            )
            if (since != null) {
                Text(
                    sinceText(since),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (elevator.isDataStale) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Warning, contentDescription = null, tint = staleWarningColor())
            Text(
                stringResource(R.string.status_stale),
                style = MaterialTheme.typography.bodySmall,
                color = staleWarningColor(),
            )
        }
    }

    HorizontalDivider()

    if (elevator.elevatorDescription.isNotEmpty()) {
        LabeledField(stringResource(R.string.field_elevator), elevator.elevatorDescription)
    }
    LabeledField(
        stringResource(R.string.field_data_age),
        elevator.lastUpdated?.let { relativeTimeText(it) }
            ?: stringResource(R.string.value_unknown),
        // Spoken with the units written out ("vor 8 Stunden").
        spokenValue = elevator.lastUpdated?.let { relativeTimeText(it, spoken = true) },
    )
    elevator.stateExplanation?.takeIf { it.isNotEmpty() }?.let {
        LabeledField(stringResource(R.string.field_reason), it)
    }
    if (elevator.sourceName.isNotEmpty()) {
        LabeledField(stringResource(R.string.field_source), elevator.sourceName)
    }
    if (elevator.organizationName.isNotEmpty()) {
        LabeledField(stringResource(R.string.field_operator), elevator.organizationName)
    }
}

private fun openInMaps(context: Context, elevator: MonitoredElevator) {
    val uri = Uri.parse(
        "geo:${elevator.latitude},${elevator.longitude}" +
            "?q=${elevator.latitude},${elevator.longitude}" +
            "(${Uri.encode(elevator.stationName)})",
    )
    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
}

@Composable
private fun LabeledField(label: String, value: String, spokenValue: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (spokenValue == null) {
                    Modifier.semantics(mergeDescendants = true) {}
                } else {
                    Modifier.clearAndSetSemantics { contentDescription = "$label, $spokenValue" }
                },
            ),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(end = 16.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
            textAlign = TextAlign.End,
        )
    }
}
