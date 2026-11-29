package pl.batterylens.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import pl.batterylens.R
import pl.batterylens.data.Sample
import pl.batterylens.data.totals
import pl.batterylens.domain.*
import pl.batterylens.lens
import pl.batterylens.monitor.appName
import pl.batterylens.monitor.usualNightRates
import pl.batterylens.ui.LensModel
import pl.batterylens.ui.components.*
import pl.batterylens.ui.theme.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val pl = Locale.forLanguageTag("pl")

/** Raporty: ostatnia noc, dziś na tle wczoraj, ostatnie 7 dni. Najważniejsze wnioski na górze. */
@Composable
fun ReportsTab(vm: LensModel, full: Boolean) {
    val c = LocalContext.current
    val last by vm.latest.collectAsState(null)
    val samples by produceState<List<Sample>?>(null, last?.time?.div(600_000)) {
        value = vm.dao.history(System.currentTimeMillis() - 9 * 86_400_000L)
    }
    val profile by produceState<Profile?>(null) { value = vm.profiles.get(vm.profiles.active()) }
    val data = samples; val p = profile
    if (data == null || p == null) { LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = Spacing.xl)); return }
    if (data.size < 2) {
        Text(stringResource(R.string.rp_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = Spacing.xl)); return
    }
    val now = remember(data) { System.currentTimeMillis() }
    val b = LensTheme.battery

    // Ostatnia noc.
    val nightW = remember(now, p) { lastNight(now, p.nightStart, p.nightEnd) }
    val night = remember(data, nightW) { nightReport(data, nightW, usualNightRates(data, nightW.end, p.nightStart, p.nightEnd)) }
    val wakers by produceState(emptyList<Pair<String, Long>>(), nightW, full) {
        if (full) value = runCatching {
            totals(c.lens.db.counters().read(nightW.start - 3_600_000), p.nightStart, p.nightEnd)
                .map { c.appName(it.label) to it.night.values.sum() }.filter { it.second >= 60_000 }.sortedByDescending { it.second }.take(3)
        }.getOrDefault(emptyList())
    }
    SectionHeader(stringResource(R.string.rp_night))
    GroupCard {
        Column(Modifier.padding(Spacing.lg)) {
            if (night == null) Text(stringResource(R.string.rp_night_none), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            else if (night.charged) Text(stringResource(R.string.nr_title_charged), style = MaterialTheme.typography.titleMedium)
            else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("−${night.dropPct}", style = NumberStyle.stat)
                    Text("%", style = NumberStyle.unit, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = Spacing.xxs, bottom = Spacing.xxs))
                    Spacer(Modifier.width(Spacing.md))
                    Text(stringResource(R.string.rp_night_detail, fmt(night.hours, 1), fmt(night.pctPerHour, 1)),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(Spacing.sm))
                when (night.comparison) {
                    -1 -> Badge(stringResource(R.string.rp_better), b.good)
                    1 -> Badge(stringResource(R.string.rp_worse), b.high)
                    0 -> Badge(stringResource(R.string.rp_usual), MaterialTheme.colorScheme.secondary)
                    else -> Text(stringResource(R.string.nr_no_history).replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (wakers.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.md))
                Text(stringResource(R.string.rp_wakers), style = MaterialTheme.typography.labelLarge)
                wakers.forEach { (name, ms) ->
                    Row(Modifier.fillMaxWidth().padding(top = Spacing.xs)) {
                        Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f), maxLines = 1)
                        Text(formatMs(ms), style = NumberStyle.inline)
                    }
                }
            }
        }
    }

    // Dziś na tle wczoraj.
    val days = remember(now) { dayWindows(now, 8) }
    val stats = remember(data, days) { days.map { periodStats(data, it) } }
    val today = stats.last(); val yesterday = stats[stats.size - 2]
    SectionHeader(stringResource(R.string.rp_today))
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        StatCard(stringResource(R.string.rp_used), "${today.dischargePct}", "%", Modifier.weight(1f), accent = b.moderate,
            supporting = if (yesterday.covered) stringResource(R.string.rp_yesterday, yesterday.dischargePct) else null)
        StatCard(stringResource(R.string.an_screen_time), duration(today.screenMs / 60_000), "", Modifier.weight(1f),
            supporting = if (yesterday.covered) stringResource(R.string.rp_yesterday_text, duration(yesterday.screenMs / 60_000)) else null)
    }
    today.topApp?.let { pkg ->
        Spacer(Modifier.height(Spacing.md))
        GroupCard { InfoRow(R.drawable.ic_smartphone, stringResource(R.string.rp_top_today), appLabel(c, pkg)) }
    }

    // Ostatnie 7 dni.
    val week = stats.takeLast(7)
    SectionHeader(stringResource(R.string.rp_week))
    GroupCard {
        Column(Modifier.padding(Spacing.lg)) {
            val labels = week.map { Instant.ofEpochMilli(it.window.start).atZone(ZoneId.systemDefault()).dayOfWeek.getDisplayName(TextStyle.SHORT, pl) }
            BarChart(week.map { s -> s.dischargePct.toDouble().takeIf { s.covered || it > 0 } }, labels, { "${it.toInt()}%" },
                stringResource(R.string.rp_week_desc), color = b.moderate)
            val covered = week.filter { it.covered }
            if (covered.size >= 2) {
                Spacer(Modifier.height(Spacing.md))
                val best = covered.minBy { it.dischargePct }; val worst = covered.maxBy { it.dischargePct }
                val day = DateTimeFormatter.ofPattern("EEEE", pl)
                InfoRow(null, stringResource(R.string.rp_avg_day), "${covered.map { it.dischargePct }.average().toInt()}%")
                InfoRow(null, stringResource(R.string.rp_avg_screen), duration(covered.map { it.screenMs }.average().toLong() / 60_000))
                InfoRow(null, stringResource(R.string.rp_best), Instant.ofEpochMilli(best.window.start).atZone(ZoneId.systemDefault()).format(day) + " · ${best.dischargePct}%")
                InfoRow(null, stringResource(R.string.rp_worst), Instant.ofEpochMilli(worst.window.start).atZone(ZoneId.systemDefault()).format(day) + " · ${worst.dischargePct}%")
            } else Text(stringResource(R.string.rp_week_few), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.md))
        }
    }
}
