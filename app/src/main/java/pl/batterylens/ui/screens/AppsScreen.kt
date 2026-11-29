package pl.batterylens.ui.screens

import pl.batterylens.domain.Kind
import pl.batterylens.domain.ChangeState
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import pl.batterylens.R
import pl.batterylens.data.oneUi
import pl.batterylens.domain.Action
import pl.batterylens.ui.AppRow
import pl.batterylens.ui.LensModel
import pl.batterylens.ui.components.*
import pl.batterylens.ui.theme.*

/** Łączny czas wakelocków aplikacji [ms]. */
private fun AppRow.lockMs() = drain?.locks?.values?.sum() ?: 0L

private enum class AppFilter(val label: Int) { All(R.string.apps_filter_all), User(R.string.apps_filter_user), System(R.string.apps_filter_system), Background(R.string.apps_filter_background) }
private enum class AppSort(val label: Int) { Drain(R.string.apps_sort_drain), Name(R.string.apps_sort_name) }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppsListScreen(vm: LensModel, full: Boolean, inset: PaddingValues, openApp: (String) -> Unit, openAccess: () -> Unit) {
    val apps by vm.apps.collectAsState()
    val stats by vm.checkin.collectAsState()
    val loading by vm.loading.collectAsState()
    LaunchedEffect(full) { vm.ensureApps(full) }
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(AppFilter.All) }
    var sort by rememberSaveable { mutableStateOf(AppSort.Drain) }
    // Pakiety ze wspólnym UID mają ten sam wynik: pokazujemy je jako jeden wiersz.
    val rows = remember(apps, query, filter, sort) {
        apps.asSequence()
            .filter { query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) }
            .filter { when (filter) { AppFilter.All -> true; AppFilter.User -> !it.system; AppFilter.System -> it.system; AppFilter.Background -> it.rare || it.lockMs() >= 600_000 } }
            .distinctBy { if (it.shared) "uid:${it.uid}" else it.pkg }
            .sortedWith(if (sort == AppSort.Name) compareBy { it.label.lowercase() } else compareByDescending<AppRow> { it.drain?.mah ?: -1.0 }.thenBy { it.label.lowercase() })
            .toList()
    }
    val max = remember(rows) { rows.maxOfOrNull { it.drain?.mah ?: 0.0 }?.takeIf { it > 0 } ?: 1.0 }
    val b = LensTheme.battery

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Spacing.screen, end = Spacing.screen,
        top = inset.calculateTopPadding(), bottom = inset.calculateBottomPadding() + Spacing.xl)) {
        item(key = "header") {
            Column {
                Spacer(Modifier.height(Spacing.xxl))
                Text(stringResource(R.string.nav_apps), style = MaterialTheme.typography.headlineLarge)
                Text(
                    if (full) stats.awakePercent?.let { stringResource(R.string.apps_subtitle_awake, fmt(it, 1)) } ?: stringResource(R.string.apps_subtitle)
                    else stringResource(R.string.apps_subtitle_no_shizuku),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(Spacing.lg))
                OutlinedTextField(
                    query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                    placeholder = { Text(stringResource(R.string.apps_search)) },
                    leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) },
                    trailingIcon = { if (query.isNotEmpty()) IconButton({ query = "" }) { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.apps_clear)) } },
                    shape = RoundedCornerShape(Radius.pill),
                    colors = OutlinedTextFieldDefaults.colors(unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer, unfocusedBorderColor = MaterialTheme.colorScheme.surfaceContainer),
                )
                Spacer(Modifier.height(Spacing.md))
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically) {
                    AppFilter.entries.forEach { f -> FilterChip(filter == f, { filter = f }, { Text(stringResource(f.label)) }, shape = RoundedCornerShape(Radius.pill)) }
                    VerticalDivider(Modifier.height(Spacing.xl))
                    AssistChip({ sort = if (sort == AppSort.Drain) AppSort.Name else AppSort.Drain }, { Text(stringResource(sort.label)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_sort), null, Modifier.size(Size.iconSmall)) }, shape = RoundedCornerShape(Radius.pill))
                }
                if (!full) {
                    Spacer(Modifier.height(Spacing.md))
                    SuggestionCard(stringResource(R.string.sug_shizuku_title), stringResource(R.string.sug_shizuku_body), DrainLevel.Good,
                        stringResource(R.string.sug_action_connect), openAccess)
                }
                Spacer(Modifier.height(Spacing.sm))
                if (loading) LinearProgressIndicator(Modifier.fillMaxWidth().padding(vertical = Spacing.sm))
                Text(pluralStringResource(R.plurals.apps_count, rows.size, rows.size), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = Spacing.sm))
            }
        }
        if (!loading && rows.isEmpty()) item(key = "empty") {
            Text(stringResource(R.string.apps_empty), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = Spacing.xxl))
        }
        items(rows, key = { it.pkg }) { r ->
            AppListRow(r, max, b) { openApp(r.pkg) }
        }
        if (stats.hardware.isNotEmpty()) item(key = "hardware") {
            SectionHeader(stringResource(R.string.apps_hardware))
            GroupCard {
                stats.hardware.forEachIndexed { i, h ->
                    InfoRow(R.drawable.ic_memory, h.substringBefore(" · "), h.substringAfter(" · ", ""))
                    if (i < stats.hardware.lastIndex) RowDivider()
                }
            }
        }
    }
}

@Composable
private fun AppListRow(r: AppRow, max: Double, b: BatteryColors, onClick: () -> Unit) {
    val mah = r.drain?.mah
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(Radius.md)).clickable(onClick = onClick).padding(vertical = Spacing.md),
        verticalAlignment = Alignment.CenterVertically) {
        AppIcon(r.pkg, modifier = Modifier.shared("icon-${r.pkg}"))
        Spacer(Modifier.width(Spacing.lg))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (r.shared && r.uid < 10_000) stringResource(R.string.apps_android_system) else r.label,
                    style = MaterialTheme.typography.bodyLarge, maxLines = 1, modifier = Modifier.weight(1f, fill = false))
                if (r.sharedCount > 1) { Spacer(Modifier.width(Spacing.xs)); Text("+${r.sharedCount - 1}", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (mah != null) {
                Spacer(Modifier.height(Spacing.xs))
                ShareBar((mah / max).toFloat(), when { mah >= max * 0.6 -> b.high; mah >= max * 0.25 -> b.moderate; else -> MaterialTheme.colorScheme.primary })
            }
            val badges = buildList {
                if (r.lockMs() >= 600_000) add(stringResource(R.string.badge_wakelocks) to b.high)
                if (r.rare) add(stringResource(R.string.badge_background) to b.moderate)
                if (!r.enabled) add(stringResource(R.string.badge_disabled) to MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (badges.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.xs))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) { badges.forEach { (t, c) -> Badge(t, c) } }
            }
        }
        Spacer(Modifier.width(Spacing.md))
        Text(mah?.let { "${fmt(it, 1)} mAh" } ?: "—", style = NumberStyle.inline, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


/** Akcja ze szczegółów aplikacji, potwierdzana w panelu. */
private data class PendingAction(val action: Action, val title: Int, val body: Int)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AppDetailScreen(
    vm: LensModel, pkg: String, full: Boolean, inset: PaddingValues,
    back: () -> Unit, open: (Intent) -> Unit, care: (Int) -> Unit, showUndo: (String, List<Long>) -> Unit,
) {
    val c = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val haptic = LocalHapticFeedback.current
    val apps by vm.apps.collectAsState()
    val row = apps.firstOrNull { it.pkg == pkg } ?: run { LaunchedEffect(Unit) { back() }; return }
    var personal by remember(pkg) { mutableStateOf(vm.controls.personal(pkg)) }
    var pending by remember { mutableStateOf<PendingAction?>(null) }
    var bucketSheet by remember { mutableStateOf(false) }
    val samsung = remember { oneUi(c) }
    val b = LensTheme.battery
    val shared = remember(apps, row) { if (row.shared) apps.filter { it.uid == row.uid }.map { it.label } else emptyList() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(inset).padding(horizontal = Spacing.screen)) {
        Spacer(Modifier.height(Spacing.md))
        IconButton(back, Modifier.offset(x = -Spacing.md)) {
            Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.back), Modifier.rotate(180f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            AppIcon(pkg, Size.appIcon + Spacing.xl, Modifier.shared("icon-$pkg"))
            Spacer(Modifier.width(Spacing.lg))
            Column {
                Text(row.label, style = MaterialTheme.typography.headlineSmall)
                Text(pkg, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(Spacing.md))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.xs), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            if (row.system) Badge(stringResource(R.string.badge_system), MaterialTheme.colorScheme.secondary)
            if (row.protected) Badge(stringResource(R.string.badge_protected), b.good)
            if (row.shared) Badge(stringResource(R.string.badge_shared), MaterialTheme.colorScheme.tertiary)
            if (!row.enabled) Badge(stringResource(R.string.badge_disabled), MaterialTheme.colorScheme.onSurfaceVariant)
            if (row.rare) Badge(stringResource(R.string.badge_background), b.moderate)
        }

        Spacer(Modifier.height(Spacing.xl))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
            StatCard(stringResource(R.string.detail_energy), row.drain?.mah?.let { fmt(it, 1) } ?: "—", "mAh", Modifier.weight(1f),
                supporting = stringResource(R.string.detail_since_charge))
            StatCard(stringResource(R.string.detail_cpu), row.drain?.cpuMs?.let { fmt(it / 60_000.0, 1) } ?: "—", "min", Modifier.weight(1f),
                accent = MaterialTheme.colorScheme.secondary)
        }
        vm.controls.catalog[pkg]?.let {
            Spacer(Modifier.height(Spacing.md))
            GroupCard { InfoRow(R.drawable.ic_info, it, "") }
        }
        if (shared.size > 1) {
            Spacer(Modifier.height(Spacing.md))
            GroupCard { InfoRow(R.drawable.ic_group, stringResource(R.string.detail_shared_title), "",
                supporting = stringResource(R.string.detail_shared_body, shared.joinToString())) }
        }

        if (full) AppHistorySection(row.uid)
        val details = remember(row.drain) { breakdown(row.drain?.details.orEmpty()) }
        if (details.isNotEmpty()) {
            SectionHeader(stringResource(R.string.detail_breakdown))
            if (details.any { it.icon == R.drawable.ic_timer }) {
                Text(stringResource(R.string.detail_wakelock_help), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = Spacing.sm))
            }
            GroupCard {
                details.forEachIndexed { i, d ->
                    InfoRow(d.icon, stringResource(d.title, *listOfNotNull(d.titleArg).toTypedArray()), d.value, supporting = d.subtitle)
                    if (i < details.lastIndex) RowDivider()
                }
            }
        } else if (!full) {
            Spacer(Modifier.height(Spacing.md))
            Text(stringResource(R.string.detail_no_shizuku), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        SectionHeader(stringResource(R.string.detail_actions))
        GroupCard {
            ActionRow(R.drawable.ic_open_in_new, stringResource(R.string.ui_ustawienia_aplikacji), stringResource(R.string.detail_settings_body)) {
                open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$pkg")))
            }
            RowDivider()
            ActionRow(if (personal) R.drawable.ic_lock_open else R.drawable.ic_lock,
                stringResource(if (personal) R.string.detail_unprotect else R.string.detail_protect),
                stringResource(R.string.detail_protect_body), tint = b.good) {
                vm.controls.protect(pkg, !personal); personal = !personal
                haptic.performHapticFeedback(HapticFeedbackType.ToggleOn); vm.refresh()
            }
            if (row.rare && samsung) {
                RowDivider()
                ActionRow(R.drawable.ic_bedtime, stringResource(R.string.ui_dodaj_do_glebokiego_uspienia_w_device_care), null) { care(1) }
            }
        }
        if (row.protected) {
            Spacer(Modifier.height(Spacing.md))
            Text(stringResource(R.string.detail_protected_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Spacer(Modifier.height(Spacing.md))
            GroupCard {
                val needs = if (full) null else stringResource(R.string.detail_needs_shizuku)
                ActionRow(R.drawable.ic_stop_circle, stringResource(R.string.ui_zatrzymaj_procesy), needs ?: stringResource(R.string.act_stop_body),
                    enabled = full, tint = b.high) { pending = PendingAction(Action(Kind.STOP, pkg, "stop"), R.string.ui_zatrzymaj_procesy, R.string.act_stop_warn) }
                RowDivider()
                ActionRow(R.drawable.ic_block, stringResource(R.string.ui_ogranicz_tlo), needs ?: stringResource(R.string.act_restrict_body),
                    enabled = full, tint = b.moderate) { pending = PendingAction(Action(Kind.RESTRICT, pkg, "ignore"), R.string.ui_ogranicz_tlo, R.string.act_restrict_warn) }
                RowDivider()
                ActionRow(R.drawable.ic_hourglass_top, stringResource(R.string.act_bucket), needs ?: stringResource(R.string.act_bucket_body),
                    enabled = full) { bucketSheet = true }
                RowDivider()
                if (row.enabled) ActionRow(R.drawable.ic_toggle_off, stringResource(R.string.ui_wylacz_pakiet), needs ?: stringResource(R.string.act_disable_body),
                    enabled = full, tint = b.critical) { pending = PendingAction(Action(Kind.PACKAGE, pkg, "disable-user"), R.string.ui_wylacz_pakiet, R.string.act_disable_warn) }
                else ActionRow(R.drawable.ic_toggle_on, stringResource(R.string.ui_wlacz_pakiet), needs ?: stringResource(R.string.act_enable_body),
                    enabled = full, tint = b.good) { pending = PendingAction(Action(Kind.PACKAGE, pkg, "enable"), R.string.ui_wlacz_pakiet, R.string.act_enable_body) }
            }
        }
        Spacer(Modifier.height(Spacing.xxl))
    }

    val apply: (Action) -> Unit = { a ->
        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
        vm.task {
            val id = vm.controls.apply(a)
            showUndo(res.getString(if (id == null) R.string.act_already else R.string.act_done), listOfNotNull(id))
            vm.refresh()
        }
    }
    pending?.let { p ->
        ConfirmSheet(stringResource(p.title), row.label, stringResource(p.body),
            if (row.system) stringResource(R.string.act_system_warn) else null, onDismiss = { pending = null }) { pending = null; apply(p.action) }
    }
    if (bucketSheet) BucketSheet(row.label, onDismiss = { bucketSheet = false }) { bucket -> bucketSheet = false; apply(Action(Kind.BUCKET, pkg, bucket)) }
}

/** Panel potwierdzenia akcji z ostrzeżeniem. Zmianę można potem cofnąć Snackbarem lub w Dzienniku. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfirmSheet(title: String, target: String, body: String, warning: String?, onDismiss: () -> Unit, undoable: Boolean = true, onConfirm: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = Spacing.screen).padding(bottom = Spacing.xl)) {
            Text(title, style = MaterialTheme.typography.headlineSmall)
            Text(target, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.lg))
            Text(body, style = MaterialTheme.typography.bodyLarge)
            warning?.let {
                Spacer(Modifier.height(Spacing.md))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Icon(painterResource(R.drawable.ic_warning), null, tint = LensTheme.battery.high, modifier = Modifier.size(Size.icon))
                    Spacer(Modifier.width(Spacing.sm))
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = LensTheme.battery.high)
                }
            }
            Spacer(Modifier.height(Spacing.md))
            if (undoable) Text(stringResource(R.string.act_undo_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.xl))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OutlinedButton(onDismiss, Modifier.weight(1f).heightIn(min = Size.touch)) { Text(stringResource(R.string.opt_cancel)) }
                Button(onConfirm, Modifier.weight(1f).heightIn(min = Size.touch)) { Text(stringResource(R.string.ui_potwierdz)) }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BucketSheet(label: String, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val options = listOf(
        "active" to (R.string.bucket_active to R.string.bucket_active_body),
        "frequent" to (R.string.bucket_frequent to R.string.bucket_frequent_body),
        "rare" to (R.string.bucket_rare to R.string.bucket_rare_body),
        "restricted" to (R.string.bucket_restricted to R.string.bucket_restricted_body),
    )
    var choice by remember { mutableStateOf("rare") }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.padding(horizontal = Spacing.screen).padding(bottom = Spacing.xl)) {
            Text(stringResource(R.string.act_bucket), style = MaterialTheme.typography.headlineSmall)
            Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.md))
            options.forEach { (key, texts) ->
                Row(Modifier.fillMaxWidth().clickable { choice = key }.heightIn(min = Size.touch).padding(vertical = Spacing.xs),
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(choice == key, { choice = key })
                    Column(Modifier.padding(start = Spacing.sm)) {
                        Text(stringResource(texts.first), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(texts.second), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(Spacing.xl))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OutlinedButton(onDismiss, Modifier.weight(1f).heightIn(min = Size.touch)) { Text(stringResource(R.string.opt_cancel)) }
                Button({ onPick(choice) }, Modifier.weight(1f).heightIn(min = Size.touch)) { Text(stringResource(R.string.opt_apply)) }
            }
        }
    }
}

/** Pozycja rozbicia zużycia gotowa do wyświetlenia. */
data class BreakdownItem(val icon: Int, val title: Int, val subtitle: String?, val value: String, val weight: Long, val titleArg: String? = null)

fun formatMs(ms: Long): String = when {
    ms < 1_000 -> "$ms ms"
    ms < 60_000 -> "${fmt(ms / 1000.0, 1)} s"
    ms < 3_600_000 -> "${ms / 60_000} min"
    else -> "${ms / 3_600_000} h ${ms % 3_600_000 / 60_000} min"
}

fun formatBytes(b: Long): String = when {
    b < 1024 -> "$b B"
    b < 1024 * 1024 -> "${fmt(b / 1024.0, 0)} kB"
    b < 1024L * 1024 * 1024 -> "${fmt(b / 1048576.0, 1)} MB"
    else -> "${fmt(b / 1073741824.0, 2)} GB"
}

/**
 * Zamienia surowe wpisy parsera checkin na czytelne pozycje: pomija zera, formatuje czasy i bajty,
 * pokazuje najwyżej 5 największych wakelocków.
 */
fun breakdown(details: List<String>): List<BreakdownItem> {
    val out = mutableListOf<BreakdownItem>()
    val locks = mutableListOf<BreakdownItem>()
    val num = Regex("""-?\d+(?:\.\d+)?""")
    for (d in details) {
        val head = d.substringBefore(" · "); val tail = d.substringAfter(" · ", "")
        when {
            head == "Ekran" -> tail.removeSuffix(" mAh").toDoubleOrNull()?.takeIf { it > 0 }?.let {
                out += BreakdownItem(R.drawable.ic_smartphone, R.string.bd_screen, null, "${fmt(it, 1)} mAh", Long.MAX_VALUE) }
            head.startsWith("CPU użytkownik") -> num.findAll(tail).map { it.value.toLong() }.toList().takeIf { it.size == 2 }?.let { (u, k) ->
                if (u + k > 0) out += BreakdownItem(R.drawable.ic_memory, R.string.bd_cpu, "${formatMs(u)} + ${formatMs(k)}", formatMs(u + k), u + k) }
            head.startsWith("CPU (") -> tail.removeSuffix(" ms").toLongOrNull()?.takeIf { it > 0 }?.let {
                out += BreakdownItem(R.drawable.ic_memory, when (head.removePrefix("CPU (").removeSuffix(")")) {
                    "aktywna" -> R.string.bd_cpu_top; "pierwszy plan" -> R.string.bd_cpu_fg; "tło" -> R.string.bd_cpu_bg; else -> R.string.bd_cpu_fgs
                }, null, formatMs(it), it) }
            head.startsWith("Wakelock ") -> tail.substringBefore(" ms").toLongOrNull()?.takeIf { it > 0 }?.let {
                val tag = head.removePrefix("Wakelock ")
                locks += BreakdownItem(R.drawable.ic_timer, wakelockName(tag), tag, formatMs(it), it) }
            head.startsWith("Alarm ") -> tail.substringBefore(" ").toLongOrNull()?.takeIf { it > 0 }?.let {
                out += BreakdownItem(R.drawable.ic_alarm, R.string.bd_alarms, head.removePrefix("Alarm "), "$it×", it * 1000) }
            head.startsWith("Zadanie ") || head.startsWith("Synchronizacja ") -> tail.removeSuffix(" ms").toLongOrNull()?.takeIf { it > 0 }?.let {
                val job = head.startsWith("Zadanie ")
                out += BreakdownItem(if (job) R.drawable.ic_hourglass_top else R.drawable.ic_sync, if (job) R.string.bd_job else R.string.bd_sync,
                    head.substringAfter(' '), formatMs(it), it) }
            head == "GPS" || head.startsWith("Czujnik") -> tail.removeSuffix(" ms").toLongOrNull()?.takeIf { it > 0 }?.let {
                out += BreakdownItem(if (head == "GPS") R.drawable.ic_location_on else R.drawable.ic_touch_app, if (head == "GPS") R.string.bd_gps else R.string.bd_sensor,
                    null, formatMs(it), it, titleArg = head.removePrefix("Czujnik ").takeIf { head != "GPS" }) }
            head.startsWith("Sieć") -> {
                val v = num.findAll(tail).map { it.value.toLongOrNull() }.toList()
                fun add(title: Int, rx: Long?, tx: Long?) { if ((rx ?: 0) + (tx ?: 0) > 0)
                    out += BreakdownItem(R.drawable.ic_wifi, title, "↓ ${formatBytes(rx ?: 0)}  ↑ ${formatBytes(tx ?: 0)}", formatBytes((rx ?: 0) + (tx ?: 0)), ((rx ?: 0) + (tx ?: 0)) / 1000) }
                add(R.string.bd_cell, v.getOrNull(0), v.getOrNull(1)); add(R.string.bd_wifi, v.getOrNull(2), v.getOrNull(3)); add(R.string.bd_bt, v.getOrNull(4), v.getOrNull(5))
            }
        }
    }
    return out.sortedByDescending { it.weight } + locks.sortedByDescending { it.weight }.take(5)
}

/** Czytelna nazwa znanych wakelocków (zasób); pozostałe opisane ogólnie. */
fun wakelockName(tag: String): Int {
    val t = tag.lowercase()
    return when {
        "c2dm" in t || "gcm" in t || "fcm" in t -> R.string.wl_push
        "firebase" in t -> R.string.wl_firebase
        "notificationmanagerservice" in t -> R.string.wl_notification
        "*launch*" in t -> R.string.wl_launch
        "windowmanager" in t -> R.string.wl_window
        "audiomix" in t || "audio" in t -> R.string.wl_audio
        "*job*" in t || "jobscheduler" in t -> R.string.wl_job
        "*sync*" in t || "sync" in t -> R.string.wl_sync
        "*alarm*" in t || "alarm" in t -> R.string.wl_alarm
        "location" in t || "gps" in t -> R.string.wl_location
        "wifi" in t || "network" in t || "socket" in t -> R.string.wl_network
        else -> R.string.wl_generic
    }
}
