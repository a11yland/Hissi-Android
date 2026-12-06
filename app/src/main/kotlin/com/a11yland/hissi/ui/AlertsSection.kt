package com.a11yland.hissi.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.a11yland.hissi.R
import com.a11yland.hissi.alerts.lastForceStop
import com.a11yland.hissi.core.OemFamily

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
// dismisses it — and comes back when the app was force-stopped since, the
// sign that the setting is still missing. It opens App info, the one stable
// way in (the vendors' own settings components change between versions).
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
    var oemHintDismissedAt by remember {
        mutableStateOf(uiPrefs(context).getLong(OEM_HINT_DISMISSED_AT, 0L))
    }
    // Fixed for the life of the process: a force-stop ends it.
    val lastForceStop = remember { lastForceStop(context) }
    val stoppedSinceDismissal = oemHintDismissedAt != 0L && lastForceStop > oemHintDismissedAt
    val showOemHint = enabled && notificationsAllowed && oemFamily != null &&
        (oemHintDismissedAt == 0L || stoppedSinceDismissal)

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

        if (enabled && !notificationsAllowed) {
            SettingsHint(
                text = stringResource(R.string.alerts_denied),
                action = stringResource(R.string.nearby_open_settings),
            ) {
                context.startActivity(
                    Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                )
            }
        }

        if (showOemHint && oemFamily != null) {
            val hint = stringResource(oemFamily.hint)
            SettingsHint(
                text = if (stoppedSinceDismissal) {
                    stringResource(R.string.alerts_oem_stopped) + " " + hint
                } else {
                    hint
                },
                action = stringResource(R.string.alerts_oem_open),
                dismiss = stringResource(R.string.alerts_oem_done),
                onDismiss = {
                    val now = System.currentTimeMillis()
                    uiPrefs(context).edit().putLong(OEM_HINT_DISMISSED_AT, now).apply()
                    oemHintDismissedAt = now
                },
            ) {
                runCatching {
                    context.startActivity(
                        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                            .setData(Uri.fromParts("package", context.packageName, null)),
                    )
                }
            }
        }

        // One hint at a time. On Xiaomi the OEM hint already covers the
        // battery saver, which App info lists next to Autostart.
        if (enabled && notificationsAllowed && !showOemHint &&
            oemFamily != OemFamily.XIAOMI && !exemptFromBatteryOptimization
        ) {
            SettingsHint(
                text = stringResource(R.string.alerts_battery_hint),
                action = stringResource(R.string.alerts_battery_open),
            ) {
                // The policy-safe list, not the direct exemption dialog —
                // that one is gated to app categories Hissi is not in.
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
            }
        }
    }
}

// The action is a text button: Button role and a 48 dp target, where bare
// clickable text was about 20 dp tall and roleless.
@Composable
private fun SettingsHint(
    text: String,
    action: String,
    dismiss: String? = null,
    onDismiss: () -> Unit = {},
    onOpen: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        // Both are text buttons, so "Erledigt" has the same role and 48 dp
        // target as the action next to it.
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onOpen) {
                Text(action, style = MaterialTheme.typography.labelLarge)
            }
            if (dismiss != null) {
                TextButton(onClick = onDismiss) {
                    Text(dismiss, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

private const val OEM_HINT_DISMISSED_AT = "oemHintDismissedAt"

private fun uiPrefs(context: Context) =
    context.getSharedPreferences("alerts-ui", Context.MODE_PRIVATE)

private val OemFamily.hint: Int
    get() = when (this) {
        OemFamily.XIAOMI -> R.string.alerts_oem_hint_xiaomi
        OemFamily.HUAWEI -> R.string.alerts_oem_hint_huawei
        OemFamily.OPPO -> R.string.alerts_oem_hint_oppo
        OemFamily.VIVO -> R.string.alerts_oem_hint_vivo
        OemFamily.TRANSSION -> R.string.alerts_oem_hint_transsion
    }

private fun isExemptFromBatteryOptimization(context: Context): Boolean {
    val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
        ?: return true
    return powerManager.isIgnoringBatteryOptimizations(context.packageName)
}
