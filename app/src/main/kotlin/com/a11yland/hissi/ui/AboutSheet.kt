package com.a11yland.hissi.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import androidx.core.net.toUri
import com.a11yland.hissi.R
import com.a11yland.hissi.core.FeedbackLinks

// What the data attribution points to — one place for the URLs. The
// elevators come from accessibility.cloud; the station names and locations
// in the bundled seed from DELFI e.V. (via gtfs.de, CC BY 4.0) and the VBB
// (CC BY), whose licenses require naming them (iOS: AttributionLinks).
object AttributionLinks {
    const val ACCESSIBILITY_CLOUD = "https://transit.accessibility.cloud"
    const val SOZIALHELDEN = "https://sozialhelden.de"
    const val GTFS_DE = "https://gtfs.de"
    const val VBB = "https://www.vbb.de"
    const val CC_BY_4 = "https://creativecommons.org/licenses/by/4.0/"
}

// "Über Hissi", behind the app bar logo — the Android counterpart of the iOS
// AboutSheet, a reference screen in sections: header (icon, name, tagline),
// the feature rows the welcome sheet draws from, the data attribution
// (required by accessibility.cloud's terms and the station data's CC BY
// licenses, see AttributionFooter) as link
// rows, a privacy note and the version; the feedback rows (report a
// barrier, support) follow the features, as on iOS.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val packageInfo = remember { context.packageManager.getPackageInfo(context.packageName, 0) }
    val versionCode = PackageInfoCompat.getLongVersionCode(packageInfo)
    val version = "${packageInfo.versionName} ($versionCode)"
    // "Barriere melden" (Hissi#10): the issue form of the shared tracker in
    // the app's language, which sets the `a11y` label for every reporter
    // (maintainers add `Android`), with app, device and system prefilled
    // (FeedbackLinks in :core). The support page carries the e-mail address
    // for people without a GitHub account (ACCESSIBILITY.md, Reporting
    // process).
    val reportLanguage = stringResource(R.string.feedback_form_language)
    val reportUrl = remember(reportLanguage) {
        FeedbackLinks.reportBarrier(
            reportLanguage,
            FeedbackLinks.appInfo(
                packageInfo.versionName,
                versionCode,
                Build.MANUFACTURER,
                Build.MODEL,
                Build.VERSION.RELEASE,
            ),
        )
    }

    // Straight to full height: the sheet is longer than the half-expanded
    // stop, which would cut the feature list mid-row. Scrollable for the
    // heights it still doesn't fit (landscape, large font).
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = { SheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            // Header: the icon left, name and tagline beside it — one TalkBack
            // element and a heading, "Hissi, Aufzugstatus für Berlin und
            // Brandenburg".
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.semantics(mergeDescendants = true) { heading() },
            ) {
                AppIcon(size = 64.dp, cornerRadius = 14.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        stringResource(R.string.about_tagline),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Section(stringResource(R.string.about_features_title)) {
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    AppFeature.all.forEach { FeatureRow(it) }
                }
            }

            // The way to report a barrier from inside the app (Hissi#10): the
            // people most affected may never find the issue tracker. The
            // visible text is the row's name, so Voice Access users can say
            // "Barriere melden". The rating comes first (FR18a): praise and an
            // overall verdict here, faults and barriers in the rows below.
            Section(stringResource(R.string.about_feedback_title)) {
                Text(
                    stringResource(R.string.about_feedback_detail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinkRow(
                    label = stringResource(R.string.about_rate),
                    onClickLabel = stringResource(R.string.link_open_play_store),
                ) { openRating(context, uriHandler) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LinkRow(stringResource(R.string.about_report_barrier)) { uriHandler.openUri(reportUrl) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                val supportUrl = stringResource(R.string.about_support_url)
                LinkRow(stringResource(R.string.about_support)) { uriHandler.openUri(supportUrl) }
            }

            Section(stringResource(R.string.about_data_title)) {
                Text(
                    stringResource(R.string.about_data_detail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinkRow("accessibility.cloud") { uriHandler.openUri(AttributionLinks.ACCESSIBILITY_CLOUD) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LinkRow("Sozialhelden e.V.") { uriHandler.openUri(AttributionLinks.SOZIALHELDEN) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Text(
                    stringResource(R.string.about_stations_detail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinkRow("gtfs.de") { uriHandler.openUri(AttributionLinks.GTFS_DE) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LinkRow("VBB") { uriHandler.openUri(AttributionLinks.VBB) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                LinkRow(stringResource(R.string.about_license_cc_by)) { uriHandler.openUri(AttributionLinks.CC_BY_4) }
            }

            Section(stringResource(R.string.about_privacy_title)) {
                Text(
                    stringResource(R.string.about_privacy_detail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics(mergeDescendants = true) {},
            ) {
                Text(stringResource(R.string.about_version_label), style = MaterialTheme.typography.bodyMedium)
                Text(
                    version,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.action_close))
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.semantics { heading() },
        )
        content()
    }
}

// "Hissi bewerten" (FR18a, iOS: FeedbackLinks.rateApp): the Play Store app,
// where the rating is written. Without an app that handles the market: link
// (no Play Store, e.g. a device without Google services) the store's web page
// opens instead.
private fun openRating(context: Context, uriHandler: UriHandler) {
    try {
        context.startActivity(Intent(Intent.ACTION_VIEW, FeedbackLinks.RATE_APP_MARKET.toUri()))
    } catch (notFound: ActivityNotFoundException) {
        uriHandler.openUri(FeedbackLinks.RATE_APP_WEB)
    }
}

// A row that opens a web page (or, for the rating, the Play Store): title
// left, an outward arrow right so the row says it leaves the app. The whole
// row is the target, at least 48 dp tall; TalkBack hears "Doppeltippen, um im
// Browser zu öffnen" (`onClickLabel`) — the arrow says it only to the eye.
@Composable
private fun LinkRow(
    label: String,
    onClickLabel: String = stringResource(R.string.link_open_browser),
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(
                onClickLabel = onClickLabel,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary,
        )
        Icon(
            Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(16.dp),
        )
    }
}

// The launcher icon as an image: adaptive icons can't be loaded through
// painterResource, so this rebuilds one from its layers — the foreground
// vector over the background colour, scaled past the adaptive safe zone so
// the mark fills the tile like it does on the home screen.
@Composable
fun AppIcon(size: Dp, cornerRadius: Dp) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(colorResource(R.color.ic_launcher_background)),
    ) {
        Image(
            painterResource(R.drawable.ic_launcher_foreground),
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .scale(1.5f),
        )
    }
}
