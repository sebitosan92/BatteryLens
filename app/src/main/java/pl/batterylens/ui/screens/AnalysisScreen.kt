package pl.batterylens.ui.screens

import pl.batterylens.domain.Kind
import pl.batterylens.domain.ChangeState
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import pl.batterylens.R
import pl.batterylens.data.*
import pl.batterylens.domain.historicalDrainMa
import pl.batterylens.lens
import pl.batterylens.ui.LensModel
import pl.batterylens.ui.components.*
import pl.batterylens.ui.theme.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private enum class Metric(val label: Int, val unit: String) {
    Level(R.string.an_level, "%"), Power(R.string.an_power, "W"), Temp(R.string.an_temp, "°C")
}
private val ranges = listOf(1 to R.string.an_24h, 7 to R.string.an_7d, 30 to R.string.an_30d)
private val plLocale = Locale.forLanguageTag("pl")
private val hourFmt = DateTimeFormatter.ofPattern("HH:mm", plLocale)
private val dayFmt = DateTimeFormatter.ofPattern("d MMM", plLocale)
private val fullFmt = DateTimeFormatter.ofPattern("d MMM, HH:mm", plLocale)
private fun Long.local() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault())

private data class ModeStat(val label: Int, val minutes: Long, val meanMw: Double?, val color: Color)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalysisScreen(vm: LensModel, full: Boolean, inset: PaddingValues) {
    val c = LocalContext.current
    var days by rememberSaveable { mutableIntStateOf(1) }
    var metric by rememberSaveable { mutableStateOf(Metric.Level) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val last by vm.latest.collectAsState(null)
    val rows by produceState<List<Sample>?>(null, days, last?.time?.div(300_000)) {
        value = vm.dao.history(System.currentTimeMillis() - days * 86_400_000L)
    }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let { u -> vm.export(u, false) } }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let { u -> vm.export(u, true) } }
    val b = LensTheme.battery

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(inset).padding(horizontal = Spacing.screen)) {
        Spacer(Modifier.height(Spacing.xxl))
        Text(stringResource(R.string.nav_analysis), style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(Spacing.lg))
        PrimaryTabRow(tab, containerColor = MaterialTheme.colorScheme.background) {
            listOf(R.string.an_tab_reports, R.string.an_tab_charts).forEachIndexed { k, t ->
                Tab(tab == k, { tab = k }, text = { Text(stringResource(t), style = MaterialTheme.typography.titleSmall) })
            }
        }
        Spacer(Modifier.height(Spacing.lg))
        if (tab == 0) ReportsTab(vm, full) else {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            ranges.forEachIndexed { i, (d, label) ->
                SegmentedButton(days == d, { days = d }, SegmentedButtonDefaults.itemShape(i, ranges.size), icon = {}) { Text(stringResource(label)) }
            }
        }
        val data = rows
        if (data == null) {
            Spacer(Modifier.height(Spacing.xl)); LinearProgressIndicator(Modifier.fillMaxWidth())
        } else if (data.isEmpty()) {
            Spacer(Modifier.height(Spacing.xl))
            Text(stringResource(R.string.ui_brak_probek_w_tym_okresie_wlacz_monitor_w_zakladce_pomiary).replace("Pomiary", "Pulpit"),
                style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val segments = remember(data) { data.zipWithNext().filter { (a, b2) -> b2.time - a.time in 1..120_000 && a.screen == b2.screen && a.charging == b2.charging } }

            // Najważniejsze wnioski na górze.
            val drain = remember(data) { historicalDrainMa(data, System.currentTimeMillis()) }
            val screenOn = remember(segments) { segments.filter { it.first.screen }.sumOf { (a, b2) -> b2.time - a.time } }
            val topApp = remember(segments) {
                segments.filter { (a, _) -> a.ma != null && !a.charging && a.foreground != null }.groupBy { it.first.foreground!! }
                    .mapValues { (_, p) -> p.sumOf { (a, b2) -> abs(a.ma!!) * (b2.time - a.time) / 3_600_000 } }.maxByOrNull { it.value }
            }
            Spacer(Modifier.height(Spacing.lg))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                StatCard(stringResource(R.string.an_screen_time), duration(screenOn / 60_000), "", Modifier.weight(1f), accent = MaterialTheme.colorScheme.primary)
                StatCard(stringResource(R.string.an_avg_drain), drain?.let { fmt(it, 0) } ?: "—", "mA", Modifier.weight(1f), accent = b.moderate,
                    supporting = stringResource(R.string.an_avg_drain_hint))
            }
            topApp?.let { (pkg, mah) ->
                Spacer(Modifier.height(Spacing.md))
                GroupCard { Row(Modifier.padding(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
                    AppIcon(pkg)
                    Spacer(Modifier.width(Spacing.lg))
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.an_top_app), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(appLabel(c, pkg), style = MaterialTheme.typography.titleMedium)
                    }
                    Text("${fmt(mah, 0)} mAh", style = NumberStyle.inline)
                } }
            }

            // Wykres.
            SectionHeader(stringResource(R.string.an_chart))
            GroupCard {
                Column(Modifier.padding(Spacing.lg)) {
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        Metric.entries.forEachIndexed { i, m ->
                            SegmentedButton(metric == m, { metric = m }, SegmentedButtonDefaults.itemShape(i, Metric.entries.size), icon = {}) { Text(stringResource(m.label)) }
                        }
                    }
                    val raw = remember(data, metric) {
                        data.mapNotNull { s -> when (metric) { Metric.Level -> s.level?.toDouble(); Metric.Power -> s.mw?.let { abs(it) / 1000 }; Metric.Temp -> s.temp }?.let { Point(s.time, it) } }
                    }
                    val full0 = remember(data) { Viewport(data.first().time, maxOf(data.last().time, data.first().time + 60_000)) }
                    var viewport by remember(data) { mutableStateOf(full0) }
                    var selected by remember(data, metric) { mutableStateOf<Point?>(null) }
                    val points = remember(raw, viewport) { downsample(raw.filter { it.time in viewport.start..viewport.end }, 720) }
                    val gap = remember(points) { maxGap(points) }
                    val spanDays = (viewport.end - viewport.start) > 36 * 3_600_000L
                    Spacer(Modifier.height(Spacing.md))
                    // Podpowiedź lub wartość wskazana kursorem.
                    Box(Modifier.fillMaxWidth().heightIn(min = Size.touch)) {
                        val s = selected
                        if (s == null) Text(stringResource(R.string.an_chart_hint), style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        else {
                            val sample = remember(s) { data.minByOrNull { abs(it.time - s.time) } }
                            Column {
                                Row(verticalAlignment = Alignment.Bottom) {
                                    Text(fmtMetric(s.value, metric), style = NumberStyle.stat)
                                    Spacer(Modifier.width(Spacing.xs))
                                    Text(metric.unit, style = NumberStyle.unit, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    Spacer(Modifier.width(Spacing.md))
                                    Text(s.time.local().format(fullFmt), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Text(sample?.foreground?.let { stringResource(R.string.an_foreground, appLabel(c, it)) }
                                    ?: stringResource(if (sample?.screen == false) R.string.an_screen_off else R.string.an_no_foreground),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    LineChart(
                        points, gap, viewport, { viewport = it }, selected, { selected = it },
                        yLabel = { fmtMetric(it, metric) + " " + metric.unit },
                        xLabel = { it.local().format(if (spanDays) dayFmt else hourFmt) },
                        description = stringResource(R.string.an_chart_desc, stringResource(metric.label)),
                        color = when (metric) { Metric.Level -> MaterialTheme.colorScheme.primary; Metric.Power -> b.moderate; Metric.Temp -> b.high },
                        fullRange = full0,
                    )
                    if (viewport != full0) TextButton({ viewport = full0 }) { Text(stringResource(R.string.an_reset_zoom)) }
                    val vis = raw.filter { it.time in viewport.start..viewport.end }
                    if (vis.isNotEmpty()) {
                        Spacer(Modifier.height(Spacing.sm))
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            MiniStat(stringResource(R.string.an_min), fmtMetric(vis.minOf { it.value }, metric) + " " + metric.unit)
                            MiniStat(stringResource(R.string.an_avg), fmtMetric(vis.sumOf { it.value } / vis.size, metric) + " " + metric.unit)
                            MiniStat(stringResource(R.string.an_max), fmtMetric(vis.maxOf { it.value }, metric) + " " + metric.unit)
                        }
                    }
                }
            }

            // Ekran włączony / wyłączony / Doze.
            val modes = remember(segments) {
                listOf(
                    Triple(R.string.an_mode_on, { s: Sample -> s.screen }, 0),
                    Triple(R.string.an_mode_off, { s: Sample -> !s.screen && !s.idle }, 1),
                    Triple(R.string.an_mode_doze, { s: Sample -> s.idle }, 2),
                ).map { (label, pick, _) ->
                    val group = segments.filter { (a, _) -> pick(a) }
                    val power = group.filter { (a, _) -> a.mw != null && !a.charging }
                    val t = power.sumOf { (a, b2) -> b2.time - a.time }
                    Triple(label, group.sumOf { (a, b2) -> b2.time - a.time } / 60_000, if (t > 0) power.sumOf { (a, b2) -> abs(a.mw!!) * (b2.time - a.time) } / t else null)
                }
            }
            val modeColors = listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.tertiary, b.good)
            val total = modes.sumOf { it.second }.coerceAtLeast(1)
            // Dokładne czasy snu z batterystats (od ostatniego ładowania), gdy jest Shizuku.
            val checkin by vm.checkin.collectAsState()
            LaunchedEffect(full) { if (full) vm.ensureApps(true) }
            checkin.sleep?.let { sl -> SleepCard(sl) }
            SectionHeader(stringResource(if (checkin.sleep != null) R.string.an_modes_monitor else R.string.an_modes))
            GroupCard {
                Column(Modifier.padding(Spacing.lg)) {
                    Row(Modifier.fillMaxWidth().height(Spacing.md).clip(RoundedCornerShape(Radius.pill))) {
                        modes.forEachIndexed { i, m -> if (m.second > 0) Box(Modifier.weight(m.second.toFloat() / total).fillMaxHeight().background(modeColors[i])) }
                        if (modes.all { it.second == 0L }) Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest))
                    }
                    Spacer(Modifier.height(Spacing.md))
                    modes.forEachIndexed { i, (label, minutes, mw) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(Spacing.sm).clip(CircleShape).background(modeColors[i]))
                            Spacer(Modifier.width(Spacing.sm))
                            Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                            Text(duration(minutes) + (mw?.let { " · ${fmt(it / 1000, 2)} W" } ?: ""), style = NumberStyle.inline)
                        }
                    }
                    Spacer(Modifier.height(Spacing.xs))
                    Text(stringResource(R.string.an_modes_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Przed / po ostatniej zmianie ustawień.
            val log by vm.changes.collectAsState(emptyList())
            val change = log.firstOrNull { it.state == ChangeState.DONE && it.kind in setOf(Kind.SCREEN, Kind.RESTRICT, Kind.BUCKET) && it.time in data.first().time..data.last().time }
            change?.let { ch ->
                val (before, after) = remember(segments, ch) {
                    fun rate(isBefore: Boolean): Double? {
                        val subset = segments.filter { (a, b2) -> !a.screen && !a.charging && a.ma != null &&
                            if (isBefore) a.time >= ch.time - 86_400_000 && b2.time <= ch.time else a.time >= ch.time && b2.time <= ch.time + 86_400_000 }
                        val t = subset.sumOf { (a, b2) -> b2.time - a.time }
                        return if (t >= 1_800_000) subset.sumOf { (a, b2) -> abs(a.ma!!) * (b2.time - a.time) } / t else null
                    }
                    rate(true) to rate(false)
                }
                SectionHeader(stringResource(R.string.an_before_after))
                GroupCard {
                    InfoRow(R.drawable.ic_history, describe(pl.batterylens.domain.Action(ch.kind, ch.target, ch.value)), ch.time.local().format(fullFmt))
                    RowDivider()
                    InfoRow(R.drawable.ic_screen_lock_portrait, stringResource(R.string.an_before), before?.let { "${fmt(it, 0)} mA" } ?: "—")
                    RowDivider()
                    InfoRow(R.drawable.ic_screen_lock_portrait, stringResource(R.string.an_after), after?.let { "${fmt(it, 0)} mA" } ?: "—",
                        valueColor = if (before != null && after != null) (if (after < before) b.good else b.high) else MaterialTheme.colorScheme.onSurface,
                        supporting = if (before != null && after != null && before > 0 && after > 0)
                            stringResource(R.string.an_model_1000, fmt(1000 / after - 1000 / before, 1)) else stringResource(R.string.an_need_30min))
                }
            }

            // Zużycie aplikacji w okresie (migawki UID przez Shizuku).
            val ranking by produceState(emptyList<Totals>(), days, last?.time?.div(900_000)) {
                val profile = vm.profiles.get(vm.profiles.active())
                value = totals(c.lens.db.counters().read(System.currentTimeMillis() - days * 86_400_000L), profile.nightStart, profile.nightEnd)
            }
            SectionHeader(stringResource(R.string.an_apps_period))
            if (ranking.isEmpty()) Text(stringResource(R.string.ui_podlacz_shizuku_i_zbierz_dwa_odczyty_monitora_w_odstepie_15_mi),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            else {
                val top = ranking.take(5); val max = top.maxOf { it.mah }.coerceAtLeast(0.001)
                GroupCard { Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    top.forEach { t ->
                        Column {
                            Row { Text(t.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1)
                                Text("${fmt(t.mah, 1)} mAh", style = NumberStyle.inline) }
                            Spacer(Modifier.height(Spacing.xs))
                            ShareBar((t.mah / max).toFloat(), MaterialTheme.colorScheme.primary)
                        }
                    }
                } }
                val night = ranking.flatMap { app -> app.night.filterValues { it >= 60_000 }.map { (lock, time) -> Triple(app.label, lock, time) } }
                    .sortedByDescending { it.third }.take(3)
                if (night.isNotEmpty()) {
                    SectionHeader(stringResource(R.string.an_night_locks))
                    GroupCard { night.forEachIndexed { i, (app, lock, time) ->
                        InfoRow(R.drawable.ic_nightlight, app, formatMs(time), supporting = lock)
                        if (i < night.lastIndex) RowDivider()
                    } }
                }
            }

            // Pobór telefonu podczas używania aplikacji.
            val observed = remember(segments) {
                segments.filter { (a, _) -> a.ma != null && !a.charging && a.foreground != null }.groupBy { it.first.foreground!! }
                    .mapValues { (_, p) -> p.sumOf { (a, b2) -> abs(a.ma!!) * (b2.time - a.time) / 3_600_000 } }
                    .entries.sortedByDescending { it.value }.take(5)
            }
            if (observed.isNotEmpty()) {
                SectionHeader(stringResource(R.string.ui_pobor_telefonu_podczas_uzywania_aplikacji))
                val max = observed.first().value.coerceAtLeast(0.001)
                GroupCard { Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    observed.forEach { (pkg, mah) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            AppIcon(pkg, Size.icon + Spacing.sm)
                            Spacer(Modifier.width(Spacing.md))
                            Column(Modifier.weight(1f)) {
                                Row { Text(appLabel(c, pkg), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1)
                                    Text("${fmt(mah, 0)} mAh", style = NumberStyle.inline) }
                                Spacer(Modifier.height(Spacing.xs))
                                ShareBar((mah / max).toFloat(), b.moderate)
                            }
                        }
                    }
                } }
            }
        }

        }
        // Eksport.
        SectionHeader(stringResource(R.string.an_export))
        GroupCard {
            ActionRow(R.drawable.ic_download, stringResource(R.string.ui_eksport_csv), stringResource(R.string.an_export_body)) { csv.launch("BatteryLens.csv") }
            RowDivider()
            ActionRow(R.drawable.ic_download, stringResource(R.string.ui_eksport_json), stringResource(R.string.an_export_body)) { json.launch("BatteryLens.json") }
        }
        Spacer(Modifier.height(Spacing.xxl))
    }
}

@Composable
private fun MiniStat(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = NumberStyle.inline)
    }
}

private fun fmtMetric(v: Double, m: Metric) = when (m) { Metric.Level -> fmt(v, 0); Metric.Power -> fmt(v, 2); Metric.Temp -> fmt(v, 1) }

/** Nazwa aplikacji z pakietu (z pamięcią podręczną systemu PackageManager). */
fun appLabel(c: android.content.Context, pkg: String): String =
    runCatching { c.packageManager.getApplicationInfo(pkg, 0).loadLabel(c.packageManager).toString() }.getOrDefault(pkg)

/** Podział czasu od ostatniego ładowania według systemu: ekran, głęboki i lekki sen, czuwanie. */
@Composable
private fun SleepCard(s: pl.batterylens.domain.SleepStats) {
    val b = LensTheme.battery
    val otherOff = (s.screenOffMs - s.deepIdleMs - s.lightIdleMs).coerceAtLeast(0)
    val parts = listOf(
        Triple(R.string.sl_screen, s.screenOnMs, MaterialTheme.colorScheme.primary),
        Triple(R.string.sl_deep, s.deepIdleMs, b.good),
        Triple(R.string.sl_light, s.lightIdleMs, MaterialTheme.colorScheme.tertiary),
        Triple(R.string.sl_off, otherOff, b.moderate),
    )
    val total = parts.sumOf { it.second }.coerceAtLeast(1)
    SectionHeader(stringResource(R.string.sl_title))
    GroupCard {
        Column(Modifier.padding(Spacing.lg)) {
            Row(Modifier.fillMaxWidth().height(Spacing.md).clip(RoundedCornerShape(Radius.pill))) {
                parts.forEach { (_, ms, col) -> if (ms > 0) Box(Modifier.weight(ms.toFloat() / total).fillMaxHeight().background(col)) }
            }
            Spacer(Modifier.height(Spacing.md))
            parts.forEach { (label, ms, col) ->
                Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(Spacing.sm).clip(CircleShape).background(col))
                    Spacer(Modifier.width(Spacing.sm))
                    Text(stringResource(label), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    Text(duration(ms / 60_000) + " · ${ms * 100 / total}%", style = NumberStyle.inline)
                }
            }
            val awakeShare = if (s.screenOffMs > 0) s.awakeOffMs * 100 / s.screenOffMs else 0
            Spacer(Modifier.height(Spacing.sm))
            Text(stringResource(R.string.sl_awake, duration(s.awakeOffMs / 60_000), awakeShare),
                style = MaterialTheme.typography.bodySmall, color = if (awakeShare > 20) b.high else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
