package com.a11yland.hissi.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material.icons.filled.LightMode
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
import androidx.compose.runtime.rememberUpdatedState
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
import com.a11yland.hissi.core.NearbyStations
import com.a11yland.hissi.alerts.alertBody
import com.a11yland.hissi.alerts.alertTitle
import com.a11yland.hissi.core.FavoriteFeedback
import com.a11yland.hissi.core.FavoritesOrder
import com.a11yland.hissi.core.LiveStatusMode
import com.a11yland.hissi.core.LiveStatusRules
import com.a11yland.hissi.core.LiveStatusSession
import com.a11yland.hissi.core.MonitoredElevator
import com.a11yland.hissi.core.RefreshFailureNotice
import com.a11yland.hissi.core.RefreshInterval
import com.a11yland.hissi.core.ReviewGate
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.focusable
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Stable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.CoroutineScope

// The single screen, mirroring the iOS ContentView: a persistent bottom
// search field, above which the area shows the favorites by default, the
// nearby stations after the nearby button (a screen of its own, FR19a), the
// recent searches while the field is focused and empty, or the grouped
// search results while a query is present.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContentScreen(
    isDark: Boolean,
    onToggleAppearance: () -> Unit,
    // Incremented by the activity for every launch intent that asks for the
    // nearby screen (the nearby launcher shortcut); 0 means none.
    nearbyRequests: Int = 0,
    // The same for the station search (the printed QR code, AppLink).
    searchRequests: Int = 0,
    monitor: MonitorViewModel = viewModel(factory = MonitorViewModel.Factory),
    search: SearchViewModel = viewModel(factory = SearchViewModel.Factory),
) {
    // Saveable: the mode derives from the query, so losing it on rotation
    // would dump the user out of their search results and back to favorites.
    var query by rememberSaveable { mutableStateOf("") }
    val searchInteraction = remember { MutableInteractionSource() }
    val searchFocus = remember { FocusRequester() }
    val searchFocused by searchInteraction.collectIsFocusedAsState()
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    // The nearby screen (FR19a): a mode of its own, not a part of the search.
    // Saveable, and independent of the field's focus: a station opened from
    // it takes the screen's place, and back finds the nearby list again —
    // with no keyboard over it.
    var nearbyShown by rememberSaveable { mutableStateOf(false) }
    // Back to the favorites, from the search and from the nearby screen:
    // drop the focus and the keyboard (the mode derives from them and the
    // query).
    // The control that switched the screen is gone afterwards (the back
    // arrow gives way to the logo, the nearby button leaves the bar), and the
    // focus with it. The new screen's headline takes it, like on iOS, so
    // TalkBack and keyboard users start at its top and hear where they are
    // (2.4.3).
    val headlineFocus = remember { FocusRequester() }
    var headlineFocusPending by remember { mutableStateOf(false) }
    val leaveSearch: () -> Unit = {
        query = ""
        nearbyShown = false
        focusManager.clearFocus()
        keyboard?.hide()
        headlineFocusPending = true
    }
    // The favorites screen's way to the nearby stations, like the iOS
    // showNearby(): leave the search, open the nearby screen and have its
    // section locate without a second tap.
    val showNearby: () -> Unit = {
        leaveSearch()
        search.requestNearby()
        nearbyShown = true
    }
    // Opening the search leaves the nearby screen.
    LaunchedEffect(searchFocused) {
        if (searchFocused) nearbyShown = false
    }
    BackHandler(enabled = searchFocused || nearbyShown || query.isNotEmpty()) { leaveSearch() }
    // The recent searches start collapsed and collapse again whenever the
    // mode changes: the search opens, a search runs. Not saved (FR17a).
    var recentsExpanded by remember { mutableStateOf(false) }
    val favorites by monitor.favorites.collectAsState()
    val isRefreshing by monitor.isLoading.collectAsState()
    val pendingOnboarding by monitor.pendingOnboarding.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    // Read when a message is announced, not in composition: LocalResources
    // follows a configuration change (lint LocalContextGetResourceValueCall).
    val resources = LocalResources.current
    val screenReaderOn = remember(context) {
        context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
    }
    // The screen's one polite live region (moves, refresh outcomes, added
    // and removed favorites). Above both the list and the detail, so an
    // announcement survives the switch between them.
    val announcer = rememberAnnouncer()
    // The undo after removing a favorite from the list (a11yland/Hissi#28).
    // In the bottom bar, above the search field — part of the layout, not
    // laid over it, so it never covers the row that has the focus (WCAG
    // 2.4.11/2.4.12).
    val snackbarHost = remember { SnackbarHostState() }
    // "Reihenfolge ändern": up/down buttons in every row instead of the
    // star — the way to reorder without dragging (a11yland/Hissi#14).
    var reordering by rememberSaveable { mutableStateOf(false) }
    // "Über Hissi" behind the app bar logo, like the iOS toolbar logo, and the
    // disruption alerts behind the bell, like the iOS live status. Here rather
    // than in the Scaffold, because the store rating check must see them.
    var showsAbout by rememberSaveable { mutableStateOf(false) }
    var showsAlerts by rememberSaveable { mutableStateOf(false) }
    // The removal the undo snackbar offers, null when none shows (FR26). Here
    // for the same reason as the sheets (ReviewGate: no undo showing).
    var undoChange by remember { mutableStateOf<MonitorViewModel.FavoriteChange.Removed?>(null) }
    // Where the focus goes after a removal (next row, previous row, empty
    // state) or an undo (the restored row) — a11yland/Hissi#28.
    var listFocusTarget by remember { mutableStateOf<ListFocusTarget?>(null) }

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
    // The station opened from the nearby screen, below the detail: an elevator
    // opened from it leads back to it.
    val station by search.station.collectAsState()
    val stationListState = remember(station?.row?.id) { LazyListState() }
    val nearbyList = remember { NearbyListState() }
    LaunchedEffect(nearbyRequests) {
        if (nearbyRequests == 0) return@LaunchedEffect
        // The list is on screen afterwards (FR23): an open elevator gives way.
        selected = null
        if (station != null && nearbyShown) {
            // The nearby list is right behind the station.
            search.closeStation()
        } else {
            showNearby()
        }
    }
    // The printed QR code: an empty search with the field open, like the iOS
    // showSearch(). Whatever covers the search gives way. The field takes the
    // focus once it is on screen again, and not below the welcome sheet.
    var searchFocusPending by remember { mutableStateOf(false) }
    LaunchedEffect(searchRequests) {
        if (searchRequests == 0) return@LaunchedEffect
        showsAbout = false
        showsAlerts = false
        selected = null
        search.closeStation()
        query = ""
        nearbyShown = false
        headlineFocusPending = false
        searchFocusPending = true
    }
    LaunchedEffect(searchFocusPending, selected, station, pendingOnboarding) {
        if (!searchFocusPending || selected != null || station != null || pendingOnboarding != null) {
            return@LaunchedEffect
        }
        withFrameNanos {}
        runCatching { searchFocus.requestFocus() }
        keyboard?.show()
        searchFocusPending = false
    }

    val mode = when {
        query.isNotBlank() -> Mode.Results
        nearbyShown -> Mode.Nearby
        searchFocused -> Mode.Recents
        else -> Mode.Favorites
    }
    LaunchedEffect(mode) {
        if (mode != Mode.Nearby) nearbyList.reset()
        recentsExpanded = false
    }
    // Once the favorites or the nearby screen is up: the search field gives
    // its focus up a frame after leaveSearch.
    LaunchedEffect(mode, headlineFocusPending, selected, station) {
        if (!headlineFocusPending || selected != null || station != null) return@LaunchedEffect
        if (mode == Mode.Favorites || mode == Mode.Nearby) {
            runCatching { headlineFocus.requestFocus() }
            headlineFocusPending = false
        }
    }

    // Refresh on (re)entering the foreground, then every 30 minutes while it
    // stays there — the Android counterpart of the iOS on-appear +
    // scenePhase-active + Task.sleep loop.
    // inForeground: the store rating only asks while the app is in front (FR18a).
    var inForeground by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        inForeground = true
        val job = scope.launch {
            monitor.refresh()
            while (true) {
                delay(RefreshInterval.interval)
                monitor.refresh()
            }
        }
        onPauseOrDispose {
            job.cancel()
            inForeground = false
        }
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

    // A favorite added or removed anywhere (list, search, detail) is
    // announced in the iOS words; a removal from the list also offers undo
    // and hands the focus on. The snackbar's text is the announcement
    // already spoken, so only its buttons are exposed to TalkBack
    // (UndoSnackbar). With a screen reader on it stays until dismissed —
    // no time limit to reach "Rückgängig" (2.2.1, 2.2.3); otherwise the
    // long duration, which SnackbarHost stretches to the user's "time to
    // take action" setting.
    val favoriteChange by monitor.favoriteChange.collectAsState()
    val undoLabel = stringResource(R.string.undo)
    LaunchedEffect(favoriteChange) {
        val change = favoriteChange ?: return@LaunchedEffect
        monitor.consumeFavoriteChange()
        when (change) {
            is MonitorViewModel.FavoriteChange.Added -> {
                announcer.announce(resources.getString(R.string.fav_added_announcement, change.subject))
                if (change.restored) listFocusTarget = ListFocusTarget(change.elevator.id)
            }
            is MonitorViewModel.FavoriteChange.Removed -> {
                val message = resources.getString(R.string.fav_removed_announcement, change.subject)
                announcer.announce(message)
                if (change.fromList) {
                    listFocusTarget = ListFocusTarget(change.focusId)
                    snackbarHost.currentSnackbarData?.dismiss()
                    undoChange = change
                    scope.launch {
                        val result = snackbarHost.showSnackbar(
                            message = message,
                            actionLabel = undoLabel,
                            withDismissAction = screenReaderOn,
                            duration = if (screenReaderOn) SnackbarDuration.Indefinite else SnackbarDuration.Long,
                        )
                        // A newer removal may have taken the bar meanwhile.
                        if (undoChange === change) undoChange = null
                        if (result == SnackbarResult.ActionPerformed) monitor.undoRemoval(change)
                    }
                }
            }
        }
    }
    // Reordering needs two rows, and belongs to the favorites list.
    LaunchedEffect(mode, favorites.size) {
        if (mode != Mode.Favorites || favorites.size < 2) reordering = false
    }

    // The store rating (FR18a, ReviewGate): asked once a favorites refresh has
    // landed and the screen is calm. The check runs again after the 2 s delay,
    // with the screen as it is then — hence the state read through
    // rememberUpdatedState, not the moment captured at launch.
    val refreshFailures by monitor.refreshFailures.collectAsState()
    val reviewMoment = ReviewGate.Moment(
        refreshSucceeded = refreshFailures.isEmpty(),
        allFavoritesWorking = favorites.all { it.isWorking == true },
        appInForeground = inForeground,
        onFavorites = mode == Mode.Favorites && !reordering,
        sheetOpen = pendingOnboarding != null || showsAbout || showsAlerts,
        undoShowing = undoChange != null,
        detailOpen = selected != null || station != null,
    )
    val latestReviewMoment by rememberUpdatedState(reviewMoment)
    val activity = LocalActivity.current
    var refreshWasRunning by remember { mutableStateOf(false) }
    LaunchedEffect(isRefreshing) {
        // A refresh landed: the loading flag went off. Its first value is not one.
        val landed = refreshWasRunning && !isRefreshing
        refreshWasRunning = isRefreshing
        if (!landed || activity == null) return@LaunchedEffect
        // Cancelled by the next refresh, so only a settled refresh is checked.
        delay(REVIEW_CALM_DELAY_MS)
        if (monitor.mayAskForReview(latestReviewMoment)) {
            // Stored first: the quota is spent even if the dialog is cancelled.
            monitor.reviewRequested()
            requestPlayReview(activity)
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        val pushed = selected
        if (pushed != null) {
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
        } else if (station != null) {
            BackHandler(onBack = search::closeStation)
            StationScreen(
                search = search,
                monitor = monitor,
                listState = stationListState,
                onOpen = {
                    openedFavoriteId = null
                    selected = it
                },
                onBack = search::closeStation,
            )
        } else {
            pendingOnboarding?.let { sheet ->
                OnboardingSheet(sheet = sheet, onDismiss = { monitor.dismissOnboarding() })
            }

            if (showsAbout) {
                AboutSheet(onDismiss = { showsAbout = false })
            }
            val alertsEnabled by monitor.alertsEnabled.collectAsState()
            val liveStatus by monitor.liveStatus.collectAsState()
            if (showsAlerts) {
                AlertsSheet(
                    enabled = alertsEnabled,
                    onSetEnabled = monitor::setAlertsEnabled,
                    liveStatus = liveStatus,
                    canStartUntilRepaired = LiveStatusRules.canStart(LiveStatusMode.UNTIL_REPAIRED, favorites),
                    onStartLiveStatus = monitor::startLiveStatus,
                    onStopLiveStatus = monitor::stopLiveStatus,
                    onDismiss = { showsAlerts = false },
                )
            }
            Scaffold(
                // Keeps the bottom search field above the keyboard instead of the
                // system panning the whole window (which would push the app bar off).
                modifier = Modifier.imePadding(),
                topBar = {
                    CenterAlignedTopAppBar(
                        // The favorites are the home screen (FR24): only there
                        // this is the logo, on every other mode the way back
                        // to them.
                        navigationIcon = {
                            if (mode == Mode.Favorites) {
                                // The logo is decorative (AppIcon), so the button carries
                                // the name — "Über Hissi", for TalkBack and Voice Access.
                                val aboutLabel = stringResource(R.string.about_open)
                                IconButton(
                                    onClick = { showsAbout = true },
                                    modifier = Modifier.semantics { contentDescription = aboutLabel },
                                ) {
                                    AppIcon(size = 28.dp, cornerRadius = 6.dp)
                                }
                            } else {
                                // From the nearby screen and from the search, with or
                                // without a query (which is dropped).
                                IconButton(onClick = leaveSearch) {
                                    Icon(
                                        Icons.AutoMirrored.Filled.ArrowBack,
                                        contentDescription = stringResource(R.string.show_favorites),
                                    )
                                }
                            }
                        },
                        // Empty on purpose: the mode's headline sits below the bar,
                        // large and left-aligned, like the iOS screen.
                        title = {},
                        actions = {
                            ListActions(
                                favoritesMode = mode == Mode.Favorites,
                                favoriteCount = favorites.size,
                                isRefreshing = isRefreshing,
                                isDark = isDark,
                                alertsEnabled = alertsEnabled,
                                liveStatusRunning = liveStatus != null,
                                monitor = monitor,
                                onRefresh = { scope.launch { monitor.refresh(manual = true) } },
                                onToggleAppearance = onToggleAppearance,
                                onShowAlerts = { showsAlerts = true },
                                onShowNearby = showNearby,
                                onReorder = {
                                    reordering = true
                                    announcer.announce(resources.getString(R.string.reorder_hint))
                                },
                            )
                        },
                    )
                },
                bottomBar = {
                    Surface(tonalElevation = 3.dp) {
                        Column {
                            SnackbarHost(snackbarHost) { data -> UndoSnackbar(data) }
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
                        focus = headlineFocus,
                    )
                    if (mode == Mode.Favorites) {
                        failureNotice?.let { RefreshFailureCard(it) }
                    }
                    when (mode) {
                        Mode.Favorites -> FavoritesContent(
                            monitor = monitor,
                            listState = favoritesListState,
                            announce = announcer::announce,
                            screenReaderOn = screenReaderOn,
                            reordering = reordering,
                            onReorderDone = { reordering = false },
                            focusTarget = listFocusTarget,
                            onFocusTargetHandled = { listFocusTarget = null },
                            focusReturnId = openedFavoriteId.takeIf { focusReturnPending },
                            onFocusReturned = { focusReturnPending = false },
                            onOpen = {
                                openedFavoriteId = it.id
                                selected = it
                            },
                        )
                        // The nearby stations only (FR19a).
                        Mode.Nearby -> Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(rememberScrollState())
                                .padding(16.dp),
                        ) {
                            NearbySection(
                                search = search,
                                nearby = nearbyList,
                                onSelect = { row ->
                                    openedFavoriteId = null
                                    selected = search.openStation(row)
                                },
                            )
                        }
                        Mode.Recents -> RecentsContent(
                            search = search,
                            expanded = recentsExpanded,
                            onToggle = { recentsExpanded = !recentsExpanded },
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
        LiveRegion(announcer)
    }
}

// The mode's headline below the app bar, not in it: large and left-aligned,
// outside the scrolling content so it stays while the list moves. The
// favorites carry the poll time at its right — one shared poll covers all of
// them, so "checked" is global (the rows show the source's data age). The
// nearby screen names its radius right below the title (FR19a), so an empty
// list reads as "nothing within reach" rather than as a failure — title and
// radius are one heading.
@Composable
private fun Headline(mode: Mode, lastChecked: java.time.Instant?, focus: FocusRequester) {
    Row(
        verticalAlignment = Alignment.Bottom,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(top = 4.dp, bottom = 8.dp),
    ) {
        // Focusable only to receive the focus after a screen switch (see
        // headlineFocus in ContentScreen).
        Column(
            modifier = Modifier
                .weight(1f)
                .focusRequester(focus)
                .focusable()
                .semantics(mergeDescendants = true) { heading() },
        ) {
            Text(
                stringResource(
                    when (mode) {
                        Mode.Favorites -> R.string.title_favorites
                        Mode.Nearby -> R.string.title_nearby
                        Mode.Recents, Mode.Results -> R.string.title_search
                    },
                ),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
            if (mode == Mode.Nearby) {
                Text(
                    stringResource(
                        R.string.nearby_within,
                        distanceLabel(NearbyStations.WALKING_RADIUS_METERS),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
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

// The calm moment of the store rating holds this long after a favorites
// refresh landed (FR18a, ReviewGate; iOS: Task.sleep(2 s) in ContentView).
private const val REVIEW_CALM_DELAY_MS = 2_000L

// `Recents` is the search before a query is typed; `Nearby` a screen of its
// own, never part of the search.
private enum class Mode { Favorites, Nearby, Recents, Results }

private val monitoredElevatorSaver = Saver<MonitoredElevator?, String>(
    save = { value -> value?.let { Json.encodeToString(it) } ?: "" },
    restore = { saved ->
        saved.takeIf { it.isNotEmpty() }?.let {
            runCatching { Json.decodeFromString<MonitoredElevator>(it) }.getOrNull()
        }
    },
)

// MARK: Favorites

// Where the list puts the focus next: a row, or the empty state (id null).
// A new instance per request.
class ListFocusTarget(val id: String?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FavoritesContent(
    monitor: MonitorViewModel,
    listState: LazyListState,
    announce: (String) -> Unit,
    screenReaderOn: Boolean,
    // "Reihenfolge ändern" is on: arrows instead of grip and star.
    reordering: Boolean,
    onReorderDone: () -> Unit,
    // After a removal or an undo (a11yland/Hissi#28).
    focusTarget: ListFocusTarget?,
    onFocusTargetHandled: () -> Unit,
    // The favorite to put the focus back on, set once on the way back from
    // its detail screen.
    focusReturnId: String?,
    onFocusReturned: () -> Unit,
    onOpen: (MonitoredElevator) -> Unit,
) {
    val favorites by monitor.favorites.collectAsState()
    val isRefreshing by monitor.isLoading.collectAsState()
    val notUpdatedIds by monitor.notUpdatedIds.collectAsState()
    val scope = rememberCoroutineScope()
    val resources = LocalResources.current
    // Focus is only moved for TalkBack and keyboard users — a touch user
    // would just see a focus highlight on the row.
    val inputModeManager = LocalInputModeManager.current
    val keyboardMode = inputModeManager.inputMode == InputMode.Keyboard
    val movesFocus = { screenReaderOn || inputModeManager.inputMode == InputMode.Keyboard }

    // The row that may take the focus (back from the detail, after a
    // removal or an undo). Held for as long as the list is composed: the
    // request is consumed right away, but the row has to stay the focus
    // target until it has the focus.
    val returnId = remember { focusReturnId }
    var focusRowId by remember { mutableStateOf(returnId) }
    val rowFocus = remember { FocusRequester() }
    val emptyFocus = remember { FocusRequester() }

    // After a removal the focus goes on to the row that moved into its
    // place, the one before when it was the last, or the empty state —
    // instead of being lost with the row. After an undo, to the restored row.
    LaunchedEffect(focusTarget) {
        val target = focusTarget ?: return@LaunchedEffect
        val id = target.id
        if (id == null) {
            if (movesFocus()) {
                withFrameNanos { }
                runCatching { emptyFocus.requestFocus() }
            }
        } else {
            val index = favorites.indexOfFirst { it.id == id }
            if (index >= 0) {
                focusRowId = id
                if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
                    listState.scrollToItem(index)
                }
                if (movesFocus()) {
                    withFrameNanos { }
                    runCatching { rowFocus.requestFocus() }
                }
            }
        }
        onFocusTargetHandled()
    }

    if (favorites.isEmpty()) {
        // One element for TalkBack, and focusable for screen reader and
        // keyboard so the focus has somewhere to go after the last removal.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp)
                .focusRequester(emptyFocus)
                .focusProperties { canFocus = screenReaderOn || keyboardMode }
                .focusable()
                .semantics(mergeDescendants = true) {},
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
    // actions and arrows don't, so say it. 1-based, like the iOS
    // announcement.
    val announceMove = { elevator: MonitoredElevator, position: Int, count: Int ->
        announce(resources.getString(R.string.moved_announcement, elevator.stationName, position, count))
    }
    // One step without a drag (custom actions, arrows). `otherFocus`: the
    // row's other arrow, which takes the focus when this one ends up
    // disabled at the top or bottom — the focus would be lost otherwise.
    val moveRow = { elevator: MonitoredElevator, index: Int, delta: Int, otherFocus: FocusRequester? ->
        monitor.moveBy(index, delta)?.let { target ->
            announceMove(elevator, target + 1, favorites.size)
            scope.launch {
                withFrameNanos { }
                if (listState.layoutInfo.visibleItemsInfo.none { it.index == target }) {
                    listState.scrollToItem(target)
                }
                if (otherFocus != null && (target == 0 || target == favorites.size - 1)) {
                    runCatching { otherFocus.requestFocus() }
                }
            }
        }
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
    // it the focus. Keyed on Unit: the list enters the composition anew on
    // the way back, and consuming the request must not cancel this effect.
    LaunchedEffect(Unit) {
        val id = returnId ?: return@LaunchedEffect
        onFocusReturned()
        val index = favorites.indexOfFirst { it.id == id }
        if (index < 0) return@LaunchedEffect
        if (listState.layoutInfo.visibleItemsInfo.none { it.index == index }) {
            listState.scrollToItem(index)
        }
        if (!movesFocus()) return@LaunchedEffect
        withFrameNanos { }
        runCatching { rowFocus.requestFocus() }
    }
    val moveUpLabel = stringResource(R.string.move_up)
    val moveDownLabel = stringResource(R.string.move_down)

    Column(modifier = Modifier.fillMaxSize()) {
        if (reordering) ReorderBar(onDone = onReorderDone)
        PullToRefreshBox(
            isRefreshing = isRefreshing,
            onRefresh = { scope.launch { monitor.refresh(manual = true) } },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize()) {
                itemsIndexed(favorites, key = { _, elevator -> elevator.id }) { index, elevator ->
                    ReorderableItem(reorderableState, key = elevator.id) { isDragging ->
                        Surface(shadowElevation = if (isDragging) 4.dp else 0.dp) {
                            ElevatorRow(
                                elevator = elevator,
                                notUpdated = elevator.id in notUpdatedIds,
                                modifier = Modifier
                                    .longPressDraggableHandle(
                                        enabled = favorites.size > 1 && !reordering,
                                        onDragStopped = { monitor.commitManualOrder() },
                                    )
                                    // The focus target (see focusRowId). A
                                    // clickable is not focusable in touch
                                    // mode, which TalkBack runs in — so that
                                    // one row may be, while a screen reader
                                    // is on.
                                    .then(
                                        if (elevator.id == focusRowId) {
                                            Modifier
                                                .focusRequester(rowFocus)
                                                .focusProperties { if (screenReaderOn) canFocus = true }
                                        } else {
                                            Modifier
                                        },
                                    )
                                    // While reordering a tap opens nothing:
                                    // the arrows are the row's controls.
                                    .clickable(enabled = !reordering) { onOpen(elevator) }
                                    // Move-by-one, offered to assistive
                                    // technologies in place of the drag.
                                    // Lands in the manual order the same way.
                                    .semantics {
                                        customActions = buildList {
                                            if (index > 0) {
                                                add(
                                                    CustomAccessibilityAction(moveUpLabel) {
                                                        moveRow(elevator, index, -1, null)
                                                        true
                                                    },
                                                )
                                            }
                                            if (index < favorites.size - 1) {
                                                add(
                                                    CustomAccessibilityAction(moveDownLabel) {
                                                        moveRow(elevator, index, 1, null)
                                                        true
                                                    },
                                                )
                                            }
                                        }
                                    },
                            ) {
                                if (reordering) {
                                    // Visible single-tap and keyboard way to
                                    // move a row (2.5.7, 2.1.1). The star is
                                    // gone meanwhile, so a mistap next to an
                                    // arrow removes nothing. Each arrow
                                    // names its row: a list of identical
                                    // "Nach oben bewegen" says nothing when
                                    // read out of context.
                                    val subject = FavoriteFeedback.subject(elevator)
                                    val upFocus = remember { FocusRequester() }
                                    val downFocus = remember { FocusRequester() }
                                    IconButton(
                                        onClick = { moveRow(elevator, index, -1, downFocus) },
                                        enabled = index > 0,
                                        modifier = Modifier.focusRequester(upFocus),
                                    ) {
                                        Icon(
                                            Icons.Filled.KeyboardArrowUp,
                                            contentDescription = stringResource(R.string.move_up_named, subject),
                                        )
                                    }
                                    IconButton(
                                        onClick = { moveRow(elevator, index, 1, upFocus) },
                                        enabled = index < favorites.size - 1,
                                        modifier = Modifier.focusRequester(downFocus),
                                    ) {
                                        Icon(
                                            Icons.Filled.KeyboardArrowDown,
                                            contentDescription = stringResource(R.string.move_down_named, subject),
                                        )
                                    }
                                } else {
                                    // The grip says the rows can be dragged —
                                    // the gesture alone is invisible.
                                    // Decorative: the drag starts anywhere on
                                    // the row; "Reihenfolge ändern" and the
                                    // move actions are the alternatives.
                                    if (favorites.size > 1) {
                                        Icon(
                                            Icons.Filled.DragIndicator,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    FavoriteStar(isFavorite = true) {
                                        monitor.toggleFavorite(elevator, fromList = true)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// Above the list while "Reihenfolge ändern" is on: what to do, and the way
// out. Outside the list, so it stays while the list scrolls.
@Composable
private fun ReorderBar(onDone: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            stringResource(R.string.reorder_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onDone, modifier = Modifier.heightIn(min = 48.dp)) {
            Text(stringResource(R.string.reorder_done))
        }
    }
}

// The favorites screen's app bar actions, in the iOS order: sort, refresh,
// appearance, alerts, nearby (FR19a — with or without favorites). Where the
// bar runs out of room (narrow screen, large display size) the appearance
// toggle and then the alerts move into "Weitere Optionen", like the iOS
// visibility priorities; sort, refresh and nearby always stay.
@Composable
private fun ListActions(
    favoritesMode: Boolean,
    favoriteCount: Int,
    isRefreshing: Boolean,
    isDark: Boolean,
    alertsEnabled: Boolean,
    liveStatusRunning: Boolean,
    monitor: MonitorViewModel,
    onRefresh: () -> Unit,
    onToggleAppearance: () -> Unit,
    onShowAlerts: () -> Unit,
    onShowNearby: () -> Unit,
    onReorder: () -> Unit,
) {
    val showsSort = favoritesMode && favoriteCount > 1
    val showsRefresh = favoritesMode && favoriteCount > 0
    val showsAlerts = favoritesMode && favoriteCount > 0
    val showsNearby = favoritesMode
    // 48 dp per button; the bar keeps 4 dp on each side and the logo button
    // on the leading edge.
    val density = LocalDensity.current
    val barWidth = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val slots = ((barWidth - 8.dp - 48.dp) / 48.dp).toInt()
    val fixed = listOf(showsSort, showsRefresh, showsNearby).count { it }
    // Lowest priority first.
    val optional = buildList {
        add(OverflowAction.Appearance)
        if (showsAlerts) add(OverflowAction.Alerts)
    }
    val overflowed = if (fixed + optional.size <= slots) {
        emptyList()
    } else {
        val inline = (slots - fixed - 1).coerceIn(0, optional.size)
        optional.take(optional.size - inline)
    }

    val appearanceLabel = stringResource(if (isDark) R.string.appearance_light else R.string.appearance_dark)
    val appearanceIcon = if (isDark) Icons.Filled.LightMode else Icons.Filled.DarkMode
    // Three states, each with its own symbol and name (FR28): nothing on,
    // alerts on, live status running — the last outranks the second.
    val alertsIcon = when {
        liveStatusRunning -> Icons.Filled.NotificationsActive
        alertsEnabled -> Icons.Filled.Notifications
        else -> Icons.Outlined.Notifications
    }
    val alertsLabel = stringResource(
        when {
            liveStatusRunning -> R.string.alerts_bell_live_status
            alertsEnabled -> R.string.alerts_bell_on
            else -> R.string.alerts_title
        },
    )

    if (showsSort) SortMenu(monitor, onReorder = onReorder)
    if (showsRefresh) {
        // The button stays while the refresh runs — disabled, the spinner
        // inside, "wird aktualisiert" as its state — so TalkBack focus on it
        // isn't lost to a node that replaced it.
        val refreshLabel = stringResource(R.string.action_refresh)
        val refreshingState = stringResource(R.string.refreshing_state)
        IconButton(
            onClick = onRefresh,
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
    if (OverflowAction.Appearance !in overflowed) {
        IconButton(onClick = onToggleAppearance) {
            Icon(appearanceIcon, contentDescription = appearanceLabel)
        }
    }
    // The alerts cover the whole favorites set, so they are an action of
    // this screen — the bell, which shows what is on. Only with
    // favorites: nothing to report on otherwise.
    if (showsAlerts && OverflowAction.Alerts !in overflowed) {
        IconButton(onClick = onShowAlerts) {
            Icon(alertsIcon, contentDescription = alertsLabel)
        }
    }
    // Opens the nearby screen and starts the location fix.
    // Icon only: its name is the former button text, so Voice Access users
    // can say "Stationen in der Nähe anzeigen".
    if (showsNearby) {
        IconButton(onClick = onShowNearby) {
            Icon(Icons.Outlined.NearMe, contentDescription = stringResource(R.string.nearby_show))
        }
    }
    if (overflowed.isNotEmpty()) {
        var expanded by remember { mutableStateOf(false) }
        Box {
            IconButton(onClick = { expanded = true }) {
                Icon(Icons.Filled.MoreVert, contentDescription = stringResource(R.string.more_options))
            }
            DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                if (OverflowAction.Appearance in overflowed) {
                    DropdownMenuItem(
                        text = { Text(appearanceLabel) },
                        leadingIcon = { Icon(appearanceIcon, contentDescription = null) },
                        onClick = {
                            expanded = false
                            onToggleAppearance()
                        },
                    )
                }
                if (OverflowAction.Alerts in overflowed) {
                    DropdownMenuItem(
                        text = { Text(alertsLabel) },
                        leadingIcon = { Icon(alertsIcon, contentDescription = null) },
                        onClick = {
                            expanded = false
                            onShowAlerts()
                        },
                    )
                }
            }
        }
    }
}

private enum class OverflowAction { Appearance, Alerts }

// The undo snackbar in palette colours (the inverse scheme colours are not
// mapped from the palette): the tint as action colour on the high surface,
// a pair PaletteTest covers. The message is the announcement the live
// region has already spoken, so it is hidden from TalkBack here — the
// snackbar's own live region then only says that "Rückgängig" is there.
@Composable
private fun UndoSnackbar(data: SnackbarData) {
    val colors = MaterialTheme.colorScheme
    Snackbar(
        modifier = Modifier.padding(horizontal = 16.dp).padding(top = 8.dp),
        containerColor = colors.surfaceContainerHigh,
        contentColor = colors.onSurface,
        action = data.visuals.actionLabel?.let { label ->
            {
                TextButton(
                    onClick = { data.performAction() },
                    modifier = Modifier.heightIn(min = 48.dp),
                ) {
                    Text(label, color = colors.primary)
                }
            }
        },
        dismissAction = if (data.visuals.withDismissAction) {
            {
                IconButton(onClick = { data.dismiss() }) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(R.string.snackbar_dismiss),
                        tint = colors.onSurfaceVariant,
                    )
                }
            }
        } else {
            null
        },
    ) {
        Text(data.visuals.message, modifier = Modifier.clearAndSetSemantics { })
    }
}

// A polite live region (announceForAccessibility is deprecated since API
// 36): TalkBack reads every change of its text. Cleared for a frame first —
// a live region only speaks when its text changes, and the same sentence
// twice in a row is two answers.
@Stable
class Announcer(private val scope: CoroutineScope) {
    var text by mutableStateOf("")
        private set

    fun announce(message: String) {
        scope.launch {
            text = ""
            withFrameNanos { }
            text = message
        }
    }
}

@Composable
private fun rememberAnnouncer(): Announcer {
    val scope = rememberCoroutineScope()
    return remember(scope) { Announcer(scope) }
}

@Composable
private fun LiveRegion(announcer: Announcer) {
    Box(
        modifier = Modifier
            .size(1.dp)
            .semantics {
                liveRegion = LiveRegionMode.Polite
                contentDescription = announcer.text
            },
    )
}

// Sorting sits on the top level, not behind an overflow menu: it belongs to
// the list below it. The menu is a state display — which order the list is
// in, and the way back to the default. Nothing in here has to be set before
// dragging a row.
@Composable
private fun SortMenu(monitor: MonitorViewModel, onReorder: () -> Unit) {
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
            // The way to reorder without dragging (a11yland/Hissi#14):
            // arrows in every row until "Fertig".
            HorizontalDivider()
            DropdownMenuItem(
                text = { Text(stringResource(R.string.reorder_start)) },
                leadingIcon = { Icon(Icons.Filled.Reorder, contentDescription = null) },
                onClick = {
                    expanded = false
                    onReorder()
                },
            )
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

// Alerts and live status behind the bell (FR28) — the counterpart of the iOS
// AlertsSheet: the title and two cards, "Dauerhaft" (standing alerts) and
// "Für die Fahrt (Live-Status)", sized to their content. Scrollable for the
// heights they do not fit (landscape, large font).
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AlertsSheet(
    enabled: Boolean,
    onSetEnabled: (Boolean) -> Unit,
    liveStatus: LiveStatusSession?,
    canStartUntilRepaired: Boolean,
    onStartLiveStatus: (LiveStatusMode) -> Unit,
    onStopLiveStatus: () -> Unit,
    onDismiss: () -> Unit,
) {
    // On the screen ground, so the cards read as cards — like the iOS sheet.
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        dragHandle = { SheetDragHandle() },
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                stringResource(R.string.alerts_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                AlertsSection(enabled = enabled, onSetEnabled = onSetEnabled)
            }
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                LiveStatusSection(
                    session = liveStatus,
                    canStartUntilRepaired = canStartUntilRepaired,
                    onStart = onStartLiveStatus,
                    onStop = onStopLiveStatus,
                )
            }
        }
    }
}
