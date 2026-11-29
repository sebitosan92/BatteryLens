package pl.batterylens.ui.screens

import pl.batterylens.domain.Kind
import pl.batterylens.domain.ChangeState
import android.Manifest
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.TetheringInterface
import android.net.TetheringManager
import android.net.Uri
import android.nfc.NfcAdapter
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.telephony.TelephonyManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import pl.batterylens.R
import pl.batterylens.data.Change
import pl.batterylens.data.Sample
import pl.batterylens.data.oneUi
import pl.batterylens.data.usageAccess
import pl.batterylens.domain.Action
import pl.batterylens.domain.diagnosticSummary
import pl.batterylens.lens
import pl.batterylens.monitor.Monitor
import pl.batterylens.privileged.displaySettings
import pl.batterylens.ui.LensModel
import pl.batterylens.ui.UpdateSection
import pl.batterylens.ui.components.*
import pl.batterylens.ui.theme.*
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val stamp = DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale.getDefault())
private fun Long.stampText() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).format(stamp)

/** Nagłówek podstrony z przyciskiem wstecz. */
@Composable
private fun SubHeader(title: Int, back: () -> Unit) {
    Spacer(Modifier.height(Spacing.md))
    IconButton(back, Modifier.offset(x = -Spacing.md)) {
        Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.back), Modifier.rotate(180f))
    }
    Text(stringResource(title), style = MaterialTheme.typography.headlineLarge)
    Spacer(Modifier.height(Spacing.md))
}

@Composable
private fun StatusValue(ok: Boolean) {
    val b = LensTheme.battery
    Icon(painterResource(if (ok) R.drawable.ic_check_circle else R.drawable.ic_warning), null, tint = if (ok) b.good else b.high)
}

// ---------------------------------------------------------------- Dostęp i aktualizacje

@Composable
fun AccessScreen(
    vm: LensModel, tick: Int, inset: PaddingValues, back: () -> Unit, open: (Intent) -> Unit, care: (Int) -> Unit,
    refresh: () -> Unit, firstRun: Boolean, done: () -> Unit,
) {
    val c = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    val radios = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { refresh() }
    val samsung = remember { oneUi(c) }
    val usage = remember(tick) { usageAccess(c) }
    val notifications = remember(tick) { c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED }
    val exempt = remember(tick) { c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName) }
    val radio = remember(tick) { listOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.BLUETOOTH_CONNECT)
        .all { c.checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED } }
    val full = remember(tick) { shizukuStage(c) == ShizukuStage.Connected }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(inset).padding(horizontal = Spacing.screen)) {
        SubHeader(R.string.more_access, back)
        Text(stringResource(R.string.acc_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(Spacing.lg))
        ShizukuCard(tick, open, { vm.message.value = it }) { perms -> vm.task {
            perms.forEach { vm.controls.apply(Action(Kind.GRANT, it, "grant")) }
            refresh(); vm.message.value = res.getString(R.string.shz_granted)
        } }

        SectionHeader(stringResource(R.string.acc_permissions))
        GroupCard {
            ActionRow(R.drawable.ic_monitoring, stringResource(R.string.acc_usage), stringResource(R.string.acc_usage_body),
                trailing = { StatusValue(usage) }) { open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            RowDivider()
            ActionRow(R.drawable.ic_notifications, stringResource(R.string.acc_notify), stringResource(R.string.acc_notify_body),
                trailing = { StatusValue(notifications) }) {
                if (notifications) open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
                else notify.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            RowDivider()
            ActionRow(R.drawable.ic_battery_full, stringResource(R.string.acc_exempt),
                stringResource(if (exempt) R.string.acc_exempt_ok else R.string.battery_exempt_missing), trailing = { StatusValue(exempt) }) {
                if (exempt) open(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                else open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", c.packageName, null)))
            }
            if (!exempt && full) {
                RowDivider()
                ActionRow(R.drawable.ic_link, stringResource(R.string.battery_exempt_shizuku), null) {
                    vm.task { c.lens.bridge.run("cmd", "deviceidle", "whitelist", "+" + c.packageName); refresh(); vm.message.value = res.getString(R.string.battery_exempt_done) }
                }
            }
            RowDivider()
            ActionRow(R.drawable.ic_wifi, stringResource(R.string.acc_radio), stringResource(R.string.acc_radio_body), trailing = { StatusValue(radio) }) {
                radios.launch(arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.BLUETOOTH_CONNECT))
            }
        }

        if (samsung) {
            SectionHeader(stringResource(R.string.acc_samsung))
            Text(stringResource(if (exempt) R.string.samsung_sleep_exempt else R.string.samsung_sleep_help),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.sm))
            GroupCard {
                listOf(R.string.acc_sleeping to R.drawable.ic_bedtime, R.string.acc_deep to R.drawable.ic_nightlight,
                    R.string.acc_never to R.drawable.ic_check_circle).forEachIndexed { i, (label, icon) ->
                    if (i > 0) RowDivider()
                    ActionRow(icon, stringResource(label), null) { care(i) }
                }
            }
        }

        if (firstRun) {
            Spacer(Modifier.height(Spacing.xl))
            Button(done, Modifier.fillMaxWidth().heightIn(min = Size.touch + Spacing.sm), shape = RoundedCornerShape(Radius.pill)) {
                Text(stringResource(R.string.acc_done))
            }
        }
        Spacer(Modifier.height(Spacing.xxl))
    }
}

// ---------------------------------------------------------------- Dziennik zmian

private fun kindIcon(kind: String) = when (kind) {
    Kind.SCREEN -> R.drawable.ic_smartphone; Kind.RESTRICT -> R.drawable.ic_block; Kind.BUCKET -> R.drawable.ic_hourglass_top
    Kind.PACKAGE -> R.drawable.ic_toggle_off; Kind.STOP -> R.drawable.ic_stop_circle; Kind.DOZE -> R.drawable.ic_bedtime
    else -> R.drawable.ic_shield
}

@Composable
fun JournalScreen(vm: LensModel, full: Boolean, inset: PaddingValues, back: () -> Unit) {
    val c = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val log by vm.changes.collectAsState(emptyList())
    val pending = log.filter { it.previous != null && it.state != ChangeState.UNDONE && it.state != ChangeState.PENDING && !ChangeState.isError(it.state) }
    var restore by remember { mutableStateOf<List<Change>>(emptyList()) }
    val b = LensTheme.battery

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(inset).padding(horizontal = Spacing.screen)) {
        SubHeader(R.string.more_journal, back)
        Text(stringResource(R.string.jr_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (pending.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.md))
            FilledTonalButton({ restore = pending }, Modifier.fillMaxWidth().heightIn(min = Size.touch), enabled = full) {
                Icon(painterResource(R.drawable.ic_restart_alt), null, Modifier.size(Size.iconSmall)); Spacer(Modifier.width(Spacing.sm))
                Text(stringResource(R.string.jr_restore_all, pending.size))
            }
            if (!full) Text(stringResource(R.string.jr_needs_shizuku), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(Spacing.lg))
        if (log.isEmpty()) {
            Text(stringResource(R.string.ui_wykonane_zmiany_pojawia_sie_tutaj), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = Spacing.xl))
        } else GroupCard {
            log.forEachIndexed { i, ch ->
                if (i > 0) RowDivider()
                val (stateText, stateColor) = when {
                    ch.state == ChangeState.DONE -> stringResource(R.string.jr_done) to b.good
                    ch.state == ChangeState.UNDONE -> stringResource(R.string.jr_undone) to MaterialTheme.colorScheme.secondary
                    ChangeState.isError(ch.state) -> stringResource(R.string.jr_error) to b.critical
                    else -> stringResource(R.string.jr_pending) to b.moderate
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = Spacing.lg, vertical = Spacing.md), verticalAlignment = Alignment.Top) {
                    Icon(painterResource(kindIcon(ch.kind)), null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Size.icon))
                    Spacer(Modifier.width(Spacing.lg))
                    Column(Modifier.weight(1f)) {
                        Text(describe(Action(ch.kind, ch.target, ch.value)), style = MaterialTheme.typography.bodyLarge)
                        Text(ch.time.stampText() + (ch.previous?.let { " · " + res.getString(R.string.jr_was, valueLabel(c, ch.kind, ch.target, it)) } ?: ""),
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(Spacing.xs))
                        Badge(stateText, stateColor)
                        if (ChangeState.isError(ch.state)) Text(ChangeState.message(ch.state), style = MaterialTheme.typography.bodySmall, color = b.critical)
                    }
                    if (ch in pending) TextButton({ restore = listOf(ch) }, enabled = full) { Text(stringResource(R.string.ui_cofnij)) }
                }
            }
        }
        CommandLogSection()
        Spacer(Modifier.height(Spacing.xxl))
    }
    if (restore.isNotEmpty()) {
        ConfirmSheet(stringResource(R.string.jr_restore_title), res.getQuantityString(R.plurals.opt_changes, restore.size, restore.size),
            restore.joinToString("\n") { "• " + valueLabelLine(c, it) }, null, onDismiss = { restore = emptyList() }) {
            val list = restore; restore = emptyList()
            vm.task {
                val errors = list.mapNotNull { runCatching { vm.controls.undo(it) }.exceptionOrNull()?.message }
                vm.message.value = res.getString(R.string.jr_restored, list.size - errors.size, list.size) + (errors.firstOrNull()?.let { " $it" } ?: "")
            }
        }
    }
}

private fun valueLabelLine(c: Context, ch: Change) = appOrTarget(c, ch.kind, ch.target) + ": " + valueLabel(c, ch.kind, ch.target, ch.previous ?: "—")

private fun appOrTarget(c: Context, kind: String, target: String) =
    if (kind in setOf(Kind.RESTRICT, Kind.BUCKET, Kind.PACKAGE, Kind.STOP)) appLabel(c, target) else when (kind) {
        Kind.SCREEN -> when (displaySettings[target.substringAfter('/')]?.role) {
            "rate", "rate_mode" -> c.getString(R.string.set_rate); "timeout" -> c.getString(R.string.set_timeout)
            "aod" -> c.getString(R.string.set_aod); "brightness" -> c.getString(R.string.set_brightness); else -> target
        }
        Kind.DOZE -> c.getString(R.string.jr_doze); else -> target
    }

/** Wartość ustawienia słowami (np. „rzadka”, „włączony”, „30 s”). */
fun valueLabel(c: Context, kind: String, target: String, value: String): String = when (kind) {
    Kind.RESTRICT -> c.getString(if (value in setOf("ignore", "deny")) R.string.val_restricted else R.string.val_allowed)
    Kind.BUCKET -> when (value) {
        "active", "10" -> c.getString(R.string.bucket_active); "frequent", "20" -> c.getString(R.string.bucket_frequent)
        "rare", "40" -> c.getString(R.string.bucket_rare); "restricted", "45" -> c.getString(R.string.bucket_restricted)
        "5" -> c.getString(R.string.val_exempted); else -> value
    }
    Kind.PACKAGE -> c.getString(if (value.startsWith("disable")) R.string.val_disabled else R.string.val_enabled)
    Kind.DOZE -> c.getString(if (value == "force-idle") R.string.val_on else R.string.val_off)
    Kind.SCREEN -> when (displaySettings[target.substringAfter('/')]?.role) {
        "timeout" -> "${(value.toDoubleOrNull() ?: 0.0).toLong() / 1000} s"
        "rate" -> "${value.substringBefore('.')} Hz"
        "rate_mode" -> c.getString(if (value == "1") R.string.val_adaptive else R.string.val_standard)
        "aod" -> c.getString(if (value == "1") R.string.val_on else R.string.val_off)
        "brightness" -> "${(value.toDoubleOrNull() ?: 0.0).toInt() * 100 / 255}%"
        else -> value
    }
    Kind.GRANT -> c.getString(if (value == "grant") R.string.val_granted else R.string.val_revoked)
    else -> value
}

// ---------------------------------------------------------------- Bateria i sprzęt

@Composable
fun HardwareScreen(vm: LensModel, full: Boolean, inset: PaddingValues, back: () -> Unit, open: (Intent) -> Unit, startMonitor: () -> Unit, stopMonitor: () -> Unit) {
    val c = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val saved by vm.latest.collectAsState(null)
    var live by remember { mutableStateOf<Sample?>(null) }
    LaunchedEffect(Unit) { while (true) { live = withContext(Dispatchers.IO) { c.lens.meter.sample() }; delay(5000) } }
    val v = live ?: saved
    val samsung = remember { oneUi(c) }
    val meta = remember { c.getSharedPreferences("monitor", 0) }
    var monitorTick by remember { mutableIntStateOf(0) }
    val monitorOn = remember(monitorTick, saved?.time) { meta.getBoolean("enabled", false) }
    val b = LensTheme.battery
    val yes = stringResource(R.string.val_yes); val no = stringResource(R.string.val_no); val none = stringResource(R.string.hw_no_data)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(inset).padding(horizontal = Spacing.screen)) {
        SubHeader(R.string.more_hardware, back)

        SectionHeader(stringResource(R.string.hw_cell))
        GroupCard {
            InfoRow(R.drawable.ic_battery_full, stringResource(R.string.hw_level), v?.level?.let { "$it%" } ?: none)
            RowDivider()
            InfoRow(R.drawable.ic_bolt, stringResource(R.string.hw_current), v?.ma?.let { "${fmt(it, 0)} mA" } ?: none,
                supporting = if (v?.ma == null) stringResource(R.string.ui_kalibracja_pradu_wymaga_zmiany_licznika_ladunku_pozostaw_monit)
                    else stringResource(R.string.hw_current_sign))
            RowDivider()
            InfoRow(R.drawable.ic_timer, stringResource(R.string.hw_avg_current), v?.average?.let { "${fmt(it, 0)} mA" } ?: none)
            RowDivider()
            InfoRow(R.drawable.ic_bolt, stringResource(R.string.home_voltage), v?.mv?.let { "${fmt(it / 1000.0, 2)} V" } ?: none)
            RowDivider()
            InfoRow(R.drawable.ic_device_thermostat, stringResource(R.string.home_temp), v?.temp?.let { "${fmt(it, 1)} °C" } ?: none)
            RowDivider()
            InfoRow(R.drawable.ic_battery_charging_full, stringResource(R.string.hw_charge), v?.charge?.let { "${fmt(it / 1000.0, 0)} mAh" } ?: none,
                supporting = stringResource(R.string.hw_charge_body))
            val cap = v?.level?.takeIf { it >= 20 }?.let { lvl -> v.charge?.div(10.0 * lvl) }
            RowDivider()
            InfoRow(R.drawable.ic_battery_alert, stringResource(R.string.hw_capacity), cap?.let { "${fmt(it, 0)} mAh" } ?: none,
                supporting = if (Build.MODEL.startsWith("SM-S918") && cap != null) stringResource(R.string.hw_capacity_vs, fmt(cap / 50, 0))
                    else stringResource(R.string.hw_capacity_body))
            RowDivider()
            InfoRow(R.drawable.ic_restart_alt, stringResource(R.string.hw_cycles), v?.cycles?.takeIf { it > 0 }?.toString() ?: stringResource(R.string.hw_not_reported))
        }

        HealthSection(vm)

        SectionHeader(stringResource(R.string.hw_state))
        GroupCard {
            InfoRow(R.drawable.ic_eco, stringResource(R.string.hw_saver), if (v?.saver == true) yes else no)
            RowDivider()
            InfoRow(R.drawable.ic_bedtime, stringResource(R.string.hw_doze), if (v?.idle == true) yes else no, supporting = stringResource(R.string.hw_doze_body))
            RowDivider()
            val thermal = v?.thermal ?: 0
            InfoRow(R.drawable.ic_device_thermostat, stringResource(R.string.hw_thermal), stringResource(when (thermal) {
                0 -> R.string.th_none; 1 -> R.string.th_light; 2 -> R.string.th_moderate; 3 -> R.string.th_severe
                4 -> R.string.th_critical; 5 -> R.string.th_emergency; else -> R.string.th_shutdown }),
                valueColor = when { thermal >= 3 -> b.critical; thermal >= 1 -> b.high; else -> b.good })
        }

        SectionHeader(stringResource(R.string.hw_monitor))
        GroupCard {
            InfoRow(R.drawable.ic_monitoring, stringResource(R.string.hw_monitor_state), stringResource(if (monitorOn) R.string.val_on else R.string.val_off),
                supporting = saved?.let { stringResource(R.string.hw_last_sample, it.time.stampText()) } ?: stringResource(R.string.hw_no_samples))
            val checkin by vm.checkin.collectAsState()
            LaunchedEffect(full) { if (full) vm.ensureApps(true) }
            val own = checkin.apps[android.os.Process.myUid()]?.mah
            RowDivider()
            InfoRow(R.drawable.ic_eco, stringResource(R.string.hw_own_usage),
                own?.let { "${fmt(it, 1)} mAh" } ?: stringResource(if (full) R.string.hw_no_data else R.string.detail_needs_shizuku),
                supporting = own?.let { stringResource(R.string.hw_own_usage_body, fmt(it / 50.0, 2)) } ?: stringResource(R.string.hw_own_usage_hint))
            RowDivider()
            if (monitorOn) ActionRow(R.drawable.ic_stop_circle, stringResource(R.string.ui_zatrzymaj_monitor), stringResource(R.string.hw_stop_body),
                tint = b.high) { stopMonitor(); monitorTick++ }
            else ActionRow(R.drawable.ic_power_settings_new, stringResource(R.string.ui_wlacz_monitor_w_tle), stringResource(R.string.hw_start_body)) { startMonitor(); monitorTick++ }
        }

        SectionHeader(stringResource(R.string.hw_screen_radio))
        GroupCard { ConnectivityRows(c, samsung, yes, no, none) }

        SectionHeader(stringResource(R.string.hw_shortcuts))
        GroupCard {
            ActionRow(R.drawable.ic_brightness_6, stringResource(R.string.hw_display_settings), null) { open(Intent(Settings.ACTION_DISPLAY_SETTINGS)) }
            RowDivider()
            ActionRow(R.drawable.ic_eco, stringResource(R.string.ui_oszczedzanie_energii), null) { open(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) }
            if (samsung) {
                RowDivider()
                ActionRow(R.drawable.ic_shield, stringResource(R.string.ui_ochrona_baterii_i_bateria_adaptacyjna), null) {
                    val intent = listOf("com.samsung.android.lool", "com.samsung.android.sm.devicecare").firstNotNullOfOrNull(c.packageManager::getLaunchIntentForPackage)
                    open(intent ?: Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))
                }
            }
        }

        if (full) {
            var output by remember { mutableStateOf("") }
            val scope = rememberCoroutineScope()
            SectionHeader(stringResource(R.string.hw_diagnostics))
            Text(stringResource(R.string.hw_diagnostics_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.sm))
            GroupCard {
                listOf("power" to R.string.dg_power, "deviceidle" to R.string.dg_idle, "alarm" to R.string.dg_alarm,
                    "jobscheduler" to R.string.dg_jobs, "thermalservice" to R.string.dg_thermal).forEachIndexed { i, (svc, label) ->
                    if (i > 0) RowDivider()
                    ActionRow(R.drawable.ic_memory, stringResource(label), null) {
                        scope.launch { output = runCatching { diagnosticSummary(svc, c.lens.bridge.run("dumpsys", svc), res.getString(R.string.dg_unknown)) }.getOrElse { it.message.orEmpty() } }
                    }
                }
            }
            if (output.isNotEmpty()) {
                Spacer(Modifier.height(Spacing.md))
                Surface(shape = RoundedCornerShape(Radius.md), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Text(output, style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), modifier = Modifier.padding(Spacing.md))
                }
            }
        }
        Spacer(Modifier.height(Spacing.xxl))
    }
}

/** Stan ekranu i radiów (dawny moduł „Sprzęt”), opisany słowami. */
@Composable
private fun ConnectivityRows(c: Context, samsung: Boolean, yes: String, no: String, none: String) {
    val phoneOk = c.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED
    val btOk = c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    var network by remember { mutableStateOf<String?>(null) }
    DisposableEffect(phoneOk) {
        val tm = c.getSystemService(TelephonyManager::class.java)
        val cb = object : TelephonyCallback(), TelephonyCallback.DisplayInfoListener {
            override fun onDisplayInfoChanged(info: TelephonyDisplayInfo) {
                network = when {
                    info.networkType == TelephonyManager.NETWORK_TYPE_NR || info.overrideNetworkType in listOf(3, 4, 5) -> "5G"
                    info.networkType == TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
                    else -> c.getString(R.string.hw_net_other)
                }
            }
        }
        if (phoneOk) runCatching { tm.registerTelephonyCallback(c.mainExecutor, cb) }
        onDispose { if (phoneOk) runCatching { tm.unregisterTelephonyCallback(cb) } }
    }
    val hotspot = if (Build.VERSION.SDK_INT >= 36) hotspotState(c) else null
    val hz = remember { c.display.mode.refreshRate }
    val brightness = remember { Settings.System.getInt(c.contentResolver, Settings.System.SCREEN_BRIGHTNESS, -1) }
    val location = remember { c.getSystemService(LocationManager::class.java).isLocationEnabled }
    val nfc = remember { NfcAdapter.getDefaultAdapter(c)?.isEnabled }
    val bluetooth = remember(btOk) { if (btOk) runCatching { c.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled }.getOrNull() else null }
    val signal = remember { runCatching { c.getSystemService(TelephonyManager::class.java).signalStrength?.level }.getOrNull() }
    val aod = remember(samsung) {
        if (!samsung) null else displaySettings.entries.firstOrNull { it.value.role == "aod" }?.key?.let {
            Settings.System.getString(c.contentResolver, it) ?: Settings.Secure.getString(c.contentResolver, it)
        }
    }
    InfoRow(R.drawable.ic_speed, stringResource(R.string.hw_hz), "${fmt(hz.toDouble(), 0)} Hz")
    RowDivider()
    InfoRow(R.drawable.ic_brightness_6, stringResource(R.string.set_brightness), if (brightness >= 0) "${brightness * 100 / 255}%" else none)
    if (aod != null) { RowDivider(); InfoRow(R.drawable.ic_visibility_off, stringResource(R.string.set_aod), if (aod == "1") yes else no) }
    RowDivider()
    InfoRow(R.drawable.ic_location_on, stringResource(R.string.hw_location), if (location) yes else no)
    RowDivider()
    InfoRow(R.drawable.ic_touch_app, "NFC", when (nfc) { true -> yes; false -> no; null -> none })
    RowDivider()
    InfoRow(R.drawable.ic_wifi, stringResource(R.string.hw_mobile), network ?: if (phoneOk) none else stringResource(R.string.hw_needs_permission),
        supporting = signal?.let { stringResource(R.string.hw_signal, it) })
    RowDivider()
    InfoRow(R.drawable.ic_link, "Bluetooth", when (bluetooth) { true -> yes; false -> no; null -> if (btOk) none else stringResource(R.string.hw_needs_permission) })
    RowDivider()
    InfoRow(R.drawable.ic_wifi, stringResource(R.string.hw_hotspot), when (hotspot) { true -> yes; false -> no; null -> none })
}

/** Stan hotspotu Wi-Fi; API dostępne od Androida 16 (36). */
@androidx.annotation.RequiresApi(36)
@Composable
private fun hotspotState(c: Context): Boolean? {
    var hotspot by remember { mutableStateOf<Boolean?>(null) }
    DisposableEffect(Unit) {
        val tm = c.getSystemService(TetheringManager::class.java)
        val cb = object : TetheringManager.TetheringEventCallback {
            override fun onTetheredInterfacesChanged(interfaces: Set<TetheringInterface>) { hotspot = interfaces.any { it.type == TetheringManager.TETHERING_WIFI } }
        }
        val ok = runCatching { tm.registerTetheringEventCallback(c.mainExecutor, cb) }.isSuccess
        onDispose { if (ok) runCatching { tm.unregisterTetheringEventCallback(cb) } }
    }
    return hotspot
}
