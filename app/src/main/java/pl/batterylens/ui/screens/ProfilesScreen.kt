package pl.batterylens.ui.screens

import pl.batterylens.domain.Kind
import pl.batterylens.domain.ChangeState
import android.content.pm.ApplicationInfo
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import kotlinx.coroutines.launch
import pl.batterylens.R
import pl.batterylens.domain.Action
import pl.batterylens.domain.Profile
import pl.batterylens.domain.profileNames
import pl.batterylens.domain.profileLabel
import pl.batterylens.ui.LensModel
import pl.batterylens.ui.components.*
import pl.batterylens.ui.theme.*

private fun profileIcon(name: String) = when (name) {
    "Maks. oszczędzanie" -> R.drawable.ic_battery_alert
    "Gaming" -> R.drawable.ic_speed
    "Podróż" -> R.drawable.ic_location_on
    "Noc" -> R.drawable.ic_bedtime
    else -> R.drawable.ic_eco
}

private fun hour(h: Int) = "%02d:00".format(h)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfilesScreen(vm: LensModel, full: Boolean, inset: PaddingValues, showUndo: (String, List<Long>) -> Unit) {
    val c = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    var active by remember { mutableStateOf("") }
    var editing by remember { mutableStateOf("") }
    var saved by remember { mutableStateOf<Profile?>(null) }
    var p by remember { mutableStateOf<Profile?>(null) }
    val summaries = remember { mutableStateMapOf<String, Profile>() }
    var preview by remember { mutableStateOf<List<Action>?>(null) }
    var picker by remember { mutableStateOf(false) }
    var advanced by remember { mutableStateOf(false) }
    var settings by remember { mutableStateOf<Map<String, List<String>>>(emptyMap()) }
    LaunchedEffect(Unit) {
        active = vm.profiles.active(); editing = active
        profileNames.forEach { summaries[it] = vm.profiles.get(it) }
    }
    LaunchedEffect(editing) { if (editing.isNotEmpty()) vm.profiles.get(editing).let { saved = it; p = it } }
    LaunchedEffect(full) { if (full) settings = runCatching { vm.controls.discovered() }.getOrDefault(emptyMap()) }
    val profile = p
    val dirty = profile != null && profile != saved
    val b = LensTheme.battery
    val targets = profile?.targets.orEmpty().split(',').map { it.trim() }.filter { it.isNotEmpty() }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(inset).padding(bottom = Size.touch + Spacing.xxl)) {
            Column(Modifier.padding(horizontal = Spacing.screen)) {
                Spacer(Modifier.height(Spacing.xxl))
                Text(stringResource(R.string.nav_profiles), style = MaterialTheme.typography.headlineLarge)
                Text(stringResource(R.string.pr_subtitle), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Spacing.lg))
            }
            // Karty profili.
            LazyRow(contentPadding = PaddingValues(horizontal = Spacing.screen), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                items(profileNames) { name ->
                    val s = summaries[name]
                    val isEditing = name == editing
                    Surface(
                        Modifier.width(Size.ring * 0.72f).clip(RoundedCornerShape(Radius.lg)).clickable { editing = name },
                        shape = RoundedCornerShape(Radius.lg),
                        color = if (isEditing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                        border = if (name == active) BorderStroke(Spacing.xxs, MaterialTheme.colorScheme.primary) else null,
                    ) {
                        Column(Modifier.padding(Spacing.lg)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(painterResource(profileIcon(name)), null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.weight(1f))
                                if (name == active) Badge(stringResource(R.string.pr_active), MaterialTheme.colorScheme.primary)
                            }
                            Spacer(Modifier.height(Spacing.md))
                            Text(stringResource(profileLabel(name)), style = MaterialTheme.typography.titleMedium, maxLines = 2, minLines = 2)
                            if (s != null) Text(stringResource(R.string.pr_card_summary, s.hz, s.timeout / 1000, s.threshold),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
            if (profile == null) return@Column
            Column(Modifier.padding(horizontal = Spacing.screen)) {
                if (editing != active) {
                    Spacer(Modifier.height(Spacing.md))
                    FilledTonalButton({ scope.launch { vm.profiles.select(editing); active = editing
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm); vm.message.value = res.getString(R.string.pr_activated, editing) } },
                        Modifier.fillMaxWidth().heightIn(min = Size.touch)) { Text(stringResource(R.string.pr_set_active, stringResource(profileLabel(editing)))) }
                }

                // Główny przełącznik automatyzacji.
                Spacer(Modifier.height(Spacing.lg))
                GroupCard {
                    Row(Modifier.fillMaxWidth().clickable { p = profile.copy(automatic = !profile.automatic) }.padding(Spacing.lg),
                        verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.pr_auto_title), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(if (full) R.string.pr_auto_body else R.string.pr_auto_body_no_shizuku),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.width(Spacing.md))
                        Switch(profile.automatic, { p = profile.copy(automatic = it) })
                    }
                }

                // Reguły „jeśli… to…”.
                SectionHeader(stringResource(R.string.pr_rules))
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                    RuleCard(
                        stringResource(R.string.pr_rule_low_if, profile.threshold),
                        stringResource(R.string.pr_rule_low_then, profile.hz, profile.timeout / 1000),
                        auto = true, on = profile.automatic,
                    ) {
                        LabeledSlider(stringResource(R.string.pr_threshold), "${profile.threshold}%", profile.threshold.toFloat(), 5f..50f, 44) { p = profile.copy(threshold = it) }
                        Text(stringResource(R.string.pr_screen_hz), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = Spacing.sm))
                        Segments(listOf(60, 120), profile.hz, { "$it Hz" }) { p = profile.copy(hz = it) }
                        Text(stringResource(R.string.pr_screen_timeout), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(top = Spacing.md))
                        Segments(listOf(15_000, 30_000, 60_000), profile.timeout, { "${it / 1000} s" }) { p = profile.copy(timeout = it) }
                    }
                    RuleCard(
                        stringResource(R.string.pr_rule_night_if, hour(profile.nightStart), hour(profile.nightEnd)),
                        stringResource(R.string.pr_rule_night_then), auto = true, on = profile.automatic,
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                            HourStepper(stringResource(R.string.pr_from), profile.nightStart, Modifier.weight(1f)) { p = profile.copy(nightStart = it) }
                            HourStepper(stringResource(R.string.pr_to), profile.nightEnd, Modifier.weight(1f)) { p = profile.copy(nightEnd = it) }
                        }
                    }
                    RuleCard(
                        stringResource(R.string.pr_rule_idle_if), stringResource(R.string.pr_rule_idle_then),
                        auto = true, on = profile.automatic && profile.idle,
                        trailing = { Switch(profile.idle, { p = profile.copy(idle = it) }) },
                    ) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(painterResource(R.drawable.ic_warning), null, tint = b.high, modifier = Modifier.size(Size.iconSmall))
                            Spacer(Modifier.width(Spacing.sm))
                            Text(stringResource(R.string.pr_idle_warn), style = MaterialTheme.typography.bodySmall, color = b.high)
                        }
                    }
                    RuleCard(stringResource(R.string.pr_rule_hot_if, profile.hot), stringResource(R.string.pr_rule_hot_then), auto = false, on = true) {
                        LabeledSlider(stringResource(R.string.pr_hot), "${profile.hot} °C", profile.hot.toFloat(), 35f..48f, 12) { p = profile.copy(hot = it) }
                    }
                    RuleCard(stringResource(R.string.pr_rule_limit_if, profile.limit), stringResource(R.string.pr_rule_limit_then), auto = false, on = true) {
                        LabeledSlider(stringResource(R.string.pr_limit), "${profile.limit}%", profile.limit.toFloat(), 60f..100f, 39) { p = profile.copy(limit = it) }
                    }
                }

                // Aplikacje ograniczane przez reguły.
                SectionHeader(stringResource(R.string.pr_apps)) {
                    TextButton({ picker = true; vm.ensureApps(full) }) {
                        Icon(painterResource(R.drawable.ic_add), null, Modifier.size(Size.iconSmall)); Spacer(Modifier.width(Spacing.xs))
                        Text(stringResource(R.string.pr_add_app))
                    }
                }
                Text(stringResource(R.string.pr_apps_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Spacing.sm))
                if (targets.isEmpty()) Text(stringResource(R.string.pr_apps_empty), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    targets.forEach { pkg ->
                        InputChip(true, { p = profile.copy(targets = (targets - pkg).joinToString(",")) }, { Text(appLabel(c, pkg)) },
                            avatar = { AppIcon(pkg, Size.iconSmall + Spacing.xs) },
                            trailingIcon = { Icon(painterResource(R.drawable.ic_close), stringResource(R.string.pr_remove), Modifier.size(Size.iconSmall)) },
                            shape = RoundedCornerShape(Radius.pill))
                    }
                }

                // Zaawansowane: ręczna zmiana wykrytych ustawień ekranu.
                if (settings.isNotEmpty()) {
                    Spacer(Modifier.height(Spacing.lg))
                    GroupCard {
                        ActionRow(R.drawable.ic_settings_suggest, stringResource(R.string.pr_advanced), stringResource(R.string.pr_advanced_body),
                            trailing = { Icon(painterResource(if (advanced) R.drawable.ic_expand_less else R.drawable.ic_expand_more), null) }) { advanced = !advanced }
                        AnimatedVisibility(advanced) {
                            Column(Modifier.padding(horizontal = Spacing.lg, vertical = Spacing.sm), verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
                                settings.forEach { (key, values) ->
                                    Text(settingName(key), style = MaterialTheme.typography.labelLarge)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                                        values.forEach { v -> AssistChip({ preview = listOf(Action(Kind.SCREEN, key, v)) }, { Text(describe(Action(Kind.SCREEN, key, v)).substringAfter("→ ")) }) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Akcje w zasięgu kciuka.
        if (profile != null) Surface(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(bottom = inset.calculateBottomPadding()),
            color = MaterialTheme.colorScheme.background.copy(alpha = 0.92f)) {
            Row(Modifier.padding(horizontal = Spacing.screen, vertical = Spacing.md), horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                OutlinedButton({ vm.task { preview = vm.profiles.plan(vm.controls, profile) } }, Modifier.weight(1f).heightIn(min = Size.touch + Spacing.sm),
                    enabled = full, shape = RoundedCornerShape(Radius.pill)) { Text(stringResource(R.string.pr_preview)) }
                Button({
                    val draft = profile; val name = editing
                    vm.task {
                        draft.targets.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach {
                            require(!vm.controls.protected(it) && vm.controls.appInfo(it).flags and ApplicationInfo.FLAG_SYSTEM == 0) { res.getString(R.string.pr_bad_target, it) }
                        }
                        vm.profiles.save(name, draft); saved = draft; summaries[name] = draft
                        vm.message.value = res.getString(R.string.pr_saved, res.getString(profileLabel(name)))
                    }
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                }, Modifier.weight(1f).heightIn(min = Size.touch + Spacing.sm), enabled = dirty, shape = RoundedCornerShape(Radius.pill)) {
                    Text(stringResource(if (dirty) R.string.pr_save else R.string.pr_saved_short))
                }
            }
        }
    }

    preview?.let { list ->
        OptimizeSheet(list, stringResource(profileLabel(editing)), onDismiss = { preview = null }) {
            preview = null
            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
            vm.task {
                val ids = list.mapNotNull { a -> runCatching { vm.controls.apply(a) }.getOrNull() }
                showUndo(res.getQuantityString(R.plurals.opt_done, ids.size, ids.size), ids)
            }
        }
    }
    if (picker && profile != null) AppPickerSheet(vm, exclude = targets.toSet(), onDismiss = { picker = false }) { pkg ->
        picker = false; p = profile.copy(targets = (targets + pkg).joinToString(","))
    }
}

/** Karta reguły w formie „Jeśli … to …”. */
@Composable
private fun RuleCard(condition: String, action: String, auto: Boolean, on: Boolean, trailing: (@Composable () -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val alpha = if (on) 1f else 0.6f
    GroupCard {
        Column(Modifier.padding(Spacing.lg)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(Modifier.weight(1f)) {
                    RuleLine(stringResource(R.string.pr_if), condition, MaterialTheme.colorScheme.primary, alpha)
                    Spacer(Modifier.height(Spacing.sm))
                    RuleLine(stringResource(R.string.pr_then), action, MaterialTheme.colorScheme.tertiary, alpha)
                }
                trailing?.invoke()
            }
            if (auto) Text(stringResource(R.string.pr_needs_auto), style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = Spacing.sm))
            Spacer(Modifier.height(Spacing.md))
            content()
        }
    }
}

@Composable
private fun RuleLine(tag: String, text: String, color: Color, alpha: Float) {
    Row(verticalAlignment = Alignment.Top) {
        Text(tag, style = MaterialTheme.typography.labelMedium, color = color.copy(alpha = alpha),
            modifier = Modifier.clip(RoundedCornerShape(Radius.sm)).background(color.copy(alpha = 0.14f)).padding(horizontal = Spacing.sm, vertical = Spacing.xxs)
                .widthIn(min = Spacing.xxxl))
        Spacer(Modifier.width(Spacing.sm))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
    }
}

@Composable
private fun LabeledSlider(label: String, value: String, current: Float, range: ClosedFloatingPointRange<Float>, steps: Int, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
        Text(value, style = NumberStyle.inline, color = MaterialTheme.colorScheme.primary)
    }
    Slider(current, { onChange(Math.round(it)) }, valueRange = range)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun <T> Segments(options: List<T>, selected: T, label: (T) -> String, onPick: (T) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(top = Spacing.xs)) {
        options.forEachIndexed { i, o -> SegmentedButton(o == selected, { onPick(o) }, SegmentedButtonDefaults.itemShape(i, options.size), icon = {}) { Text(label(o)) } }
    }
}

@Composable
private fun HourStepper(label: String, value: Int, modifier: Modifier, onChange: (Int) -> Unit) {
    Surface(modifier, shape = RoundedCornerShape(Radius.md), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(vertical = Spacing.sm), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton({ onChange((value + 23) % 24) }) { Icon(painterResource(R.drawable.ic_expand_more), stringResource(R.string.pr_earlier)) }
                Text(hour(value), style = NumberStyle.stat)
                IconButton({ onChange((value + 1) % 24) }) { Icon(painterResource(R.drawable.ic_expand_less), stringResource(R.string.pr_later)) }
            }
        }
    }
}

/** Czytelna nazwa wykrytego ustawienia systemowego. */
@Composable
private fun settingName(key: String) = when (pl.batterylens.privileged.displaySettings[key.substringAfter('/')]?.role) {
    "rate", "rate_mode" -> stringResource(R.string.set_rate)
    "timeout" -> stringResource(R.string.set_timeout)
    "aod" -> stringResource(R.string.set_aod)
    "brightness" -> stringResource(R.string.set_brightness)
    else -> key
}

/** Wybór aplikacji użytkownika (bez chronionych) do reguł. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AppPickerSheet(vm: LensModel, exclude: Set<String>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    val apps by vm.apps.collectAsState()
    var query by remember { mutableStateOf("") }
    val list = remember(apps, query, exclude) {
        apps.filter { !it.system && !it.protected && it.pkg !in exclude && (query.isBlank() || it.label.contains(query, true)) }.sortedBy { it.label.lowercase() }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.padding(horizontal = Spacing.screen)) {
            Text(stringResource(R.string.pr_pick_title), style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.height(Spacing.md))
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text(stringResource(R.string.apps_search)) },
                leadingIcon = { Icon(painterResource(R.drawable.ic_search), null) }, shape = RoundedCornerShape(Radius.pill))
            Spacer(Modifier.height(Spacing.sm))
            LazyColumn(Modifier.fillMaxWidth().heightIn(max = Size.ring * 2)) {
                items(list, key = { it.pkg }) { a ->
                    Row(Modifier.fillMaxWidth().clickable { onPick(a.pkg) }.padding(vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        AppIcon(a.pkg, Size.icon + Spacing.md); Spacer(Modifier.width(Spacing.md))
                        Text(a.label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        a.drain?.mah?.let { Text("${fmt(it, 0)} mAh", style = NumberStyle.inline, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                }
            }
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}
