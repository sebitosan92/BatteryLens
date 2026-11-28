package pl.batterylens.ui.screens

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import pl.batterylens.R
import pl.batterylens.privileged.grantNames
import pl.batterylens.ui.theme.*
import rikka.shizuku.Shizuku

const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"

/** Etapy połączenia z Shizuku, od braku aplikacji do pełnego dostępu. */
enum class ShizukuStage { NotInstalled, NotRunning, NoPermission, Connected }

fun shizukuStage(c: Context): ShizukuStage {
    val installed = runCatching { c.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0) }.isSuccess
    val running = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
    return when {
        running && runCatching { !Shizuku.isPreV11() && Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED }.getOrDefault(false) -> ShizukuStage.Connected
        running -> ShizukuStage.NoPermission
        installed -> ShizukuStage.NotRunning
        else -> ShizukuStage.NotInstalled
    }
}

/**
 * Karta połączenia z Shizuku: pokazuje bieżący etap i jeden następny krok.
 * [tick] zmienia się przy powrocie do aplikacji i zdarzeniach Shizuku, więc stan zawsze jest aktualny.
 */
@Composable
fun ShizukuCard(tick: Int, open: (Intent) -> Unit, onError: (String) -> Unit, grantAll: (List<String>) -> Unit) {
    val c = LocalContext.current
    val res = androidx.compose.ui.platform.LocalResources.current
    val stage = remember(tick) { shizukuStage(c) }
    val missing = remember(tick, stage) {
        if (stage != ShizukuStage.Connected) emptyList()
        else grantNames.filter { c.checkSelfPermission("android.permission.$it") != PackageManager.PERMISSION_GRANTED }
    }
    val b = LensTheme.battery
    val ok = stage == ShizukuStage.Connected
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(Radius.lg), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(if (ok) R.drawable.ic_check_circle else R.drawable.ic_link), null,
                    tint = if (ok) b.good else MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(Spacing.md))
                Text(stringResource(when (stage) {
                    ShizukuStage.NotInstalled -> R.string.shz_not_installed_title
                    ShizukuStage.NotRunning -> R.string.shz_not_running_title
                    ShizukuStage.NoPermission -> R.string.shz_no_permission_title
                    ShizukuStage.Connected -> R.string.shz_connected_title
                }), style = MaterialTheme.typography.titleMedium)
            }
            Text(stringResource(when (stage) {
                ShizukuStage.NotInstalled -> R.string.shz_not_installed_body
                ShizukuStage.NotRunning -> R.string.shz_not_running_body
                ShizukuStage.NoPermission -> R.string.shz_no_permission_body
                ShizukuStage.Connected -> if (missing.isEmpty()) R.string.shz_connected_body else R.string.shz_connected_missing
            }), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val shizukuApp = c.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
            when (stage) {
                ShizukuStage.NotInstalled -> Button({ open(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/"))) }) {
                    Text(stringResource(R.string.shz_get))
                }
                ShizukuStage.NotRunning -> Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Button({ shizukuApp?.let(open) }) { Text(stringResource(R.string.shz_open)) }
                    OutlinedButton({ open(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)) }) { Text(stringResource(R.string.shz_dev_options)) }
                }
                ShizukuStage.NoPermission -> Button({
                    runCatching { Shizuku.requestPermission(5) }.onFailure { onError(res.getString(R.string.shz_request_failed)) }
                }) { Text(stringResource(R.string.shz_connect)) }
                ShizukuStage.Connected -> if (missing.isNotEmpty()) Button({ grantAll(missing) }) {
                    Text(stringResource(R.string.shz_grant, missing.size))
                }
            }
        }
    }
}
