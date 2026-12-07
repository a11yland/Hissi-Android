package com.a11yland.hissi.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.edit
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.a11yland.hissi.R
import com.a11yland.hissi.core.AlertsHint
import com.a11yland.hissi.core.OemFamily
import kotlinx.coroutines.launch

// The disruption-alerts opt-in — the Android counterpart of the iOS live
// status, and like it behind the bell in the favorites app bar (AlertsSheet
// in ContentScreen) rather than a row above the list. The system permission dialog
// fires only from the toggle (in-context, mirroring the location rule), never
// from launching the app.
//
// The toggle records the user's intent and enables even when the notification
// permission is missing: the worker keeps evaluating, the hint below guides
// to the settings, and a grant made there makes alerts arrive without
// flipping anything again. Battery optimization is the main reliability risk
// for a 30-minute cadence (OEM killers), so an enabled toggle points at the
// exemption while it is not given.
//
// Devices of an OemFamily get a hint of their own first: their autostart and
// battery managers sit on top of the AOSP exemption and drop the WorkManager
// jobs. Those switches are not readable, so the hint shows until the user
// hides it. The steps differ by vendor and version, so they live in the guide
// on hissi.app, where they can be corrected without a release; the hint links
// to the family's section and opens App info, the one stable way into the
// settings (the vendors' own components change between versions). Which hint
// shows is AlertsHint's decision.
@Composable
fun AlertsSection(enabled: Boolean, onSetEnabled: (Boolean) -> Unit) {
    val context = LocalContext.current
    var notificationsAllowed by remember {
        mutableStateOf(NotificationManagerCompat.from(context).areNotificationsEnabled())
    }
    var exemptFromBatteryOptimization by remember {
        mutableStateOf(isExemptFromBatteryOptimization(context))
    }
    val oemFamily = remember { OemFamily.of(Build.MANUFACTURER) }
    // SharedPreferences rather than the alerts DataStore: read synchronously,
    // so the hint does not flash in before an asynchronous load says it is
    // hidden.
    var oemHintHiddenAt by remember {
        mutableLongStateOf(uiPrefs(context).getLong(OEM_HINT_HIDDEN_AT, 0L))
    }
    val installedAt = remember { installedAt(context) }
    val hint = AlertsHint.of(
        enabled = enabled,
        notificationsAllowed = notificationsAllowed,
        oemFamily = oemFamily,
        oemHintHiddenAt = oemHintHiddenAt,
        installedAt = installedAt,
        exemptFromBatteryOptimization = exemptFromBatteryOptimization,
    )

    // Hiding the hint removes the button that has the focus; hand it to the
    // toggle instead of leaving a screen reader or keyboard user nowhere.
    val toggleFocus = remember { FocusRequester() }
    val scope = rememberCoroutineScope()
    val uriHandler = LocalUriHandler.current
    val screenReaderOn = remember(context) {
        context.getSystemService(AccessibilityManager::class.java)?.isTouchExplorationEnabled == true
    }
    val inputModeManager = LocalInputModeManager.current

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        notificationsAllowed = granted
        onSetEnabled(true)
    }

    // Both states are system settings the user may change over in Settings —
    // reflect them on return, not on the next visit.
    LifecycleResumeEffect(Unit) {
        notificationsAllowed = NotificationManagerCompat.from(context).areNotificationsEnabled()
        exemptFromBatteryOptimization = isExemptFromBatteryOptimization(context)
        onPauseOrDispose { }
    }

    Column(
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val onToggle = { wanted: Boolean ->
            if (wanted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                !notificationsAllowed
            ) {
                // onSetEnabled follows in the launcher callback — the
                // dialog's answer refines the hint, not the intent.
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                onSetEnabled(wanted)
            }
        }
        // The whole row is the switch: one element with the title and hint as
        // its name ("Störungsalarme, …, Ein, Schalter") and one big target,
        // instead of a bare switch next to a text TalkBack reads separately.
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .focusRequester(toggleFocus)
                .toggleable(value = enabled, role = Role.Switch, onValueChange = onToggle),
        ) {
            Icon(
                Icons.Filled.NotificationsActive,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
            Column(
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.weight(1f),
            ) {
                Text(
                    stringResource(R.string.alerts_title),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    stringResource(R.string.alerts_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = enabled, onCheckedChange = null)
        }

        when (hint) {
            AlertsHint.NONE -> Unit

            AlertsHint.NOTIFICATIONS -> SettingsHint(
                text = stringResource(R.string.alerts_denied),
                stringResource(R.string.nearby_open_settings) to {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                    )
                },
            )

            AlertsHint.OEM_AUTOSTART -> {
                val guide = stringResource(R.string.alerts_oem_guide_url, oemFamily?.anchor.orEmpty())
                SettingsHint(
                    text = stringResource(R.string.alerts_oem_hint),
                    stringResource(R.string.alerts_oem_guide) to {
                        runCatching { uriHandler.openUri(guide) }
                        Unit
                    },
                    stringResource(R.string.alerts_oem_open) to {
                        runCatching {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                                    .setData(Uri.fromParts("package", context.packageName, null)),
                            )
                        }
                        Unit
                    },
                    stringResource(R.string.alerts_oem_hide) to {
                        val now = System.currentTimeMillis()
                        uiPrefs(context).edit { putLong(OEM_HINT_HIDDEN_AT, now) }
                        oemHintHiddenAt = now
                        if (screenReaderOn || inputModeManager.inputMode == InputMode.Keyboard) {
                            scope.launch {
                                withFrameNanos { }
                                runCatching { toggleFocus.requestFocus() }
                            }
                        }
                    },
                )
            }

            AlertsHint.BATTERY -> SettingsHint(
                text = stringResource(R.string.alerts_battery_hint),
                stringResource(R.string.alerts_battery_open) to {
                    // The policy-safe list, not the direct exemption dialog —
                    // that one is gated to app categories Hissi is not in.
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                    Unit
                },
            )
        }
    }
}

// The actions are text buttons: Button role and a 48 dp target, where bare
// clickable text was about 20 dp tall and roleless. They wrap, so a large
// font moves a button to the next line instead of squeezing it.
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsHint(text: String, vararg actions: Pair<String, () -> Unit>) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for ((label, onClick) in actions) {
                TextButton(onClick = onClick) {
                    Text(label, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

private const val OEM_HINT_HIDDEN_AT = "oemHintHiddenAt"

private fun uiPrefs(context: Context) =
    context.getSharedPreferences("alerts-ui", Context.MODE_PRIVATE)

private fun installedAt(context: Context): Long =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime }
        .getOrDefault(0L)

private fun isExemptFromBatteryOptimization(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        ?: return true
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}
