package pl.batterylens.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import pl.batterylens.AppSettings
import pl.batterylens.BuildConfig
import pl.batterylens.R
import pl.batterylens.ThemeMode
import pl.batterylens.domain.Profiles
import pl.batterylens.lens
import pl.batterylens.monitor.NightReportWorker
import pl.batterylens.ui.LensModel
import pl.batterylens.ui.UpdateSection
import pl.batterylens.ui.components.*
import pl.batterylens.ui.theme.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(vm: LensModel, inset: PaddingValues, back: () -> Unit, open: (Intent) -> Unit, showGuide: () -> Unit) {
    val c = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val look by AppSettings.look(c).collectAsState()
    var nightReport by remember { mutableStateOf(AppSettings.nightReport(c)) }
    var retention by remember { mutableIntStateOf(AppSettings.retentionDays(c)) }
    var clear by remember { mutableStateOf(false) }
    val csv = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { it?.let { u -> vm.export(u, false) } }
    val json = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let { u -> vm.export(u, true) } }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(inset).padding(horizontal = Spacing.screen)) {
        Spacer(Modifier.height(Spacing.md))
        IconButton(back, Modifier.offset(x = -Spacing.md)) {
            Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.back), Modifier.rotate(180f))
        }
        Text(stringResource(R.string.st_title), style = MaterialTheme.typography.headlineLarge)

        // Wygląd.
        SectionHeader(stringResource(R.string.st_look))
        GroupCard {
            Column(Modifier.padding(Spacing.lg)) {
                Text(stringResource(R.string.st_mode), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(Spacing.sm))
                val modes = listOf(ThemeMode.System to R.string.st_mode_system, ThemeMode.Dark to R.string.st_mode_dark, ThemeMode.Light to R.string.st_mode_light)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { i, (m, label) ->
                        SegmentedButton(look.mode == m, { AppSettings.setMode(c, m) }, SegmentedButtonDefaults.itemShape(i, modes.size), icon = {}) { Text(stringResource(label)) }
                    }
                }
                Spacer(Modifier.height(Spacing.lg))
                Text(stringResource(R.string.st_colors), style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(Spacing.sm))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    listOf(Palette.Midnight to (R.string.st_pal_midnight to listOf(Color(0xFF6FE3F2), Color(0xFF10151C))),
                        Palette.Graphite to (R.string.st_pal_graphite to listOf(Color(0xFFC8F169), Color(0xFF151614))),
                        Palette.Dynamic to (R.string.st_pal_dynamic to listOf(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.secondaryContainer)),
                    ).forEach { (p, info) ->
                        val sel = look.palette == p
                        Surface(
                            Modifier.weight(1f).clip(RoundedCornerShape(Radius.md)).clickable { AppSettings.setPalette(c, p) }
                                .semantics { role = Role.RadioButton; selected = sel },
                            shape = RoundedCornerShape(Radius.md), color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = if (sel) BorderStroke(Spacing.xxs, MaterialTheme.colorScheme.primary) else null,
                        ) {
                            Column(Modifier.padding(Spacing.md), horizontalAlignment = Alignment.CenterHorizontally) {
                                Row { info.second.forEach { col -> Box(Modifier.size(Spacing.xl).clip(CircleShape).background(col)) } }
                                Spacer(Modifier.height(Spacing.sm))
                                Text(stringResource(info.first), style = MaterialTheme.typography.labelMedium, maxLines = 1)
                            }
                        }
                    }
                }
            }
        }

        // Powiadomienia i raporty.
        SectionHeader(stringResource(R.string.st_notifications))
        GroupCard {
            ActionRow(R.drawable.ic_nightlight, stringResource(R.string.st_night_report), stringResource(R.string.st_night_report_body),
                trailing = { Switch(nightReport, null) }) {
                nightReport = !nightReport; AppSettings.setNightReport(c, nightReport)
                vm.task { if (nightReport) { val pr = Profiles(c); NightReportWorker.schedule(c, pr.get(pr.active()).nightEnd) } else NightReportWorker.cancel(c) }
            }
            RowDivider()
            ActionRow(R.drawable.ic_notifications, stringResource(R.string.st_channels), stringResource(R.string.st_channels_body)) {
                open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName))
            }
        }

        // Dane.
        SectionHeader(stringResource(R.string.st_data))
        GroupCard {
            Column(Modifier.padding(Spacing.lg)) {
                Text(stringResource(R.string.st_retention), style = MaterialTheme.typography.labelLarge)
                Text(stringResource(R.string.st_retention_body), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(Spacing.sm))
                val opts = listOf(7, 30, 90)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    opts.forEachIndexed { i, d ->
                        SegmentedButton(retention == d, { retention = d; AppSettings.setRetentionDays(c, d) }, SegmentedButtonDefaults.itemShape(i, opts.size), icon = {}) {
                            Text(res.getQuantityString(R.plurals.st_days, d, d))
                        }
                    }
                }
            }
            RowDivider()
            ActionRow(R.drawable.ic_download, stringResource(R.string.ui_eksport_csv), stringResource(R.string.st_export_body)) { csv.launch("BatteryLens.csv") }
            RowDivider()
            ActionRow(R.drawable.ic_download, stringResource(R.string.ui_eksport_json), stringResource(R.string.st_export_body)) { json.launch("BatteryLens.json") }
            RowDivider()
            ActionRow(R.drawable.ic_delete, stringResource(R.string.st_clear), stringResource(R.string.st_clear_body), tint = LensTheme.battery.critical) { clear = true }
        }

        // Pomoc i aplikacja.
        SectionHeader(stringResource(R.string.st_about))
        GroupCard {
            ActionRow(R.drawable.ic_touch_app, stringResource(R.string.st_guide), stringResource(R.string.st_guide_body)) { showGuide() }
            RowDivider()
            ActionRow(R.drawable.ic_open_in_new, stringResource(R.string.st_project), stringResource(R.string.st_project_body)) {
                open(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.UPDATE_REPO}")))
            }
        }
        Spacer(Modifier.height(Spacing.md))
        UpdateSection(vm.updates)
        Spacer(Modifier.height(Spacing.xxl))
    }

    if (clear) ConfirmSheet(stringResource(R.string.st_clear), stringResource(R.string.st_clear_target), stringResource(R.string.st_clear_warn), null,
        onDismiss = { clear = false }, undoable = false) {
        clear = false
        vm.task {
            val end = System.currentTimeMillis() + 1
            c.lens.db.ledger().prune(end); c.lens.db.counters().prune(end)
            vm.message.value = res.getString(R.string.st_cleared)
        }
    }
}
