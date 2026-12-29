package com.a11yland.hissi.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.a11yland.hissi.core.AlertBaseline
import java.io.File
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

// The alert baseline on disk (FR21a): what a check compares against. An
// unreadable file reads as "none", which seeds silently, so a write must
// never leave half a file.
@RunWith(AndroidJUnit4::class)
class AlertsRepositoryTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val file = File(context.filesDir, "alert-baseline.json")
    private val alerts = AlertsRepository(context)

    @Before
    fun clear() {
        file.delete()
    }

    @Test
    fun noFileIsNoBaseline() = runTest {
        assertNull(alerts.baseline())
    }

    @Test
    fun aSavedBaselineIsReadBack() = runTest {
        val first = AlertBaseline(known = setOf("a", "b"), broken = setOf("a"))
        alerts.saveBaseline(first)
        assertEquals(first, alerts.baseline())

        val second = AlertBaseline(known = setOf("a", "b"), broken = emptySet())
        alerts.saveBaseline(second)
        assertEquals(second, alerts.baseline())
    }

    // The write goes through a file beside the baseline, which is moved over
    // it and so does not stay behind.
    @Test
    fun aSaveLeavesNoPendingFile() = runTest {
        alerts.saveBaseline(AlertBaseline(known = setOf("a"), broken = emptySet()))
        assertFalse(File(context.filesDir, "alert-baseline.json.tmp").exists())
    }

    // Two checks at once, as when both workers start with the network: the
    // second reads what the first saved, not the state before it.
    @Test
    fun checksRunOneAfterTheOther() = runTest {
        alerts.saveBaseline(AlertBaseline(known = setOf("a", "b"), broken = emptySet()))
        val first = async {
            alerts.withBaseline { baseline ->
                yield()
                alerts.saveBaseline(checkNotNull(baseline).copy(broken = baseline.broken + "a"))
            }
        }
        val second = async {
            alerts.withBaseline { baseline ->
                alerts.saveBaseline(checkNotNull(baseline).copy(broken = baseline.broken + "b"))
            }
        }
        first.await()
        second.await()
        assertEquals(setOf("a", "b"), alerts.baseline()?.broken)
    }

    @Test
    fun anUnreadableFileIsNoBaseline() = runTest {
        file.writeText("{\"known\":[\"a\"")
        assertNull(alerts.baseline())
    }
}
