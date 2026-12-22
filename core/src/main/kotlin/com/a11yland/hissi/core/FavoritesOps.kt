package com.a11yland.hissi.core

// The pure favorites-list operations behind the app's favorites store,
// ported from `Shared/FavoritesStore.swift` (persistence itself is DataStore,
// app-side). The iOS one-time legacy cleanup is deliberately not ported —
// this app never stored pre-migration ids.
object FavoritesOps {
    // Adding lives in FavoritesOrdering.inserting — a new favorite is
    // stamped with its add time and prepended, in both sort modes.
    fun removed(favorites: List<MonitoredElevator>, id: String): List<MonitoredElevator> =
        favorites.filterNot { it.id == id }

    // Folds a refresh result into the list on screen. The refresh read the
    // store when it started; meanwhile the user may have moved a row (a drag
    // or the arrows — the store learns that order only afterwards), removed
    // a favorite or brought one back. So the list on screen stays
    // authoritative for membership and order, and the refresh only supplies
    // each record's status: taking the result as it is would put a moved
    // row back and resurrect a removed one. `migratedIds` maps the ids the
    // refresh rewrote (seed id to live id, FavoritesOps.migrated) old to new.
    // A favorite the result lacks (added meanwhile) stays as it is.
    fun mergedRefresh(
        current: List<MonitoredElevator>,
        refreshed: List<MonitoredElevator>,
        migratedIds: Map<String, String> = emptyMap(),
    ): List<MonitoredElevator> {
        val byId = refreshed.associateBy { it.id }
        val seen = mutableSetOf<String>()
        return current
            .map { favorite -> byId[migratedIds[favorite.id] ?: favorite.id] ?: favorite }
            .filter { seen.add(it.id) }
    }

    // The stored records in the given order — a manual order is stored as
    // ids, never as the records the screen held: those may carry a status
    // older than the one a refresh has written meanwhile. Records the ids
    // don't name keep their relative order after the named ones.
    fun reordered(stored: List<MonitoredElevator>, ids: List<String>): List<MonitoredElevator> {
        val position = ids.withIndex().associate { (index, id) -> id to index }
        return stored.sortedBy { position[it.id] ?: Int.MAX_VALUE }
    }

    // Undo of a removal: the favorite goes back where it stood, with its
    // add time, so "Zuletzt hinzugefügt" and a manual order look as before.
    // (In BROKEN_FIRST the store re-sorts afterwards anyway.) Clamped, since
    // the list may have shrunk meanwhile; a no-op when it is back already.
    fun restored(favorites: List<MonitoredElevator>, elevator: MonitoredElevator, index: Int): List<MonitoredElevator> {
        if (favorites.any { it.id == elevator.id }) return favorites
        val result = favorites.toMutableList()
        result.add(index.coerceIn(0, favorites.size), elevator)
        return result
    }

    // Rewrites favorites whose identity changed — a seed-id favorite resolved
    // to its live record through the inventory-number bridge adopts the live
    // (numeric) id on refresh. Only the listed favorites are touched, so a
    // toggle that raced the refresh survives. Deduplicated: the same elevator
    // favorited once via its seed id and once via its live id collapses into
    // one entry when the migration unifies the ids.
    fun migrated(
        favorites: List<MonitoredElevator>,
        replacements: Map<String, MonitoredElevator>,
    ): List<MonitoredElevator> {
        if (replacements.isEmpty()) return favorites
        val seen = mutableSetOf<String>()
        return favorites.map { replacements[it.id] ?: it }.filter { seen.add(it.id) }
    }
}
