package com.a11yland.hissi.ui

import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.isTraversalGroup
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.a11yland.hissi.R
import com.a11yland.hissi.core.DisruptionHistory
import com.a11yland.hissi.core.ServiceBreak
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter

// "Bisherige Störungen" at the end of the elevator detail (FR27,
// a11yland/Hissi#39), the Android counterpart of the iOS
// DisruptionHistorySection. The caller leaves it out while the history loads,
// offline and after a failed request; `Hidden` (unknown only) draws nothing
// here either.
//
// TalkBack: the title is a heading, the summary one element, each disruption
// one element with its full sentence. The five newest show; the rest expand
// in place behind "Alle anzeigen", which then reads "Weniger anzeigen": the
// button stays in the tree, so the focus stays on it (2.4.3). The section is
// a traversal group read last on the screen, also in landscape where it ends
// the fields column.
//
// Dates are the one exception to the app's relative times: "Ab 3. Dezember"
// says when a disruption happened, "vor 3 Wochen" would not.
@Composable
fun DisruptionHistorySection(display: DisruptionHistory.Display, modifier: Modifier = Modifier) {
    // Before the early return: the expanded state must survive a recomposition
    // that leaves the section unchanged.
    var showsAll by rememberSaveable { mutableStateOf(false) }
    if (display == DisruptionHistory.Display.Hidden) return

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                isTraversalGroup = true
                traversalIndex = READ_LAST
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HorizontalDivider()
        Text(
            stringResource(R.string.history_title),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.semantics { heading() },
        )
        when (display) {
            DisruptionHistory.Display.Hidden -> Unit
            DisruptionHistory.Display.Clear -> Text(
                stringResource(R.string.history_clear),
                style = MaterialTheme.typography.bodyMedium,
            )
            is DisruptionHistory.Display.Disruptions -> {
                val summary = display.summary
                Text(
                    pluralStringResource(
                        R.plurals.history_summary,
                        summary.count,
                        summary.count,
                        durationText(summary.total),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                )
                val shown = if (showsAll) summary.disruptions else summary.disruptions.take(INITIAL_COUNT)
                for (disruption in shown) {
                    Text(disruptionText(disruption), style = MaterialTheme.typography.bodyMedium)
                }
                if (summary.count > INITIAL_COUNT) {
                    TextButton(
                        onClick = { showsAll = !showsAll },
                        modifier = Modifier.heightIn(min = 48.dp),
                    ) {
                        Text(
                            stringResource(
                                if (showsAll) R.string.history_show_fewer else R.string.history_show_all,
                            ),
                        )
                    }
                }
            }
        }
    }
}

private const val INITIAL_COUNT = 5

// TalkBack reads the section after the map column of the landscape layout.
private const val READ_LAST = 2f

// "Ab 3. Dezember, 2 Tage 4 Stunden"; running: "Seit 24. Dezember, dauert an".
@Composable
private fun disruptionText(disruption: DisruptionHistory.Disruption): String {
    val day = dayText(disruption.start)
    val end = disruption.end ?: return stringResource(R.string.history_row_running, day)
    val duration = durationText(Duration.between(disruption.start, end))
    return stringResource(R.string.history_row_ended, day, duration)
}

// Day and month written out, no year, in the app's locale and the city's
// clock (ServiceBreak.zone), whatever the device's zone.
@Composable
private fun dayText(date: Instant): String {
    val locale = LocalConfiguration.current.locales[0]
    val pattern = DateFormat.getBestDateTimePattern(locale, "d MMMM")
    return DateTimeFormatter.ofPattern(pattern, locale).withZone(ServiceBreak.zone).format(date)
}

// "5 Stunden", "1 Tag", "2 Tage 4 Stunden": whole hours, the hours left out
// when 0 from a day on. Splits and rounding are DisruptionHistory.parts.
@Composable
private fun durationText(duration: Duration): String {
    val parts = DisruptionHistory.parts(duration)
    val hours = pluralStringResource(R.plurals.history_hours, parts.hours, parts.hours)
    if (parts.days == 0) return hours
    val days = pluralStringResource(R.plurals.history_days, parts.days, parts.days)
    return if (parts.hours == 0) days else stringResource(R.string.history_days_hours, days, hours)
}
