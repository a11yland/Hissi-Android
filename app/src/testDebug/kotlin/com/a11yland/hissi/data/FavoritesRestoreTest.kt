package com.a11yland.hissi.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.a11yland.hissi.core.MonitoredElevator
import java.io.File
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

// Favorites that came from a backup or another device (FR4a): the file holds
// the statuses of the day it was saved. They are dropped before anything
// reads the list; favorites this installation wrote keep theirs.
@RunWith(AndroidJUnit4::class)
class FavoritesRestoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val marker = File(context.noBackupFilesDir, FAVORITES_LOCAL_MARKER)

    private val checked = MonitoredElevator(
        id = "1",
        stationId = "s",
        elevatorId = "1",
        stationName = "S+U Pankow",
        elevatorDescription = "Aufzug zum Bahnsteig",
        isWorking = true,
        lastCheckedEpochMillis = 1_800_000_000_000L,
        lastUpdatedEpochMillis = 1_800_000_000_000L,
        statusSinceEpochMillis = 1_799_000_000_000L,
        stateExplanation = "Wartung",
        addedAtEpochMillis = 1_700_000_000_000L,
    )

    @Test
    fun restoredFavoritesLoseTheirStatusAndKeepTheRest() = runTest {
        FavoritesRepository(context).replaceAll(listOf(checked))
        // What a restore leaves: the favorites file without the marker, read
        // by a new process.
        marker.delete()

        val restored = FavoritesRepository(context).load().single()

        assertNull(restored.isWorking)
        assertNull(restored.lastCheckedEpochMillis)
        assertNull(restored.lastUpdatedEpochMillis)
        assertNull(restored.statusSinceEpochMillis)
        assertNull(restored.stateExplanation)
        assertEquals(checked.withoutStatus, restored)
        assertEquals("S+U Pankow", restored.stationName)
        assertEquals(1_700_000_000_000L, restored.addedAtEpochMillis)
        assertTrue(marker.exists())
    }

    @Test
    fun favoritesOfThisInstallationKeepTheirStatus() = runTest {
        FavoritesRepository(context).replaceAll(listOf(checked))

        assertEquals(checked, FavoritesRepository(context).load().single())
    }
}
