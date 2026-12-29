package com.a11yland.hissi.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.CreationExtras
import com.a11yland.hissi.HissiApplication
import com.a11yland.hissi.core.DisruptionAlert
import com.a11yland.hissi.core.FavoriteFeedback
import com.a11yland.hissi.core.FavoritesOps
import com.a11yland.hissi.core.FavoritesOrder
import com.a11yland.hissi.core.FavoritesOrdering
import com.a11yland.hissi.core.LiveStatusMode
import com.a11yland.hissi.core.LiveStatusSession
import com.a11yland.hissi.core.MonitoredElevator
import com.a11yland.hissi.core.RefreshFailureNotice
import com.a11yland.hissi.core.ReviewGate
import com.a11yland.hissi.core.WelcomeGate
import com.a11yland.hissi.data.AppContainer
import com.a11yland.hissi.data.FavoritesRefresher
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// The Android counterpart of ElevatorMonitorService: favorites state plus the
// refresh orchestration. All list/merge logic is the fixture-tested :core.
class MonitorViewModel(private val container: AppContainer) : ViewModel() {
    private val _favorites = MutableStateFlow<List<MonitoredElevator>>(emptyList())
    val favorites: StateFlow<List<MonitoredElevator>> = _favorites.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    // Favorites the last refresh could not reach. They keep the status they
    // showed; the list says so (failureNotice). Cleared only by a refresh
    // that reaches them, not at the start of the next one, so the notice
    // doesn't flicker and isn't re-announced by every poll.
    private val failedIds = MutableStateFlow<Set<String>>(emptySet())

    // The fixed card above the list while favorites couldn't be refreshed;
    // derived, so removing a favorite updates it.
    val failureNotice: StateFlow<RefreshFailureNotice?> =
        combine(_favorites, failedIds) { favorites, failed -> RefreshFailureNotice.of(favorites, failed) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // The favorites to mark "Nicht aktualisiert" in their rows (FR10): the
    // card says how many, the rows say which. Gone with the next refresh
    // that reaches them.
    val notUpdatedIds: StateFlow<Set<String>> =
        combine(_favorites, failedIds) { favorites, failed -> RefreshFailureNotice.notUpdatedIds(favorites, failed) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    // The favorites a refresh could not reach, as the last refresh left them
    // (empty: it reached everyone). The store rating needs it (FR18a).
    val refreshFailures: StateFlow<Set<String>> = failedIds.asStateFlow()

    private val refreshMutex = Mutex()

    // A favorite added or removed (a11yland/Hissi#28): the screen announces
    // it, and a removal from the favorites list offers undo and moves the
    // focus on. `subject` is the elevator as the announcement names it
    // (FavoriteFeedback.subject). A new instance per change, taken once.
    sealed class FavoriteChange {
        abstract val elevator: MonitoredElevator
        abstract val subject: String

        class Added(
            override val elevator: MonitoredElevator,
            override val subject: String,
            // Brought back by "Rückgängig": its row takes the focus that the
            // snackbar's button loses.
            val restored: Boolean = false,
        ) : FavoriteChange()

        class Removed(
            override val elevator: MonitoredElevator,
            override val subject: String,
            // Where it stood, for undo.
            val index: Int,
            // Removed with the star in the favorites list (not search or
            // detail, where the row stays and the star adds it back).
            val fromList: Boolean,
            // The row that takes the focus, null for the empty state.
            val focusId: String?,
        ) : FavoriteChange()
    }

    private val _favoriteChange = MutableStateFlow<FavoriteChange?>(null)
    val favoriteChange: StateFlow<FavoriteChange?> = _favoriteChange.asStateFlow()

    fun consumeFavoriteChange() {
        _favoriteChange.value = null
    }

    // What a finished refresh has to say to TalkBack users, or null when it
    // stays silent: a manual refresh always answers (the tap needs feedback),
    // a routine poll only when a status really changed — the alert
    // transition rules (DisruptionAlert), so the app speaks exactly when a
    // notification would — or when the failure notice appears
    // (RefreshFailureNotice.shouldAnnounce). A new instance per refresh, so
    // the same sentence twice in a row is still spoken twice.
    //
    // `failure`: the notice this refresh has to announce, with the error
    // haptic. `noChange`: a manual refresh that reached everyone and found
    // nothing new.
    class RefreshAnnouncement(
        val alert: DisruptionAlert?,
        val failure: RefreshFailureNotice?,
        val noChange: Boolean,
    )

    private val _refreshAnnouncement = MutableStateFlow<RefreshAnnouncement?>(null)
    val refreshAnnouncement: StateFlow<RefreshAnnouncement?> = _refreshAnnouncement.asStateFlow()

    // Taken once: the favorites list is not always on screen, and coming
    // back to it must not repeat an old sentence.
    fun consumeRefreshAnnouncement() {
        _refreshAnnouncement.value = null
    }

    // How the list is sorted. The stored list is always the displayed order,
    // so this only steers writes.
    private val _order = MutableStateFlow(FavoritesOrder.DEFAULT)
    val order: StateFlow<FavoritesOrder> = _order.asStateFlow()

    // Whether the drag in flight actually moved a row — a drop back onto the
    // starting position must not flip the list into manual mode.
    private var movedSinceDragStart = false

    // Welcome on first launch, "Was ist neu" once per curated release.
    private val _pendingOnboarding = MutableStateFlow<WelcomeGate.Sheet?>(null)
    val pendingOnboarding: StateFlow<WelcomeGate.Sheet?> = _pendingOnboarding.asStateFlow()

    // The disruption-alerts opt-in; persistence and worker scheduling live in
    // AlertsRepository, this is the UI's view of it.
    private val _alertsEnabled = MutableStateFlow(false)
    val alertsEnabled: StateFlow<Boolean> = _alertsEnabled.asStateFlow()

    init {
        viewModelScope.launch {
            // Before the first read: a list in the former default order moves
            // to "Störungen zuerst" once.
            container.favorites.adoptBrokenFirstDefaultIfNeeded()
            _favorites.value = container.favorites.load()
            _order.value = container.favorites.loadOrder()
            _pendingOnboarding.value = container.onboarding.pendingSheet()
            _alertsEnabled.value = container.alerts.isEnabled()
        }
    }

    // The live status the user starts for a trip (FR21); session, checks and
    // notification live in LiveStatusRepository.
    val liveStatus: StateFlow<LiveStatusSession?> = container.liveStatus.session

    fun startLiveStatus(mode: LiveStatusMode) {
        viewModelScope.launch { container.liveStatus.start(mode) }
    }

    fun stopLiveStatus() {
        viewModelScope.launch { container.liveStatus.stop() }
    }

    fun setAlertsEnabled(enabled: Boolean) {
        if (enabled == _alertsEnabled.value) return
        _alertsEnabled.value = enabled
        viewModelScope.launch { container.alerts.setEnabled(enabled) }
    }

    // Switching the mode re-sorts the stored list, so every write that
    // follows keeps the displayed order.
    fun setOrder(order: FavoritesOrder) {
        if (order == _order.value) return
        _order.value = order
        viewModelScope.launch { _favorites.value = container.favorites.setOrder(order) }
    }

    // A drag in flight reorders the in-memory list only — the rows follow
    // the finger; the store learns the result once, on drop.
    fun move(fromIndex: Int, toIndex: Int) {
        val reordered = FavoritesOrdering.moved(_favorites.value, fromIndex, toIndex)
        if (reordered == _favorites.value) return
        _favorites.value = reordered
        movedSinceDragStart = true
    }

    // One step up or down without a drag (the row actions, the arrows of
    // "Reihenfolge ändern", a11yland/Hissi#14) — lands in the manual order
    // the same way. Returns the new index, or null when nothing moved.
    fun moveBy(index: Int, delta: Int): Int? {
        val target = index + delta
        if (target !in _favorites.value.indices || index !in _favorites.value.indices) return null
        move(index, target)
        commitManualOrder()
        return target
    }

    // A drag is what puts the list into manual mode — re-deriving the order
    // afterwards would undo it.
    fun commitManualOrder() {
        if (!movedSinceDragStart) return
        movedSinceDragStart = false
        _order.value = FavoritesOrder.MANUAL
        viewModelScope.launch { container.favorites.setManualOrder(_favorites.value) }
    }

    // The store rating (FR18a): may the Play dialog be requested now, given
    // what the screen shows. Local counters only, nothing is sent.
    suspend fun mayAskForReview(moment: ReviewGate.Moment): Boolean =
        container.review.mayAsk(favorites = _favorites.value.size, isCalm = ReviewGate.isCalm(moment))

    // Stored whether or not Play shows the dialog (ReviewRepository.markAsked).
    suspend fun reviewRequested() = container.review.markAsked()

    fun dismissOnboarding() {
        val sheet = _pendingOnboarding.value ?: return
        _pendingOnboarding.value = null
        viewModelScope.launch {
            when (sheet) {
                is WelcomeGate.Sheet.Welcome -> container.onboarding.markWelcomeSeen()
                is WelcomeGate.Sheet.WhatsNew -> container.onboarding.markWhatsNewSeen(sheet.version)
            }
        }
    }

    // Refreshes all favorites in one catalog batch (FavoritesRefresher — the
    // path the widget reload shares); a bridged seed-id favorite comes back
    // under its live identity and the id migration is persisted. Failures
    // keep previous values and surface the failure notice. The widget
    // re-renders afterwards either way — its data is the store this refresh
    // just wrote.
    //
    // `manual`: the user asked (button, pull) — see refreshAnnouncement.
    suspend fun refresh(manual: Boolean = false) {
        refreshMutex.withLock {
            _isLoading.value = true
            try {
                // Android removes the notification at the end time; the
                // session goes when code next runs — here at the latest.
                container.liveStatus.endIfDue()
                val previous = _favorites.value
                val noticeWasShown = RefreshFailureNotice.of(previous, failedIds.value) != null
                val result = FavoritesRefresher.refreshAll(container)
                // Into the list as it is now, not the one the refresh read:
                // a row moved, removed or restored meanwhile stays so
                // (FavoritesOps.mergedRefresh). "Störungen zuerst" re-sorts
                // by the fresh statuses, as the store did — but not under a
                // drag in flight.
                val merged = FavoritesOps.mergedRefresh(_favorites.value, result.elevators, result.migratedIds)
                val refreshed =
                    if (_order.value == FavoritesOrder.BROKEN_FIRST && !movedSinceDragStart) {
                        FavoritesOrdering.byBrokenFirst(merged)
                    } else {
                        merged
                    }
                _favorites.value = refreshed
                failedIds.value = result.failedIds
                val failed = result.failedIds.isNotEmpty()
                val notice = RefreshFailureNotice.of(refreshed, result.failedIds)
                val announcesFailure = RefreshFailureNotice.shouldAnnounce(
                    notice, wasShown = noticeWasShown, requestedByUser = manual,
                )
                val alert = DisruptionAlert.transition(previous, refreshed)
                // "No change" on top of a failure would contradict it.
                val noChange = alert == null && manual && !failed
                if (alert != null || noChange || announcesFailure) {
                    _refreshAnnouncement.value = RefreshAnnouncement(
                        alert = alert,
                        failure = notice.takeIf { announcesFailure },
                        noChange = noChange,
                    )
                }
                container.reloadWidgets()
                // A running live status shows what the list shows. What the
                // app announced in front counts as announced: the baseline
                // moves, so its next check does not alert for the same change.
                if (container.liveStatus.session.value != null) {
                    container.liveStatus.saveBaseline(result.elevators)
                    container.liveStatus.present(result.elevators)
                }
            } finally {
                _isLoading.value = false
            }
        }
    }

    private fun isFavorite(id: String): Boolean = _favorites.value.any { it.id == id }

    // `fromList`: the star of a row in the favorites list — see
    // FavoriteChange.Removed.
    fun toggleFavorite(elevator: MonitoredElevator, fromList: Boolean = false) {
        viewModelScope.launch {
            val before = _favorites.value
            if (isFavorite(elevator.id)) {
                val stored = before.first { it.id == elevator.id }
                _favorites.value = container.favorites.remove(elevator.id)
                container.reloadWidgets()
                _favoriteChange.value = FavoriteChange.Removed(
                    elevator = stored,
                    subject = FavoriteFeedback.subject(stored),
                    index = before.indexOfFirst { it.id == elevator.id },
                    fromList = fromList,
                    focusId = FavoriteFeedback.focusAfterRemoval(before, elevator.id),
                )
            } else {
                _favorites.value = container.favorites.add(elevator)
                container.reloadWidgets()
                _favoriteChange.value = FavoriteChange.Added(elevator, FavoriteFeedback.subject(elevator))
                // Search results can carry no status (e.g. a superseded
                // catalog build) — fetch it now instead of waiting for the
                // next cycle.
                if (elevator.isWorking == null) refresh()
            }
        }
    }

    // "Rückgängig" on the removal snackbar: the favorite goes back where it
    // stood, with its last status, and is announced as added.
    fun undoRemoval(removed: FavoriteChange.Removed) {
        viewModelScope.launch {
            if (isFavorite(removed.elevator.id)) return@launch
            _favorites.value = container.favorites.restore(removed.elevator, removed.index)
            container.reloadWidgets()
            _favoriteChange.value = FavoriteChange.Added(
                removed.elevator,
                FavoriteFeedback.subject(removed.elevator),
                restored = true,
            )
        }
    }

    companion object {
        val Factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>, extras: CreationExtras): T {
                val app = extras[ViewModelProvider.AndroidViewModelFactory.APPLICATION_KEY]
                    as HissiApplication
                return MonitorViewModel(app.container) as T
            }
        }
    }
}
