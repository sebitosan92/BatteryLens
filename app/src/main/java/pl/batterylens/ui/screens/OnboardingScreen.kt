package pl.batterylens.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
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
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import pl.batterylens.R
import pl.batterylens.data.usageAccess
import pl.batterylens.ui.components.BatteryRing
import pl.batterylens.ui.theme.*

private enum class Step { Welcome, Notifications, Usage, Background, Shizuku, Monitor }

/**
 * Przewodnik pierwszego uruchomienia: jeden krok na ekran, ilustracja, krótkie wyjaśnienie i jedna akcja.
 * Każdy krok można pominąć; stan zgód odświeża się po powrocie z ustawień ([tick]).
 */
@Composable
fun OnboardingScreen(tick: Int, inset: PaddingValues, open: (Intent) -> Unit, startMonitor: () -> Unit, refresh: () -> Unit, finish: () -> Unit) {
    val c = LocalContext.current
    var index by rememberSaveable { mutableIntStateOf(0) }
    val step = Step.entries[index]
    val notify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { refresh() }
    val notifications = remember(tick) { c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED }
    val usage = remember(tick) { usageAccess(c) }
    val exempt = remember(tick) { c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName) }
    val monitorOn = remember(tick) { c.getSharedPreferences("monitor", 0).getBoolean("enabled", false) }
    val next: () -> Unit = { if (index < Step.entries.lastIndex) index += 1 else finish() }

    Column(Modifier.fillMaxSize().padding(inset).padding(horizontal = Spacing.screen)) {
        // Postęp i „Pomiń”.
        Row(Modifier.fillMaxWidth().padding(top = Spacing.md), verticalAlignment = Alignment.CenterVertically) {
            val progress = stringResource(R.string.ob_progress, index + 1, Step.entries.size)
            Row(Modifier.weight(1f).semantics { contentDescription = progress },
                horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Step.entries.forEachIndexed { i, _ ->
                    Box(Modifier.height(Spacing.xs).width(if (i == index) Spacing.xl else Spacing.sm).clip(RoundedCornerShape(Radius.pill))
                        .background(if (i <= index) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest))
                }
            }
            TextButton(finish) { Text(stringResource(R.string.ob_skip_all)) }
        }

        AnimatedContent(step, Modifier.weight(1f), transitionSpec = {
            (slideInHorizontally { it / 3 } + fadeIn()) togetherWith (slideOutHorizontally { -it / 3 } + fadeOut())
        }, label = "step") { s ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), horizontalAlignment = Alignment.CenterHorizontally) {
                Spacer(Modifier.height(Spacing.xxl))
                when (s) {
                    Step.Welcome -> WelcomeIllustration()
                    Step.Notifications -> Illustration(R.drawable.ic_notifications, notifications)
                    Step.Usage -> Illustration(R.drawable.ic_monitoring, usage)
                    Step.Background -> Illustration(R.drawable.ic_battery_full, exempt)
                    Step.Shizuku -> Illustration(R.drawable.ic_link, shizukuStage(c) == ShizukuStage.Connected)
                    Step.Monitor -> Illustration(R.drawable.ic_power_settings_new, monitorOn)
                }
                Spacer(Modifier.height(Spacing.xxl))
                val (title, body) = when (s) {
                    Step.Welcome -> R.string.ob_welcome_title to R.string.ob_welcome_body
                    Step.Notifications -> R.string.ob_notify_title to R.string.ob_notify_body
                    Step.Usage -> R.string.ob_usage_title to R.string.ob_usage_body
                    Step.Background -> R.string.ob_bg_title to R.string.ob_bg_body
                    Step.Shizuku -> R.string.ob_shizuku_title to R.string.ob_shizuku_body
                    Step.Monitor -> R.string.ob_monitor_title to R.string.ob_monitor_body
                }
                Text(stringResource(title), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Spacer(Modifier.height(Spacing.md))
                Text(stringResource(body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center)
                if (s == Step.Shizuku) {
                    Spacer(Modifier.height(Spacing.xl))
                    ShizukuCard(tick, open, {}) { refresh() }
                }
                Spacer(Modifier.height(Spacing.xl))
            }
        }

        // Akcja kroku i przejście dalej, w zasięgu kciuka.
        val (actionLabel, done, action) = when (step) {
            Step.Welcome -> Triple(R.string.ob_start, false) { next() }
            Step.Notifications -> Triple(R.string.ob_allow, notifications) { notify.launch(Manifest.permission.POST_NOTIFICATIONS) }
            Step.Usage -> Triple(R.string.ob_open_settings, usage) { open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) }
            Step.Background -> Triple(R.string.ob_allow, exempt) {
                open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", c.packageName, null)))
            }
            Step.Shizuku -> Triple(R.string.ob_next, false) { next() }
            Step.Monitor -> Triple(R.string.ob_monitor_start, monitorOn) { startMonitor(); refresh() }
        }
        Column(Modifier.fillMaxWidth().padding(bottom = Spacing.lg), verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            if (done || step == Step.Welcome || step == Step.Shizuku) {
                Button({ if (step == Step.Welcome || step == Step.Shizuku) action() else next() },
                    Modifier.fillMaxWidth().heightIn(min = Size.touch + Spacing.sm), shape = RoundedCornerShape(Radius.pill)) {
                    Text(stringResource(if (step == Step.Monitor && done) R.string.ob_finish else if (done) R.string.ob_next else actionLabel))
                }
            } else {
                Button(action, Modifier.fillMaxWidth().heightIn(min = Size.touch + Spacing.sm), shape = RoundedCornerShape(Radius.pill)) {
                    Text(stringResource(actionLabel))
                }
                TextButton(next, Modifier.fillMaxWidth()) { Text(stringResource(R.string.ob_later)) }
            }
        }
    }
}

/** Ilustracja kroku: ikona w kole z „oddychającą” obwódką; po spełnieniu kroku znak ✓. */
@Composable
private fun Illustration(icon: Int, done: Boolean) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val s by pulse.animateFloat(1f, 1.12f, infiniteRepeatable(tween(1400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "scale")
    val color = if (done) LensTheme.battery.good else MaterialTheme.colorScheme.primary
    Box(Modifier.size(Size.ring * 0.8f), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().scale(if (done) 1f else s).clip(CircleShape).background(color.copy(alpha = 0.10f)))
        Box(Modifier.fillMaxSize(0.72f).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
            Icon(painterResource(if (done) R.drawable.ic_check_circle else icon), null, tint = color, modifier = Modifier.size(Size.touch + Spacing.lg))
        }
    }
}

/** Powitanie: pierścień baterii, który „ładuje się” w pętli. */
@Composable
private fun WelcomeIllustration() {
    var level by remember { mutableIntStateOf(24) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(1400); level = if (level >= 96) 24 else level + 24 } }
    BatteryRing(level, charging = true, caption = stringResource(R.string.app_name), size = Size.ring * 0.9f)
}
