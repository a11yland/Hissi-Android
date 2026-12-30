package com.a11yland.hissi.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.text.format.DateFormat
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.a11yland.hissi.R
import com.a11yland.hissi.alerts.liveStatusEndLine
import com.a11yland.hissi.core.LiveStatusMode
import com.a11yland.hissi.core.LiveStatusSession
import java.util.Date

// The live status card behind the bell (FR21, FR28), the first of the two: it
// is started again and again, the switch below is set once. Two ways to
// start: for the next two hours, or for good. The card stays after a start so
// the switch to "läuft" is seen, not guessed.
//
// The live status is a notification, so a start asks for the notification
// permission (from the tap, never on its own) and the card says so where it
// is missing (FR29).
@Composable
fun LiveStatusSection(
    session: LiveStatusSession?,
    onStart: (LiveStatusMode) -> Unit,
    onStop: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    var notificationsAllowed by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    // The mode a start is waiting with while the permission dialog is up.
    var pendingMode by remember { mutableStateOf<LiveStatusMode?>(null) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsAllowed = granted
        // Without the permission there is nothing to show: no start.
        if (granted) pendingMode?.let(onStart)
        pendingMode = null
    }
    LifecycleResumeEffect(Unit) {
        notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        onPauseOrDispose { }
    }

    // Starting and stopping remove the button that has the focus; hand it to
    // the one that takes its place instead of leaving a screen reader or
    // keyboard user nowhere.
    val startFocus = remember { FocusRequester() }
    val stopFocus = remember { FocusRequester() }
    var movesFocus by remember { mutableStateOf(false) }
    val screenReaderOn = remember(context) {
        context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
    }
    val inputModeManager = LocalInputModeManager.current
    val running = session != null
    LaunchedEffect(running) {
        if (!movesFocus) return@LaunchedEffect
        movesFocus = false
        if (screenReaderOn || inputModeManager.inputMode == InputMode.Keyboard) {
            withFrameNanos { }
            runCatching { (if (running) stopFocus else startFocus).requestFocus() }
        }
    }

    val start = { mode: LiveStatusMode ->
        movesFocus = true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !notificationsAllowed) {
            pendingMode = mode
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else if (notificationsAllowed) {
            onStart(mode)
        }
    }

    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(R.string.live_status_title),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.semantics { heading() },
        )
        // One live region for both states, so the change is announced where
        // the focus does not move (touch without a screen reader aside).
        if (session != null) {
            val timeFormat = remember(context) { DateFormat.getTimeFormat(context) }
            Text(
                stringResource(
                    R.string.live_status_running,
                    liveStatusEndLine(resources, session) { timeFormat.format(Date(it)) },
                ),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
            OutlinedButton(
                onClick = {
                    movesFocus = true
                    onStop()
                },
                modifier = Modifier.focusRequester(stopFocus),
            ) {
                Text(stringResource(R.string.live_status_stop))
            }
        } else {
            StartButtons(startFocus, start)
        }
        Text(
            stringResource(R.string.live_status_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        if (!notificationsAllowed) {
            SettingsHint(
                text = stringResource(R.string.live_status_denied),
                stringResource(R.string.nearby_open_settings) to { openNotificationSettings(context) },
            )
        }
    }
}

// Side by side, equally wide and tall; the labels may take two lines. Where half
// the width does not hold the longest word (large font, narrow window), the
// buttons go below each other instead of breaking a word.
@Composable
private fun StartButtons(startFocus: FocusRequester, onStart: (LiveStatusMode) -> Unit) {
    val padding = PaddingValues(horizontal = BUTTON_PADDING, vertical = 8.dp)
    val trip = @Composable { modifier: Modifier ->
        Button(
            onClick = { onStart(LiveStatusMode.TRIP) },
            contentPadding = padding,
            modifier = modifier.focusRequester(startFocus),
        ) {
            // Read without the card's title, so the name says what starts;
            // "2h" is for the eye only.
            val spoken = stringResource(R.string.live_status_start_trip_spoken)
            Text(
                stringResource(R.string.live_status_start_trip),
                textAlign = TextAlign.Center,
                modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
            )
        }
    }
    val permanent = @Composable { modifier: Modifier ->
        OutlinedButton(
            onClick = { onStart(LiveStatusMode.PERMANENT) },
            contentPadding = padding,
            modifier = modifier,
        ) {
            val spoken = stringResource(R.string.live_status_start_permanent_spoken)
            Text(
                stringResource(R.string.live_status_start_permanent),
                textAlign = TextAlign.Center,
                modifier = Modifier.clearAndSetSemantics { contentDescription = spoken },
            )
        }
    }
    val words = listOf(R.string.live_status_start_trip, R.string.live_status_start_permanent)
        .flatMap { stringResource(it).split(' ') }
    val measurer = rememberTextMeasurer()
    // The style Material gives button labels.
    val style = MaterialTheme.typography.labelLarge
    val longestWord = with(LocalDensity.current) {
        words.maxOf { measurer.measure(it, style, softWrap = false).size.width }.toDp()
    }
    BoxWithConstraints {
        val labelWidth = (maxWidth - BUTTON_GAP) / 2 - BUTTON_PADDING * 2
        if (longestWord > labelWidth) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                trip(Modifier.fillMaxWidth())
                permanent(Modifier.fillMaxWidth())
            }
        } else {
            Row(
                horizontalArrangement = Arrangement.spacedBy(BUTTON_GAP),
                modifier = Modifier.height(IntrinsicSize.Min),
            ) {
                trip(Modifier.weight(1f).fillMaxHeight())
                permanent(Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

private val BUTTON_PADDING = 12.dp
private val BUTTON_GAP = 8.dp

internal fun openNotificationSettings(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
        )
    }
}
