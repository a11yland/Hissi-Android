package com.a11yland.hissi.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOff
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Tram
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.a11yland.hissi.R
import com.a11yland.hissi.core.ElevatorStatus
import com.a11yland.hissi.core.NearbyStations
import java.util.Locale
import kotlinx.coroutines.withTimeoutOrNull

// "In der Nähe" block on the recents screen, mirroring the iOS
// NearbyStationsSection: a priming button until the user opts in, then the
// stations within walking distance (on-device sort over the catalog
// snapshot) as tappable rows that open the station. One-shot fix, used
// in memory only — never stored; the permission prompt fires only from the
// button tap. The header names the radius so an empty list reads as
// "nothing within reach" rather than as a failure.
//
// Statuses land in two phases, like the search: the snapshot renders
// instantly and may be stale or status-less (first launch previews from the
// seed), then one targeted request over exactly the shown stations' elevators
// re-states the rows. A failed refresh keeps what is on screen — nearby is a
// suggestion, not a core flow.
@Composable
internal fun NearbySection(
    search: SearchViewModel,
    nearby: NearbyListState,
    onSelect: (NearbyStations.Station) -> Unit,
) {
    val context = LocalContext.current
    // Strings read outside composition (announcements) come from
    // LocalResources, which follows a configuration change.
    val resources = LocalResources.current
    var isRefreshingStatus by remember { mutableStateOf(false) }
    // What the locating says without moving focus: "Standort wird ermittelt
    // …", then the result. Spoken through a polite live region (see below) —
    // the tapped button is gone by then, so nothing else would tell TalkBack
    // users that the rows arrived. Set once per step: the status refresh
    // ending is not re-announced, the rows say their status when focused.
    var announcement by remember { mutableStateOf("") }
    // "1 km", formatted like the row distances.
    val radiusLabel = remember { distanceLabel(NearbyStations.WALKING_RADIUS_METERS) }

    // Fine and coarse together: Android 12+ ignores a fine-only request
    // outright (no dialog, instant denial). An "approximate" choice grants
    // coarse only — plenty for a nearest-station sort.
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) { grants ->
        nearby.state = if (grants.values.any { it }) NearbyState.Locating else NearbyState.Denied
    }

    // The button's job, also run for the favorites screen's entry: locate if
    // allowed, else ask — the prompt only ever fires from a tap.
    val requestLocation = {
        if (hasLocationPermission(context)) {
            nearby.state = NearbyState.Locating
        } else {
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                ),
            )
        }
    }

    // "Stationen in der Nähe anzeigen" tapped on the favorites screen: the
    // search field is focused (which composes this section) and the request
    // flag is up — start right away instead of showing the button again.
    val nearbyRequested by search.nearbyRequested.collectAsState()
    LaunchedEffect(nearbyRequested) {
        if (!nearbyRequested) return@LaunchedEffect
        search.consumeNearbyRequest()
        if (nearby.state == NearbyState.Idle || nearby.state == NearbyState.Denied) requestLocation()
    }

    // Permission already granted in an earlier session: no button ceremony,
    // locate straight away. On resume, so a grant made over in the system
    // settings takes effect on return, not on the next visit.
    LifecycleResumeEffect(Unit) {
        if (nearby.state != NearbyState.Locating && nearby.state != NearbyState.Located &&
            hasLocationPermission(context)
        ) {
            nearby.state = NearbyState.Locating
        }
        onPauseOrDispose { }
    }

    LaunchedEffect(nearby.state) {
        when (nearby.state) {
            NearbyState.Locating -> {
                nearby.hasLoaded = false
                announcement = resources.getString(R.string.nearby_locating)
                val fix = withTimeoutOrNull(15_000) { currentLocation(context) }
                nearby.state = if (fix == null) {
                    // Fall back to the button rather than an error screen —
                    // nearby is a suggestion, not a core flow.
                    NearbyState.Idle
                } else {
                    nearby.stations = search.nearbyStations(fix.first, fix.second)
                    nearby.hasLoaded = true
                    // Phase 2 starts right away for any rows, so it rides
                    // along in the same sentence.
                    announcement = if (nearby.stations.isEmpty()) {
                        resources.getString(R.string.nearby_none_found)
                    } else {
                        resources.getQuantityString(
                            R.plurals.nearby_found, nearby.stations.size, nearby.stations.size,
                        ) + ", " + resources.getString(R.string.updating_status)
                    }
                    NearbyState.Located
                }
            }
            // Phase 2, fresh: setting Located above restarts this effect, so
            // the rows are already on screen while the request is out. A
            // failed request leaves them unknown (NearbyStations.afterRefresh).
            NearbyState.Located -> {
                // Back from a station with the rows still current: no request.
                if (nearby.stations.isEmpty() || search.nearbyIsCurrent) return@LaunchedEffect
                isRefreshingStatus = true
                try {
                    runCatching { search.restatedNearby(nearby.stations) }
                        .getOrNull()?.let { nearby.stations = it }
                } finally {
                    isRefreshingStatus = false
                }
            }
            else -> {}
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The block's title and radius as one heading, "In der Nähe, bis
            // 1 km zu Fuß" — heading navigation lands here like on the
            // screen headline.
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics(mergeDescendants = true) { heading() },
            ) {
                Text(
                    stringResource(R.string.nearby_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.nearby_radius, radiusLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // The shown statuses are the snapshot's and the refresh is still
            // out — without this a stale row would look final.
            if (isRefreshingStatus) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.semantics(mergeDescendants = true) {},
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    Text(
                        stringResource(R.string.updating_status),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            // Always composed, so TalkBack reads every change of its text —
            // the same pattern as the favorites' move announcement.
            Box(
                modifier = Modifier
                    .size(1.dp)
                    .semantics {
                        liveRegion = LiveRegionMode.Polite
                        contentDescription = announcement
                    },
            )
        }

        when (nearby.state) {
            // 44 dp like the pinned nearby button — the two read as one entry.
            NearbyState.Idle -> OutlinedButton(onClick = requestLocation, modifier = Modifier.heightIn(min = 44.dp)) {
                Icon(Icons.Filled.LocationOn, contentDescription = null)
                Text(
                    stringResource(R.string.nearby_show),
                    modifier = Modifier.padding(start = 8.dp),
                )
            }

            NearbyState.Locating -> Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics(mergeDescendants = true) {},
            ) {
                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                Text(
                    stringResource(R.string.nearby_locating),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            NearbyState.Denied -> Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    stringResource(R.string.nearby_denied),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                // A text button: Button role and a 48 dp target.
                TextButton(
                    onClick = {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ),
                        )
                    },
                ) {
                    Text(
                        stringResource(R.string.nearby_open_settings),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }

            NearbyState.Located -> Column {
                if (nearby.hasLoaded && nearby.stations.isEmpty()) {
                    NoticeCard(
                        text = stringResource(R.string.nearby_none_found),
                        icon = Icons.Filled.LocationOff,
                    )
                }
                nearby.stations.forEachIndexed { index, station ->
                    NearbyStationRow(station, onSelect = { onSelect(station) })
                    if (index < nearby.stations.lastIndex) HorizontalDivider()
                }
            }
        }
    }
}

// One suggestion: station, its lifts' verdict, distance. Sorted by distance
// only — the status is what the row says, never where it sits, so a landing
// refresh can't reshuffle the list under the user's finger.
@Composable
private fun NearbyStationRow(station: NearbyStations.Station, onSelect: () -> Unit) {
    val color = statusColor(station.status)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .padding(vertical = 10.dp)
            .semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.Tram,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(2.dp),
            modifier = Modifier.weight(1f),
        ) {
            Text(
                station.name,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 2,
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Shape carries the status, colour only reinforces it.
                Icon(
                    station.status.icon.vector(),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    stationStatusText(station),
                    style = MaterialTheme.typography.bodySmall,
                    color = color,
                    maxLines = 2,
                )
            }
        }
        Text(
            distanceLabel(station.distanceMeters),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

// What the row says next to the symbol — Station.statusLabel from :core,
// rebuilt over string resources so it follows the app language (the :core
// label is the German test vocabulary). A station is not an elevator: the
// ratio is the useful part ("1 von 3" leaves an alternative, "1 von 1" does
// not), so the counts appear as soon as there is more than one lift. Never
// claims an all-clear while something is unknown.
@Composable
private fun stationStatusText(station: NearbyStations.Station): String = when {
    station.total <= 1 -> statusLabel(station.status)
    station.brokenCount > 0 ->
        stringResource(R.string.nearby_broken_ratio, station.brokenCount, station.total)
    station.unknownCount == station.total -> statusLabel(ElevatorStatus.Unknown)
    station.unknownCount > 0 ->
        stringResource(R.string.nearby_unknown_ratio, station.unknownCount, station.total)
    else -> stringResource(R.string.all_working)
}

internal enum class NearbyState { Idle, Locating, Denied, Located }

// The block's located rows. Held by the screen (ContentScreen), not the
// block: the block leaves the composition while a station is open, and the way
// back has to find the same rows instead of locating again.
@Stable
internal class NearbyListState {
    var state by mutableStateOf(NearbyState.Idle)
    var stations by mutableStateOf<List<NearbyStations.Station>>(emptyList())

    // Phase 1 has landed for the current fix — before that an empty list is
    // "not loaded yet", not "nothing within reach".
    var hasLoaded by mutableStateOf(false)

    // The search was left: the next visit locates anew, as positions age.
    fun reset() {
        state = NearbyState.Idle
        stations = emptyList()
        hasLoaded = false
    }
}

// "350 m" / "1,2 km" / "1 km", locale-formatted; whole kilometres drop the
// decimal so the radius reads as "1 km", not "1,0 km".
private fun distanceLabel(meters: Double): String =
    when {
        meters < 1000 -> "${meters.toInt()} m"
        meters % 1000 == 0.0 -> "${(meters / 1000).toInt()} km"
        else -> String.format(Locale.getDefault(), "%.1f km", meters / 1000)
    }
