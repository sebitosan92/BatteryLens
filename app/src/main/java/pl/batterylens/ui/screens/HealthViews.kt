package pl.batterylens.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import pl.batterylens.R
import pl.batterylens.data.HealthPoint
import pl.batterylens.data.Point
import pl.batterylens.domain.chargingHabits
import pl.batterylens.domain.dailyUsage
import pl.batterylens.domain.dayWindows
import pl.batterylens.lens
import pl.batterylens.ui.LensModel
import pl.batterylens.ui.components.*
import pl.batterylens.ui.theme.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val plLocale = Locale.forLanguageTag("pl")

/** Kondycja baterii w czasie (dzienne punkty) i nawyki ładowania. */
@Composable
fun HealthSection(vm: LensModel) {
    val c = LocalContext.current
    val points by produceState(emptyList<HealthPoint>()) { value = runCatching { c.lens.db.audit().healthHistory() }.getOrDefault(emptyList()) }
    val habits by produceState<pl.batterylens.domain.ChargingHabits?>(null) {
        value = chargingHabits(vm.dao.history(System.currentTimeMillis() - pl.batterylens.AppSettings.retentionMs(c)))
    }
    val b = LensTheme.battery
    SectionHeader(stringResource(R.string.he_title))
    GroupCard {
        Column(Modifier.padding(Spacing.lg)) {
            if (points.size < 2) {
                Text(stringResource(R.string.he_few), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                points.firstOrNull()?.let { Text(stringResource(R.string.he_today, fmt(it.capacityMah, 0)), style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(top = Spacing.sm)) }
            } else {
                val first = points.first(); val last = points.last()
                val change = (last.capacityMah - first.capacityMah) / first.capacityMah * 100
                Text(stringResource(R.string.he_now, fmt(last.capacityMah, 0), fmt(last.capacityMah / 50, 0)), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.he_change, fmt(change, 1), points.size), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                val data = remember(points) { points.map { Point(LocalDate.ofEpochDay(it.day).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(), it.capacityMah) } }
                var vp by remember(data) { mutableStateOf(Viewport(data.first().time, data.last().time)) }
                var sel by remember { mutableStateOf<Point?>(null) }
                Spacer(Modifier.height(Spacing.md))
                LineChart(data, 3 * 86_400_000L, vp, { vp = it }, sel, { sel = it }, { "${fmt(it, 0)} mAh" },
                    { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM", plLocale)) },
                    stringResource(R.string.he_chart_desc), height = Size.ring * 0.7f, color = b.good)
            }
            Text(stringResource(R.string.he_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.sm))
        }
    }
    habits?.takeIf { it.sessions > 0 }?.let { h ->
        SectionHeader(stringResource(R.string.he_habits))
        GroupCard {
            InfoRow(R.drawable.ic_battery_charging_full, stringResource(R.string.he_sessions), h.sessions.toString())
            RowDivider()
            InfoRow(R.drawable.ic_battery_alert, stringResource(R.string.he_start), h.avgStartLevel?.let { "$it%" } ?: "—",
                supporting = stringResource(R.string.he_start_hint))
            RowDivider()
            InfoRow(R.drawable.ic_battery_full, stringResource(R.string.he_end), h.avgEndLevel?.let { "$it%" } ?: "—")
            RowDivider()
            val high = h.highEndShare ?: 0.0
            InfoRow(R.drawable.ic_device_thermostat, stringResource(R.string.he_full), "${(high * 100).toInt()}%",
                valueColor = if (high > 0.5) b.high else MaterialTheme.colorScheme.onSurface,
                supporting = stringResource(if (high > 0.5) R.string.he_full_tip else R.string.he_full_ok))
            RowDivider()
            InfoRow(R.drawable.ic_nightlight, stringResource(R.string.he_overnight), h.overnight.toString(), supporting = stringResource(R.string.he_overnight_hint))
        }
    }
}

/** Zużycie aplikacji w ostatnich 7 dniach (z godzinnych migawek Shizuku). */
@Composable
fun AppHistorySection(uid: Int) {
    val c = LocalContext.current
    val days = remember { dayWindows(System.currentTimeMillis(), 7) }
    val values by produceState<List<Double?>?>(null, uid) {
        value = runCatching { dailyUsage(c.lens.db.counters().read(days.first().start - 10_800_000), uid, days) }.getOrNull()
    }
    val v = values ?: return
    if (v.all { it == null }) return
    SectionHeader(stringResource(R.string.ah_title))
    GroupCard {
        Column(Modifier.padding(Spacing.lg)) {
            BarChart(v, days.map { Instant.ofEpochMilli(it.start).atZone(ZoneId.systemDefault()).dayOfWeek.getDisplayName(TextStyle.SHORT, plLocale) },
                { fmt(it, 0) }, stringResource(R.string.ah_desc))
            Text(stringResource(R.string.ah_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = Spacing.sm))
        }
    }
}

/** Log poleceń systemowych (Shizuku) dla zaawansowanych, zwinięty domyślnie. */
@Composable
fun CommandLogSection() {
    val c = LocalContext.current
    val log by remember { c.lens.db.audit().recent(50) }.collectAsState(emptyList())
    if (log.isEmpty()) return
    var open by remember { mutableStateOf(false) }
    val b = LensTheme.battery
    val fmtTime = remember { DateTimeFormatter.ofPattern("d MMM, HH:mm:ss", plLocale) }
    SectionHeader(stringResource(R.string.cl_title))
    GroupCard {
        ActionRow(R.drawable.ic_memory, stringResource(R.string.cl_toggle, log.size), stringResource(R.string.cl_body),
            trailing = { Icon(painterResource(if (open) R.drawable.ic_expand_less else R.drawable.ic_expand_more), null) }) { open = !open }
        AnimatedVisibility(open) {
            Column(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                log.forEach { e ->
                    Surface(shape = RoundedCornerShape(Radius.sm), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Column(Modifier.fillMaxWidth().padding(Spacing.sm)) {
                            Text(e.command, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace))
                            Text(Instant.ofEpochMilli(e.time).atZone(ZoneId.systemDefault()).format(fmtTime) + " · ${e.durationMs} ms · " +
                                (e.error?.let { stringResource(R.string.cl_error, it) } ?: stringResource(R.string.cl_ok)),
                                style = MaterialTheme.typography.labelSmall, color = if (e.error != null) b.critical else MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}
