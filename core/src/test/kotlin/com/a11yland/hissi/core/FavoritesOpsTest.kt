package com.a11yland.hissi.core

import kotlin.test.Test
import kotlin.test.assertContentEquals

// The pure counterpart of the iOS FavoritesStore.migrateIds test (the
// UserDefaults-bound cleanup suites are iOS-only).
class FavoritesOpsTest {
    private fun favorite(id: String) = MonitoredElevator(
        id = id, stationId = "1", elevatorId = id,
        stationName = "S Teststadt", elevatorDescription = "Aufzug",
        isWorking = null,
    )

    // The id migration after a bridged refresh rewrites only the listed
    // favorites — a favorite added while the refresh ran survives, and the
    // same elevator favorited under both its seed and live id collapses.
    @Test
    fun migrateIdsRewritesOnlyTheListedFavorites() {
        val favorites = listOf(favorite("fasta-42"), favorite("6225"), favorite("456"))
        val live = MonitoredElevator(
            id = "456", stationId = "900000001", elevatorId = "456",
            stationName = "S Teststadt", elevatorDescription = "Aufzug",
            isWorking = true,
        )
        val migrated = FavoritesOps.migrated(favorites, mapOf("fasta-42" to live))
        assertContentEquals(listOf("456", "6225"), migrated.map { it.id })
        assertContentEquals(
            listOf("456", "6225"),
            FavoritesOps.migrated(migrated, emptyMap()).map { it.id },
        )
    }

    @Test
    fun removeFilters() {
        val favorites = listOf(favorite("101"))
        assertContentEquals(emptyList(), FavoritesOps.removed(favorites, "101").map { it.id })
    }

    // Undo puts the favorite back where it stood — clamped when the list
    // shrank meanwhile, and never twice.
    @Test
    fun restoreReinsertsAtTheFormerPosition() {
        val favorites = listOf(favorite("1"), favorite("3"))
        assertContentEquals(listOf("1", "2", "3"), FavoritesOps.restored(favorites, favorite("2"), 1).map { it.id })
        assertContentEquals(listOf("1", "3", "2"), FavoritesOps.restored(favorites, favorite("2"), 9).map { it.id })
        assertContentEquals(listOf("2"), FavoritesOps.restored(emptyList(), favorite("2"), 3).map { it.id })
        assertContentEquals(listOf("1", "3"), FavoritesOps.restored(favorites, favorite("3"), 0).map { it.id })
    }

    // The race: a refresh reads [a, b, c], the user moves c to the top
    // while it runs, then the result (old order, new statuses) lands. The
    // move must survive and the statuses must be the fresh ones.
    @Test
    fun refreshLandingAfterAMoveKeepsTheMovedOrder() {
        val read = listOf(favorite("a"), favorite("b"), favorite("c"))
        val moved = FavoritesOrdering.moved(read, 2, 0)
        val result = read.map { it.copy(isWorking = false) }
        val merged = FavoritesOps.mergedRefresh(moved, result)
        assertContentEquals(listOf("c", "a", "b"), merged.map { it.id })
        assertContentEquals(listOf(false, false, false), merged.map { it.isWorking })
    }

    // Removed while the refresh ran: stays removed. Added or restored
    // meanwhile (not in the result): stays, with its own status.
    @Test
    fun refreshKeepsTheMembershipOnScreen() {
        val result = listOf(favorite("a").copy(isWorking = true), favorite("b").copy(isWorking = true))
        val onScreen = listOf(favorite("new"), favorite("a"))
        val merged = FavoritesOps.mergedRefresh(onScreen, result)
        assertContentEquals(listOf("new", "a"), merged.map { it.id })
        assertContentEquals(listOf(null, true), merged.map { it.isWorking })
    }

    // A seed id the refresh rewrote to the live id is matched through the
    // migration, and a duplicate it creates collapses.
    @Test
    fun refreshFollowsMigratedIds() {
        val result = listOf(favorite("456").copy(isWorking = true))
        val merged = FavoritesOps.mergedRefresh(
            listOf(favorite("fasta-42"), favorite("456")),
            result,
            mapOf("fasta-42" to "456"),
        )
        assertContentEquals(listOf("456"), merged.map { it.id })
        assertContentEquals(listOf(true), merged.map { it.isWorking })
    }

    // A manual order is stored by id: the stored records (fresh statuses)
    // win over the screen's copies.
    @Test
    fun reorderedTakesOnlyTheOrder() {
        val stored = listOf(favorite("a").copy(isWorking = false), favorite("b"), favorite("c"))
        val reordered = FavoritesOps.reordered(stored, listOf("c", "a"))
        assertContentEquals(listOf("c", "a", "b"), reordered.map { it.id })
        assertContentEquals(listOf(null, false, null), reordered.map { it.isWorking })
    }
}
