package pl.batterylens.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.PowerManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import pl.batterylens.R
import pl.batterylens.data.Sample
import pl.batterylens.data.Totals
import pl.batterylens.data.totals
import pl.batterylens.data.usageAccess
import pl.batterylens.domain.*
import pl.batterylens.lens
import pl.batterylens.privileged.displaySettings
import pl.batterylens.ui.LensModel
import pl.batterylens.ui.UpdateState
import pl.batterylens.ui.components.*
import pl.batterylens.ui.theme.*
import java.util.Locale
import kotlin.math.abs

/** Akcje Pulpitu, które wymagają aktywności (uprawnienia, usługi, nawigacja). */
class HomeActions(
    val startMonitor: () -> Unit,
    val openAccess: () -> Unit,
    val openBatterySaver: () -> Unit,
    val openSettings: () -> Unit,
    val showUndo: (message: String, ids: List<Long>) -> Unit,
)

/** Liczba z separatorem dziesiętnym zgodnym z językiem telefonu. */
fun fmt(v: Double, digits: Int): String = String.format(Locale.getDefault(), "%.${digits}f", v)

/** „3 h 25 min”, „45 min”, „2 d 4 h”. */
fun duration(minutes: Long): String = when {
    minutes >= 48 * 60 -> "${minutes / 1440} d ${minutes % 1440 / 60} h"
    minutes >= 60 -> "${minutes / 60} h ${minutes % 60} min"
    else -> "$minutes min"
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HomeScreen(vm: LensModel, full: Boolean, tick: Int, actions: HomeActions, contentPadding: PaddingValues) {
    val c = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val haptic = LocalHapticFeedback.current
    val saved by vm.latest.collectAsState(null)
    var live by remember { mutableStateOf<Sample?>(null) }
    LaunchedEffect(Unit) { while (true) { live = withContext(Dispatchers.IO) { c.lens.meter.sample() }; delay(5000) } }
    val v = live ?: saved
    val history by produceState(emptyList<Sample>(), saved?.time?.div(300_000)) {
        value = vm.dao.history(System.currentTimeMillis() - 86_400_000)
    }
    val profileName by produceState("", tick) { value = vm.profiles.active() }
    val profile by produceState<Profile?>(null, profileName) { if (profileName.isNotEmpty()) value = vm.profiles.get(profileName) }
    val meta = remember { c.getSharedPreferences("monitor", 0) }
    val monitorOn = remember(tick, saved?.time) { meta.getBoolean("enabled", false) }
    val stale = remember(tick, saved?.time) { System.currentTimeMillis() - meta.getLong("beat", 0) > 300_000 }
    val exempt = remember(tick) { c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName) }
    val notifications = remember(tick) { c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED }
    val usage = remember(tick) { usageAccess(c) }
    val update by vm.updates.state.collectAsState()
    val runtime = remember(v, history) { v?.let { estimateRuntime(it, history) } }
    val status = DeviceStatus(v?.level, v?.charging == true, v?.temp, profile?.hot ?: 40, profile?.limit ?: 85,
        monitorOn, stale, exempt, notifications, usage, full, (update as? UpdateState.Available)?.release?.version)
    val tips = remember(status) { suggestions(status) }
    val checkin by vm.checkin.collectAsState()
    val apps by vm.apps.collectAsState()
    LaunchedEffect(full) { if (full) vm.ensureApps(true) }
    val top = remember(checkin, apps) {
        val labels = apps.associate { it.drain?.uid to it.label }
        checkin.apps.values.filter { (it.mah ?: 0.0) > 0 }.sortedByDescending { it.mah }.take(4)
            .map { (labels[it.uid] ?: runCatching { c.packageManager.getNameForUid(it.uid) }.getOrNull() ?: "UID ${it.uid}") to (it.mah ?: 0.0) }
    }
    // Sugestie dotyczące konkretnych aplikacji (wymagają danych z Shizuku).
    val nightTotals by produceState(emptyList<Totals>(), full, saved?.time?.div(3_600_000)) {
        if (full) value = runCatching<List<Totals>> {
            val p = vm.profiles.get(vm.profiles.active())
            totals(c.lens.db.counters().read(System.currentTimeMillis() - 86_400_000), p.nightStart, p.nightEnd)
        }.getOrDefault(emptyList())
    }
    val appTips = remember(apps, nightTotals, full) {
        if (!full) emptyList() else {
            val night = nightTotals.associate { it.label to it.night.values.sum() }
            appSuggestions(apps.filter { it.drain != null }.map {
                AppInsight(it.pkg, it.label, it.drain?.mah ?: 0.0, it.drain?.locks?.values?.sum() ?: 0L, night[it.pkg] ?: 0L,
                    it.rare, !it.protected && !it.system && it.enabled)
            })
        }
    }
    var restrict by remember { mutableStateOf<AppSuggestion?>(null) }
    var preview by remember { mutableStateOf<List<Action>?>(null) }
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(contentPadding).padding(horizontal = Spacing.screen)
                .padding(bottom = Size.touch + Spacing.xxl),
        ) {
            Spacer(Modifier.height(Spacing.xxl))
            Text(stringResource(R.string.nav_home), style = MaterialTheme.typography.headlineLarge)
            if (profileName.isNotEmpty()) Text(stringResource(R.string.home_profile, stringResource(profileLabel(profileName))),
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.md))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                StatusChip(when { !monitorOn -> R.string.chip_monitor_off; stale -> R.string.chip_monitor_paused; else -> R.string.chip_monitor_on },
                    monitorOn && !stale, if (monitorOn && !stale) actions.openAccess else actions.startMonitor)
                StatusChip(if (full) R.string.chip_shizuku_on else R.string.chip_shizuku_off, full, actions.openAccess)
                StatusChip(if (exempt) R.string.chip_exempt_on else R.string.chip_exempt_off, exempt, actions.openAccess)
            }
            Spacer(Modifier.height(Spacing.xl))
            val charging = v?.charging == true
            BatteryRing(v?.level, charging, stringResource(if (charging) R.string.home_charging else R.string.home_discharging),
                Modifier.align(Alignment.CenterHorizontally))
            Text(
                when {
                    runtime == null -> stringResource(R.string.home_no_estimate)
                    runtime.charging -> stringResource(R.string.home_full_in, duration(runtime.minutes))
                    runtime.fromHistory -> stringResource(R.string.home_left, duration(runtime.minutes))
                    else -> stringResource(R.string.home_left_now, duration(runtime.minutes))
                },
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
            Spacer(Modifier.height(Spacing.xl))
            val b = LensTheme.battery
            val flow = if (charging) b.charging else b.moderate
            val calibrating = stringResource(R.string.home_calibrating)
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                StatCard(stringResource(R.string.home_power), v?.mw?.let { fmt(abs(it) / 1000, 2) } ?: "—", "W", Modifier.weight(1f),
                    accent = flow, supporting = if (v?.ma == null) calibrating else null)
                StatCard(stringResource(R.string.home_current), v?.ma?.let { fmt(abs(it), 0) } ?: "—", "mA", Modifier.weight(1f),
                    accent = flow, supporting = if (v?.ma == null) calibrating else null)
            }
            Spacer(Modifier.height(Spacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                val t = v?.temp
                val hot = profile?.hot ?: 40
                val (tempLabel, tempColor) = when {
                    t == null -> R.string.home_temp_ok to b.good
                    t >= hot -> R.string.home_temp_hot to b.critical
                    t >= hot - 5 -> R.string.home_temp_warm to b.high
                    else -> R.string.home_temp_ok to b.good
                }
                StatCard(stringResource(R.string.home_temp), t?.let { fmt(it, 1) } ?: "—", "°C", Modifier.weight(1f),
                    accent = tempColor, supporting = stringResource(tempLabel))
                StatCard(stringResource(R.string.home_voltage), v?.mv?.let { fmt(it / 1000.0, 2) } ?: "—", "V", Modifier.weight(1f),
                    accent = MaterialTheme.colorScheme.secondary)
            }

            SectionHeader(stringResource(R.string.home_suggestions))
            if (appTips.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm), modifier = Modifier.padding(bottom = Spacing.sm)) {
                appTips.forEach { s ->
                    SuggestionCard(
                        title = stringResource(when (s.issue) {
                            AppIssue.NightWakelocks -> R.string.asug_night_title
                            AppIssue.BackgroundWakelocks -> R.string.asug_awake_title
                            AppIssue.UnusedDrain -> R.string.asug_unused_title
                        }, s.label),
                        body = when (s.issue) {
                            AppIssue.UnusedDrain -> stringResource(R.string.asug_unused_body, fmt(s.mah, 0))
                            AppIssue.NightWakelocks -> stringResource(R.string.asug_night_body, s.minutes)
                            AppIssue.BackgroundWakelocks -> stringResource(R.string.asug_awake_body, s.minutes)
                        },
                        level = if (s.issue == AppIssue.UnusedDrain) DrainLevel.Moderate else DrainLevel.High,
                        actionLabel = stringResource(R.string.asug_action),
                        onAction = { restrict = s },
                        leading = { AppIcon(s.pkg, Size.icon + Spacing.sm) },
                    )
                }
            }
            if (tips.isEmpty() && appTips.isEmpty()) {
                Text(stringResource(R.string.home_all_good), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (tips.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                tips.forEach { s ->
                    SuggestionCard(
                        title = stringResource(s.title),
                        body = stringResource(s.body, *s.args.toTypedArray()),
                        level = s.severity,
                        actionLabel = s.actionLabel?.let { stringResource(it) },
                        onAction = {
                            when (s.action) {
                                SuggestionAction.StartMonitor -> actions.startMonitor()
                                SuggestionAction.OpenAccess -> actions.openAccess()
                                SuggestionAction.OpenUpdates -> actions.openSettings()
                                SuggestionAction.OpenBatterySaver -> actions.openBatterySaver()
                                SuggestionAction.None -> {}
                            }
                        },
                    )
                }
            }

            AnimatedVisibility(top.isNotEmpty()) {
                Column {
                    SectionHeader(stringResource(R.string.home_top_apps))
                    val max = top.maxOfOrNull { it.second }?.takeIf { it > 0 } ?: 1.0
                    top.forEach { (name, mah) ->
                        Column(Modifier.fillMaxWidth().padding(vertical = Spacing.sm)) {
                            Row {
                                Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1)
                                Text("${fmt(mah, 0)} mAh", style = NumberStyle.inline)
                            }
                            Spacer(Modifier.height(Spacing.xs))
                            ShareBar((mah / max).toFloat(), MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }

        // Kluczowa akcja w zasięgu kciuka.
        Surface(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = contentPadding.calculateBottomPadding()),
            color = MaterialTheme.colorScheme.background.copy(alpha = 0.92f),
        ) {
            Button(
                onClick = {
                    if (!full) actions.openAccess() else vm.task {
                        val p = profile ?: vm.profiles.get(vm.profiles.active())
                        preview = vm.profiles.plan(vm.controls, p)
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.md).heightIn(min = Size.touch + Spacing.sm),
                shape = RoundedCornerShape(Radius.pill),
            ) {
                Icon(painterResource(R.drawable.ic_bolt), null, Modifier.size(Size.iconSmall))
                Spacer(Modifier.width(Spacing.sm))
                Text(stringResource(if (full) R.string.home_optimize else R.string.home_optimize_shizuku), style = MaterialTheme.typography.titleSmall)
            }
        }
    }

    restrict?.let { s ->
        ConfirmSheet(stringResource(R.string.ui_ogranicz_tlo), s.label, stringResource(R.string.act_restrict_warn), null, onDismiss = { restrict = null }) {
            restrict = null
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            vm.task {
                val id = vm.controls.apply(Action(Kind.RESTRICT, s.pkg, "ignore"))
                actions.showUndo(res.getString(if (id == null) R.string.act_already else R.string.act_done), listOfNotNull(id))
                vm.refresh()
            }
        }
    }
    preview?.let { list ->
        OptimizeSheet(list, stringResource(profileLabel(profileName)), onDismiss = { preview = null }) {
            preview = null
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            vm.task {
                val ids = list.mapNotNull { a -> runCatching { vm.controls.apply(a) }.getOrNull() }
                val msg = res.getQuantityString(R.plurals.opt_done, ids.size, ids.size)
                actions.showUndo(msg, ids)
            }
        }
    }
}

@Composable
private fun StatusChip(label: Int, ok: Boolean, onClick: () -> Unit) {
    val b = LensTheme.battery
    AssistChip(
        onClick = onClick,
        label = { Text(stringResource(label)) },
        leadingIcon = {
            Icon(painterResource(if (ok) R.drawable.ic_check_circle else R.drawable.ic_warning), null,
                Modifier.size(Size.iconSmall), tint = if (ok) b.good else b.high)
        },
        shape = RoundedCornerShape(Radius.pill),
    )
}

/** Czytelny opis akcji dla zwykłego użytkownika. */
@Composable
fun describe(a: Action): String {
    val c = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    return when (a.kind) {
        Kind.SCREEN -> when (displaySettings[a.target.substringAfter('/')]?.role) {
            "rate" -> stringResource(R.string.opt_rate, a.value.substringBefore('.'))
            "rate_mode" -> stringResource(if (a.value == "1") R.string.opt_rate_adaptive else R.string.opt_rate_standard)
            "brightness" -> stringResource(R.string.opt_brightness, (a.value.toIntOrNull() ?: 0) * 100 / 255)
            "timeout" -> stringResource(R.string.opt_timeout, (a.value.toLongOrNull() ?: 0) / 1000)
            "aod" -> stringResource(if (a.value == "1") R.string.opt_aod_on else R.string.opt_aod)
            else -> stringResource(R.string.opt_setting, a.target, a.value)
        }
        Kind.RESTRICT -> stringResource(if (a.value in setOf("ignore", "deny")) R.string.opt_restrict else R.string.opt_allow, appLabel(c, a.target))
        Kind.STOP -> stringResource(R.string.opt_stop, appLabel(c, a.target))
        Kind.PACKAGE -> stringResource(if (a.value.startsWith("disable")) R.string.opt_disable else R.string.opt_enable, appLabel(c, a.target))
        Kind.BUCKET -> stringResource(R.string.opt_bucket, appLabel(c, a.target), valueLabel(c, a.kind, a.target, a.value))
        Kind.DOZE -> stringResource(if (a.value == "force-idle") R.string.opt_doze_on else R.string.opt_doze_off)
        Kind.GRANT -> stringResource(R.string.opt_grant, stringResource(when (a.target) {
            "BATTERY_STATS" -> R.string.grant_battery_stats; "DUMP" -> R.string.grant_dump
            "WRITE_SECURE_SETTINGS" -> R.string.grant_secure_settings; else -> R.string.grant_other }))
        else -> "${a.kind} · ${a.target} → ${a.value}"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OptimizeSheet(list: List<Action>, profile: String, onDismiss: () -> Unit, onApply: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = Spacing.screen).padding(bottom = Spacing.xl)) {
            Text(stringResource(R.string.opt_title), style = MaterialTheme.typography.headlineSmall)
            Text(stringResource(R.string.opt_subtitle, profile), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.lg))
            if (list.isEmpty()) Text(stringResource(R.string.opt_empty), style = MaterialTheme.typography.bodyLarge)
            list.forEach { a ->
                Row(Modifier.fillMaxWidth().padding(vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    Icon(painterResource(R.drawable.ic_tune), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(Size.icon))
                    Spacer(Modifier.width(Spacing.md))
                    Text(describe(a), style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(Spacing.xl))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OutlinedButton(onDismiss, Modifier.weight(1f).heightIn(min = Size.touch)) { Text(stringResource(R.string.opt_cancel)) }
                Button(onApply, Modifier.weight(1f).heightIn(min = Size.touch), enabled = list.isNotEmpty()) {
                    Text(if (list.isEmpty()) stringResource(R.string.opt_apply) else
                        stringResource(R.string.opt_apply) + " · " + pluralStringResource(R.plurals.opt_changes, list.size, list.size))
                }
            }
        }
    }
}
