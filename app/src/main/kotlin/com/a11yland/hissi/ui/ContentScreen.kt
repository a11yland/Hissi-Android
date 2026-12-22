package com.a11yland.hissi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.viewmodel.compose.viewModel
import android.view.accessibility.AccessibilityManager
import com.a11yland.hissi.R
import com.a11yland.hissi.alerts.alertBody
import com.a11yland.hissi.alerts.alertTitle
import com.a11yland.hissi.core.FavoritesOrder
import com.a11yland.hissi.core.MonitoredElevator
import com.a11yland.hissi.core.RefreshFailureNotice
import com.a11yland.hissi.core.RefreshInterval
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight

// The single screen, mirroring the iOS ContentView: a persistent bottom
// search field, above which the area shows the favorites by default, the
// recent searches while the field is focused and empty, or the grouped
// search results while a query is present.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentScreen(
    isDark: Boolean,
    onToggleAppearance: () -> Unit,
    // Incremented by the activity for every launch intent that asks for the
    // nearby block (the nearby launcher shortcut); 0 means none.
    nearbyRequests: Int = 0,
    monitor: MonitorViewModel = viewModel(factory = MonitorViewModel.Factory),
    search: SearchViewModel = viewModel(factory = SearchViewModel.Factory),
) {
    // Saveable: the mode derives from the query, so losing it on rotation
    // would dump the user out of their search results and back to favorites.
    var query by rememberSaveable { mutableStateOf("") }
    val searchInteraction = remember { MutableInteractionSource() }
    val searchFocus = remember { FocusRequester() }
    // The favorites screen's way to the nearby suggestions, like the iOS
    // showNearby(): present the search (focus = recents mode, which holds the
    // nearby section) and have the section locate without a second tap.
    val showNearby: () -> Unit = {
        search.requestNearby()
        searchFocus.requestFocus()
    }
    LaunchedEffect(nearbyRequests) {
        if (nearbyRequests > 0) showNearby()
    }
    val searchFocused by searchInteraction.collectIsFocusedAsState()
    // Leaving the search: drop the focus and the keyboard, which takes the
    // screen back to the favorites (the mode derives from focus and query).
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val leaveSearch: () -> Unit = {
        query = ""
        focusManager.clearFocus()
        keyboard?.hide()
    }
    BackHandler(enabled = searchFocused || query.isNotEmpty()) { leaveSearch() }
    val favorites by monitor.favorites.collectAsState()
    val isRefreshing by monitor.isLoading.collectAsState()
    val pendingOnboarding by monitor.pendingOnboarding.collectAsState()
    val scope = rememberCoroutineScope()

    // The pushed detail view (state-based — one screen plus an overlay
    // mirrors the iOS single-stack push closely enough without a nav graph).
    // Saveable so the pushed screen survives rotation and process death; the
    // snapshot rides along as JSON (it may be a search result, not a
    // favorite, so an id alone could not restore it).
    var selected by rememberSaveable(stateSaver = monitoredElevatorSaver) {
        mutableStateOf<MonitoredElevator?>(null)
    }
    // The favorites list leaves the composition while the detail is up, so
    // its scroll state lives here — back from the detail the list is where it
    // was, not at the top. The favorite that was opened gets the focus back
    // (FavoritesContent), like the iOS stack pop puts VoiceOver back on the
    // row.
    val favoritesListState = rememberLazyListState()
    var openedFavoriteId by rememberSaveable { mutableStateOf<String?>(null) }
    var focusReturnPending by rememberSaveable { mutableStateOf(false) }
    val closeDetail = {
        selected = null
        focusReturnPending = openedFavoriteId != null
    }

    val mode = when {
        query.isNotBlank() -> Mode.Results
        searchFocused -> Mode.Recents
        else -> Mode.Favorites
    }

    // Refresh on (re)entering the foreground, then every 30 minutes while it
    // stays there — the Android counterpart of the iOS on-appear +
    // scenePhase-active + Task.sleep loop.
    LifecycleResumeEffect(Unit) {
        val job = scope.launch {
            monitor.refresh()
            while (true) {
                delay(RefreshInterval.interval)
                monitor.refresh()
            }
        }
        onPauseOrDispose { job.cancel() }
    }

    // Debounced two-phase search; a keystroke cancels the previous search
    // (and with it any state writes it still had pending).
    LaunchedEffect(query) {
        delay(250)
        search.search(query)
    }

    // Selection feedback on favorite add/remove (the count only changes
    // then), error feedback when a refresh announces its failure — a routine
    // poll that fails again stays silent (RefreshFailureNotice.shouldAnnounce).
    // Mirrors the iOS sensoryFeedback wiring.
    val haptics = LocalHapticFeedback.current
    val monitorAnnouncement by monitor.refreshAnnouncement.collectAsState()
    val failureNotice by monitor.failureNotice.collectAsState()
    LaunchedEffect(Unit) {
        snapshotFlow { favorites.size }
            .drop(1)
            .collect { haptics.performHapticFeedback(HapticFeedbackType.Confirm) }
    }
    LaunchedEffect(monitorAnnouncement) {
        if (monitorAnnouncement?.failure != null) haptics.performHapticFeedback(HapticFeedbackType.Reject)
    }

    selected?.let { pushed ->
        // A search result's own refresh: the pushed snapshot is only as fresh
        // as the catalog it came from, and that may be the seed with no
        // status at all. Favorites don't need it — the monitor refreshes them.
        var refreshed by remember(pushed.id) { mutableStateOf<MonitoredElevator?>(null) }
        LaunchedEffect(pushed.id) {
            if (favorites.none { it.id == pushed.id }) {
                refreshed = search.refreshed(pushed)
            }
        }
        // Favorites refresh while the view is open (e.g. right after
        // favoriting a status-less search result) — prefer the live copy
        // over the pushed snapshot, then the view's own refresh. A refreshed
        // seed record may carry the live id, so the favorite is looked up
        // under both.
        val live = favorites.firstOrNull { it.id == pushed.id || it.id == refreshed?.id }
            ?: refreshed
            ?: pushed
        BackHandler(onBack = closeDetail)
        ElevatorDetailScreen(
            elevator = live,
            isFavorite = favorites.any { it.id == live.id },
            onToggleFavorite = { monitor.toggleFavorite(live) },
            onBack = closeDetail,
        )
        return
    }

    pendingOnboarding?.let { sheet ->
        OnboardingSheet(sheet = sheet, onDismiss = { monitor.dismissOnboarding() })
    }

    // "Über Hissi" behind the app bar logo, like the iOS toolbar logo.
    var showsAbout by rememberSaveable { mutableStateOf(false) }
    if (showsAbout) {
        AboutSheet(onDismiss = { showsAbout = false })
    }
    // The disruption alerts behind the bell, like the iOS live status.
    val alertsEnabled by monitor.alertsEnabled.collectAsState()
    var showsAlerts by rememberSaveable { mutableStateOf(false) }
    if (showsAlerts) {
        AlertsSheet(
            enabled = alertsEnabled,
            onSetEnabled = monitor::setAlertsEnabled,
            onDismiss = { showsAlerts = false },
        )
    }
    val recents by search.recents.collectAsState()

    Scaffold(
        // Keeps the bottom search field above the keyboard instead of the
        // system panning the whole window (which would push the app bar off).
        modifier = Modifier.imePadding(),
        topBar = {
            CenterAlignedTopAppBar(
                navigationIcon = {
                    // The logo is decorative (AppIcon), so the button carries
                    // the name — "Über Hissi", for TalkBack and Voice Access.
                    val aboutLabel = stringResource(R.string.about_open)
                    IconButton(
                        onClick = { showsAbout = true },
                        modifier = Modifier.semantics { contentDescription = aboutLabel },
                    ) {
                        AppIcon(size = 28.dp, cornerRadius = 6.dp)
                    }
                },
                // Empty on purpose: the mode's headline sits below the bar,
                // large and left-aligned, like the iOS screen.
                title = {},
                actions = {
                    if (mode == Mode.Favorites && favorites.size > 1) {
                        SortMenu(monitor)
                    }
                    if (mode == Mode.Favorites && favorites.isNotEmpty()) {
                        // The button stays while the refresh runs — disabled,
                        // the spinner inside, "wird aktualisiert" as its
                        // state — so TalkBack focus on it isn't lost to a
                        // node that replaced it.
                        val refreshLabel = stringResource(R.string.action_refresh)
                        val refreshingState = stringResource(R.string.refreshing_state)
                        IconButton(
                            onClick = { scope.launch { monitor.refresh(manual = true) } },
                            enabled = !isRefreshing,
                            modifier = Modifier.semantics {
                                contentDescription = refreshLabel
                                if (isRefreshing) stateDescription = refreshingState
                            },
                        ) {
                            if (isRefreshing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(24.dp),
                                    strokeWidth = 2.dp,
                                )
                            } else {
                                Icon(Icons.Filled.Refresh, contentDescription = null)
                            }
                        }
                    }
                    IconButton(onClick = onToggleAppearance) {
                        Icon(
                            if (isDark) Icons.Filled.LightMode else Icons.Filled.DarkMode,
                            contentDescription = stringResource(
                                if (isDark) R.string.appearance_light else R.string.appearance_dark,
                            ),
                        )
                    }
                    // The alerts cover the whole favorites set, so they are an
                    // action of this screen — the bell, filled while they are
                    // on. Only with favorites: nothing to report on otherwise.
                    if (mode == Mode.Favorites && favorites.isNotEmpty()) {
                        IconButton(onClick = { showsAlerts = true }) {
                            Icon(
                                if (alertsEnabled) Icons.Filled.NotificationsActive
                                else Icons.Outlined.Notifications,
                                contentDescription = stringResource(R.string.alerts_title),
                            )
                        }
                    }
                },
            )
        },
        bottomBar = {
            Surface(tonalElevation = 3.dp) {
                Column {
                    // One action per mode, pinned right above the search
                    // field so a long list never hides it: the nearby entry
                    // on the favorites (while the search is up, nearby is
                    // already in view), the bulk delete on the recents.
                    when (mode) {
                        Mode.Favorites -> PinnedAction(
                            text = stringResource(R.string.nearby_show),
                            icon = Icons.Filled.LocationOn,
                            onClick = showNearby,
                        )
                        Mode.Recents -> if (recents.isNotEmpty()) {
                            PinnedAction(
                                text = stringResource(R.string.recents_clear),
                                icon = Icons.Filled.Delete,
                                onClick = search::clearRecents,
                            )
                        }
                        Mode.Results -> Unit
                    }
                    OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    // Scaffold's bottomBar slot applies no insets of its own —
                    // with 3-button navigation the bar would cover the field.
                    // The ime padding on the Scaffold consumes what it applied,
                    // so this adds nothing extra while the keyboard is up.
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .focusRequester(searchFocus),
                    interactionSource = searchInteraction,
                    singleLine = true,
                    // A label, not a placeholder: it stays visible (floating
                    // into the border) once text is entered, and it is the
                    // field's accessible name.
                    label = { Text(stringResource(R.string.search_prompt)) },
                    leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                    trailingIcon = {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = { query = "" }) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.clear_search),
                                )
                            }
                        } else if (searchFocused) {
                            // Empty but focused (recents mode): the way back
                            // to the favorites.
                            IconButton(onClick = leaveSearch) {
                                Icon(
                                    Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.close_search),
                                )
                            }
                        }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { search.addRecent(query) }),
                )
                }
            }
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding)) {
            Headline(
                mode = mode,
                lastChecked = favorites.mapNotNull { it.lastChecked }.maxOrNull(),
            )
            if (mode == Mode.Favorites) {
                failureNotice?.let { RefreshFailureCard(it) }
            }
            when (mode) {
                Mode.Favorites -> FavoritesContent(
                    monitor = monitor,
                    listState = favoritesListState,
                    focusReturnId = openedFavoriteId.takeIf { focusReturnPending },
                    onFocusReturned = { focusReturnPending = false },
                    onOpen = {
                        openedFavoriteId = it.id
                        selected = it
                    },
                )
                Mode.Recents -> RecentsContent(
                    search = search,
                    onPick = { term ->
                        query = term
                        search.addRecent(term)
                    },
                )
                Mode.Results -> SearchResultsContent(
                    search = search,
                    monitor = monitor,
                    query = query,
                    onOpen = {
                        openedFavoriteId = null
                        selected = it
                    },
                )
            }
        }
    }
}

// The mode's headline below the app bar, not in it: large and left-aligned,
// outside the scrolling content so it stays while the list moves. The
// favorites carry the poll time at its right — one shared poll covers all of
// them, so "checked" is global (the rows show the source's data age).
@Composable
private fun Headline(mode: Mode, lastChecked: java.time.Instant?) {
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 8.dp),
    ) {
        Text(
            stringResource(
                when (mode) {
                    Mode.Favorites -> R.string.title_favorites
                    Mode.Recents -> R.string.title_recents
                    Mode.Results -> R.string.title_search
                },
            ),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f).semantics { heading() },
        )
        if (mode == Mode.Favorites && lastChecked != null) {
            Text(
                stringResource(R.string.checked_at, relativeTimeText(lastChecked)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 12.dp, bottom = 6.dp),
            )
        }
    }
}

// The action pinned above the search field: centered, 44 dp tall — WCAG
// 2.5.5 (AAA) target size; the default outlined button is 40 dp.
@Composable
private fun PinnedAction(text: String, icon: ImageVector, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        OutlinedButton(onClick = onClick, modifier = Modifier.heightIn(min = 44.dp)) {
            Icon(icon, contentDescription = null)
            Text(text, modifier = Modifier.padding(start = 8.dp))
        }
    }
}

private enum class Mode { Favorites, Recents, Results }

private val monitoredElevatorSaver = Saver<MonitoredElevator?, String>(
    save = { value -> value?.let { Json.encodeToString(it) } ?: "" },
    restore = { saved ->
        saved.takeIf { it.isNotEmpty() }?.let {
            runCatching { Json.decodeFromString<MonitoredElevator>(it) }.getOrNull()
        }
    },
)

// MARK: Favorites

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavoritesContent(
    monitor: MonitorViewModel,
    listState: LazyListState,
    // The favorite to put the focus back on, set once on the way back from
    // its detail screen.
    focusReturnId: String?,
    onFocusReturned: () -> Unit,
    onOpen: (MonitoredElevator) -> Unit,
) {
    val favorites by monitor.favorites.collectAsState()
    val isRefreshing by monitor.isLoading.collectAsState()
    val scope = rememberCoroutineScope()

    if (favorites.isEmpty()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Filled.StarBorder,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.no_favorites_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Text(
                stringResource(R.string.no_favorites_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        return
    }

    // Long-press and drag reorders right here — no edit mode, no setting to
    // pick first. The drag itself is what moves the list into "Eigene
    // Reihenfolge" (committed on drop, MonitorViewModel).
    val reorderableState = rememberReorderableLazyListState(listState) { from, to ->
        monitor.move(from.index, to.index)
    }

    // A drag tells you where the row landed by looking at it; the move
    // actions below don't, so say it. 1-based, like the iOS announcement.
    // Spoken through a polite live region (announceForAccessibility is
    // deprecated since API 36): the node below sits outside the LazyColumn so
    // it is always composed, and TalkBack reads every change of its text.
    val context = LocalContext.current
    // Read when the announcement is made, not in composition: LocalResources
    // follows a configuration change (lint LocalContextGetResourceValueCall).
    val resources = LocalResources.current
    var announcement by remember { mutableStateOf("") }
    // Cleared for a frame first: a live region only speaks when its text
    // changes, and "Aktualisiert, keine Änderung" twice in a row is two
    // answers.
    val announce = { text: String ->
        scope.launch {
            announcement = ""
            withFrameNanos { }
            announcement = text
        }
    }
    val announceMove = { elevator: MonitoredElevator, position: Int, count: Int ->
        announce(resources.getString(R.string.moved_announcement, elevator.stationName, position, count))
    }

    // A refresh's outcome (MonitorViewModel.refreshAnnouncement): the change
    // in the notification's words, "no change" after a manual refresh, and
    // the failure notice when it appears or the user asked.
    val refreshAnnouncement by monitor.refreshAnnouncement.collectAsState()
    LaunchedEffect(refreshAnnouncement) {
        val outcome = refreshAnnouncement ?: return@LaunchedEffect
        monitor.consumeRefreshAnnouncement()
        val messages = listOfNotNull(
            outcome.alert?.let { "${alertTitle(resources, it)}: ${alertBody(resources, it)}" },
            if (outcome.noChange) resources.getString(R.string.refresh_no_change) else null,
            outcome.failure?.let { failureNoticeSpoken(resources, it) },
        )
        if (messages.isNotEmpty()) announce(messages.joinToString(" "))
    }

    // Back from a favorite's detail: scroll it into view if needed and hand
    // it the focus. Only for TalkBack and keyboard users — a touch user would
    // just see a focus highlight on the row. Keyed on Unit: the list enters
    // the composition anew on the way back, and consuming the request must
    // not cancel this effect.
    // Held for as long as the list is composed: the request is consumed
    // right away, but the row has to stay the focus target until it has the
    // focus.
    val returnId = remember { focusReturnId }
    val returnFocus = remember { FocusRequester() }
    val screenReaderOn = remember(context) {
        context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
    }
    val inputModeManager = LocalInputModeManager.current
    LaunchedEffect(Unit) {
        val id = returnId ?: return@LaunchedEffect
        onFocusReturned()
        val index = favorites.indexOfFirst { it.id == id }
        if (index < 0) return@LaunchedEffect
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            listState.scrollToItem(index)
        }
        if (!screenReaderOn && inputModeManager.inputMode != InputMode.Keyboard) return@LaunchedEffect
        withFrameNanos { }
        runCatching { returnFocus.requestFocus() }
    }
    val moveUpLabel = stringResource(R.string.move_up)
    val moveDownLabel = stringResource(R.string.move_down)

    PullToRefreshBox(
        isRefreshing = isRefreshing,
        onRefresh = { scope.launch { monitor.refresh(manual = true) } },
        modifier = Modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .size(1.dp)
                .semantics {
                    liveRegion = LiveRegionMode.Polite
                    contentDescription = announcement
                },
        )
        LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
            itemsIndexed(favorites, key = { _, elevator -> elevator.id }) { index, elevator ->
                ReorderableItem(reorderableState, key = elevator.id) { isDragging ->
                    Surface(shadowElevation = if (isDragging) 4.dp else 0.dp) {
                        ElevatorRow(
                            elevator = elevator,
                            modifier = Modifier
                                .longPressDraggableHandle(
                                    enabled = favorites.size > 1,
                                    onDragStopped = { monitor.commitManualOrder() },
                                )
                                // The focus target for the way back from the
                                // detail. A clickable is not focusable in
                                // touch mode, which TalkBack runs in — so
                                // that one row may be, while a screen reader
                                // is on.
                                .then(
                                    if (elevator.id == returnId) {
                                        Modifier
                                            .focusRequester(returnFocus)
                                            .focusProperties { if (screenReaderOn) canFocus = true }
                                    } else {
                                        Modifier
                                    },
                                )
                                .clickable { onOpen(elevator) }
                                // Move-by-one, offered to assistive
                                // technologies in place of the drag. Lands in
                                // the manual order the same way.
                                .semantics {
                                    customActions = buildList {
                                        if (index > 0) {
                                            add(
                                                CustomAccessibilityAction(moveUpLabel) {
                                                    monitor.move(index, index - 1)
                                                    monitor.commitManualOrder()
                                                    announceMove(elevator, index, favorites.size)
                                                    true
                                                },
                                            )
                                        }
                                        if (index < favorites.size - 1) {
                                            add(
                                                CustomAccessibilityAction(moveDownLabel) {
                                                    monitor.move(index, index + 1)
                                                    monitor.commitManualOrder()
                                                    announceMove(elevator, index + 2, favorites.size)
                                                    true
                                                },
                                            )
                                        }
                                    }
                                },
                        ) {
                            // The grip says the rows can be dragged — the
                            // gesture alone is invisible. Decorative: the
                            // drag starts anywhere on the row, and assistive
                            // technologies get the move actions.
                            if (favorites.size > 1) {
                                Icon(
                                    Icons.Filled.DragIndicator,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            FavoriteStar(isFavorite = true) { monitor.toggleFavorite(elevator) }
                        }
                    }
                }
            }
        }
    }
}

// Sorting sits on the top level, not behind an overflow menu: it belongs to
// the list below it. The menu is a state display — which order the list is
// in, and the way back to the default. Nothing in here has to be set before
// dragging a row.
@Composable
private fun SortMenu(monitor: MonitorViewModel) {
    val order by monitor.order.collectAsState()
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(Icons.Filled.SwapVert, contentDescription = stringResource(R.string.sort))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            FavoritesOrder.entries.forEach { candidate ->
                // The check is decorative; "selected" says which order is
                // active to TalkBack.
                DropdownMenuItem(
                    modifier = Modifier.semantics { selected = candidate == order },
                    text = { Text(stringResource(candidate.labelRes)) },
                    leadingIcon = {
                        if (candidate == order) {
                            Icon(Icons.Filled.Check, contentDescription = null)
                        }
                    },
                    onClick = {
                        expanded = false
                        monitor.setOrder(candidate)
                    },
                )
            }
        }
    }
}

private val FavoritesOrder.labelRes: Int
    get() = when (this) {
        FavoritesOrder.BROKEN_FIRST -> R.string.order_broken_first
        FavoritesOrder.RECENTLY_ADDED -> R.string.order_recently_added
        FavoritesOrder.MANUAL -> R.string.order_manual
    }

// A refresh couldn't reach some favorites: a fixed card above the list —
// outside it, so it never covers a row and stays put while the list scrolls —
// saying how many and how old their status is. One TalkBack element, and no
// live region: its appearance is announced once by the refresh outcome
// (MonitorViewModel.refreshAnnouncement), not by every failing poll. The
// counterpart of the iOS failureNoticeView.
@Composable
private fun RefreshFailureCard(notice: RefreshFailureNotice) {
    val resources = LocalResources.current
    // The age moves on while the card stands.
    val minute by produceState(0) {
        while (true) {
            delay(60_000)
            value++
        }
    }
    val (detail, spoken) = remember(notice, minute, resources) {
        failureNoticeDetail(resources, notice, spoken = false) to failureNoticeSpoken(resources, notice)
    }
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 8.dp)
            .clearAndSetSemantics { contentDescription = spoken },
    ) {
        Row(modifier = Modifier.padding(12.dp)) {
            Icon(
                Icons.Filled.Warning,
                contentDescription = null,
                tint = staleWarningColor(),
                modifier = Modifier.size(20.dp),
            )
            Column(modifier = Modifier.padding(start = 10.dp)) {
                Text(
                    failureNoticeTitle(resources, notice),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// The alerts opt-in as a sheet behind the bell — the counterpart of the iOS
// LiveStatusSheet: one card, sized to its content. Scrollable for the heights
// a hint with its buttons does not fit (landscape, large font).
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlertsSheet(enabled: Boolean, onSetEnabled: (Boolean) -> Unit, onDismiss: () -> Unit) {
    // On the screen ground, so the card reads as a card — like the iOS sheet.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = { SheetDragHandle() },
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            AlertsSection(enabled = enabled, onSetEnabled = onSetEnabled)
        }
    }
}
