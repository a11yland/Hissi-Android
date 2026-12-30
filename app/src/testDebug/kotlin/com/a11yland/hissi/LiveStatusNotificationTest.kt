package com.a11yland.hissi

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import androidx.core.app.NotificationCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.a11yland.hissi.alerts.LiveStatusNotifications
import com.a11yland.hissi.alerts.liveStatusCheckLine
import com.a11yland.hissi.alerts.liveStatusText
import com.a11yland.hissi.alerts.liveStatusTitle
import com.a11yland.hissi.core.LiveStatusMode
import com.a11yland.hissi.core.LiveStatusPhase
import com.a11yland.hissi.core.LiveStatusSession
import com.a11yland.hissi.core.LiveStatusState
import com.a11yland.hissi.core.MonitoredElevator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

// What the live status says (FR21, FR21b): the check time always, the
// out-of-date marker once a check is overdue, and a notification that stays
// and can be stopped.
@RunWith(AndroidJUnit4::class)
@Config(qualifiers = "de")
class LiveStatusNotificationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val start = 1_800_000_000_000L
    private val time = { millis: Long -> if (millis == start) "14:32" else "16:32" }

    private fun elevator(id: String, isWorking: Boolean?) = MonitoredElevator(
        id = id,
        stationId = "s-$id",
        elevatorId = id,
        stationName = "Station $id",
        elevatorDescription = "Aufzug $id",
        isWorking = isWorking,
        lastCheckedEpochMillis = start,
    )

    private val session = LiveStatusSession(LiveStatusMode.TRIP, start)
    private val state = LiveStatusState.of(listOf(elevator("a", false), elevator("b", null), elevator("c", true)))

    @Test
    fun theTextNamesTheAffectedFavoritesTheCheckTimeAndTheEnd() {
        val text = liveStatusText(context.resources, session, state, LiveStatusPhase.LIVE, time)
        assertEquals(
            listOf(
                "Station a, Aufzug a: Außer Betrieb",
                "Station b, Aufzug b: Status unbekannt",
                "Stand 14:32",
                "Endet um 16:32",
            ),
            text.lines(),
        )
    }

    @Test
    fun anOverdueCheckIsMarkedAsPossiblyOutOfDate() {
        assertEquals(
            "Stand 14:32, möglicherweise veraltet",
            liveStatusCheckLine(context.resources, state, LiveStatusPhase.OUTDATED, time),
        )
    }

    // The title is all a status bar chip or a lock screen may show: an old
    // "Alle in Betrieb" must not stand there without the marker.
    @Test
    fun anOverdueCheckMarksTheTitleToo() {
        val allWorking = LiveStatusState.of(listOf(elevator("a", true), elevator("b", true)))
        assertEquals(
            "Alle in Betrieb",
            liveStatusTitle(context.resources, allWorking.summary, LiveStatusPhase.LIVE),
        )
        assertEquals(
            "Möglicherweise veraltet: Alle in Betrieb",
            liveStatusTitle(context.resources, allWorking.summary, LiveStatusPhase.OUTDATED),
        )

        LiveStatusNotifications.post(context, session, allWorking, LiveStatusPhase.OUTDATED, nowEpochMillis = start)
        val manager = context.getSystemService(NotificationManager::class.java)
        val notification = shadowOf(manager).getNotification(LiveStatusNotifications.NOTIFICATION_ID)
        assertEquals(
            "Möglicherweise veraltet: Alle in Betrieb",
            notification.extras.getString(NotificationCompat.EXTRA_TITLE),
        )
    }

    @Test
    fun aStatusThatWasNeverCheckedSaysSo() {
        val never = LiveStatusState.of(listOf(elevator("a", null).copy(lastCheckedEpochMillis = null)))
        assertEquals(
            "Stand unbekannt, möglicherweise veraltet",
            liveStatusCheckLine(context.resources, never, LiveStatusPhase.OUTDATED, time),
        )
    }

    @Test
    fun theNotificationStaysCanBeStoppedAndEndsByItself() {
        LiveStatusNotifications.post(context, session, state, LiveStatusPhase.LIVE, nowEpochMillis = start)

        val manager = context.getSystemService(NotificationManager::class.java)
        val notification = shadowOf(manager).getNotification(LiveStatusNotifications.NOTIFICATION_ID)
        assertNotNull(notification)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals("1 außer Betrieb", notification.extras.getString(NotificationCompat.EXTRA_TITLE))
        assertEquals("Beenden", notification.actions.single().title.toString())
        assertEquals(session.endsAtEpochMillis!! - start, notification.timeoutAfter)
    }

    @Test
    fun thePermanentOneHasNoTimeoutAndSaysHowItEnds() {
        val permanent = LiveStatusSession(LiveStatusMode.PERMANENT, start)
        LiveStatusNotifications.post(context, permanent, state, LiveStatusPhase.LIVE, nowEpochMillis = start)

        val manager = context.getSystemService(NotificationManager::class.java)
        val notification = shadowOf(manager).getNotification(LiveStatusNotifications.NOTIFICATION_ID)
        assertEquals(0L, notification.timeoutAfter)
        assertTrue(notification.flags and Notification.FLAG_ONGOING_EVENT != 0)
        assertEquals("Beenden", notification.actions.single().title.toString())
        assertEquals(
            "Bleibt, bis du ihn beendest",
            liveStatusText(context.resources, permanent, state, LiveStatusPhase.LIVE, time).lines().last(),
        )
    }
}
