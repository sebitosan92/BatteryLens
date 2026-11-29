package pl.batterylens.monitor

import android.content.Context
import android.graphics.drawable.Icon
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.*
import androidx.glance.action.clickable
import androidx.glance.appwidget.*
import androidx.glance.action.actionStartActivity
import androidx.glance.color.ColorProvider as DayNight
import androidx.glance.layout.*
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import pl.batterylens.R
import pl.batterylens.data.Sample
import pl.batterylens.domain.estimateRuntime
import pl.batterylens.lens
import pl.batterylens.ui.MainActivity
import pl.batterylens.ui.screens.duration
import pl.batterylens.ui.screens.fmt
import pl.batterylens.ui.theme.darkBatteryColors
import pl.batterylens.ui.theme.lightBatteryColors
import pl.batterylens.ui.theme.midnightDark
import pl.batterylens.ui.theme.midnightLight
import kotlin.math.abs

private val widgetColors = ColorProviders(light = midnightLight, dark = midnightDark)

/** Dane widżetu wyliczone z ostatnich pomiarów monitora. */
private data class WidgetData(val sample: Sample?, val runtime: String?, val profile: String, val monitorOn: Boolean)

/** Widżet w stylu aplikacji: poziom, pasek, moc, temperatura, czas pracy i profil. Mały rozmiar pokazuje samo podsumowanie. */
class LensWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(DpSize(110.dp, 48.dp), DpSize(250.dp, 110.dp)))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val meta = context.getSharedPreferences("monitor", 0)
        val now = System.currentTimeMillis()
        val history = runCatching { context.lens.db.ledger().history(now - 86_400_000) }.getOrDefault(emptyList())
        val last = history.lastOrNull()
        val runtime = last?.let { estimateRuntime(it, history) }?.let {
            context.getString(if (it.charging) R.string.home_full_in else R.string.home_left, duration(it.minutes))
        }
        val data = WidgetData(last, runtime, meta.getString("profile", null)?.let { context.getString(pl.batterylens.domain.profileLabel(it)) } ?: context.getString(R.string.app_name),
            meta.getBoolean("enabled", false))
        provideContent { GlanceTheme(widgetColors) { WidgetContent(context, data) } }
    }
}

@Composable
private fun WidgetContent(c: Context, d: WidgetData) {
    val size = LocalSize.current
    val s = d.sample
    val colors = GlanceTheme.colors
    val accent = when {
        s == null -> colors.primary
        s.charging -> DayNight(day = lightBatteryColors.charging, night = darkBatteryColors.charging)
        (s.level ?: 100) <= 15 -> DayNight(day = lightBatteryColors.critical, night = darkBatteryColors.critical)
        (s.level ?: 100) <= 30 -> DayNight(day = lightBatteryColors.high, night = darkBatteryColors.high)
        else -> colors.primary
    }
    Box(
        GlanceModifier.fillMaxSize().cornerRadius(24.dp).background(colors.surface)
            .clickable(actionStartActivity<MainActivity>()).padding(horizontal = 16.dp, vertical = 12.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (s == null) {
            Column {
                Text(c.getString(R.string.app_name), style = TextStyle(color = colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 16.sp))
                Text(c.getString(R.string.widget_empty), style = TextStyle(color = colors.onSurfaceVariant, fontSize = 13.sp))
            }
            return@Box
        }
        val power = s.mw?.let { "${fmt(abs(it) / 1000, 2)} W" }
        val temp = s.temp?.let { "${fmt(it, 1)} °C" }
        if (size.height < 100.dp) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${s.level ?: "—"}%", style = TextStyle(color = colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 26.sp))
                Spacer(GlanceModifier.width(10.dp))
                Column {
                    Text(c.getString(if (s.charging) R.string.home_charging else R.string.home_discharging),
                        style = TextStyle(color = accent, fontWeight = FontWeight.Medium, fontSize = 13.sp))
                    Text(listOfNotNull(power, temp).joinToString(" · "), style = TextStyle(color = colors.onSurfaceVariant, fontSize = 12.sp))
                }
            }
        } else {
            Column(GlanceModifier.fillMaxWidth()) {
                Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
                    Text("${s.level ?: "—"}%", style = TextStyle(color = colors.onSurface, fontWeight = FontWeight.Bold, fontSize = 40.sp))
                    Spacer(GlanceModifier.width(12.dp))
                    Column(GlanceModifier.defaultWeight().padding(bottom = 6.dp)) {
                        Text(c.getString(if (s.charging) R.string.home_charging else R.string.home_discharging),
                            style = TextStyle(color = accent, fontWeight = FontWeight.Medium, fontSize = 14.sp))
                        d.runtime?.let { Text(it, style = TextStyle(color = colors.onSurfaceVariant, fontSize = 12.sp), maxLines = 1) }
                    }
                }
                Spacer(GlanceModifier.height(8.dp))
                LinearProgressIndicator(progress = (s.level ?: 0) / 100f, modifier = GlanceModifier.fillMaxWidth().height(6.dp),
                    color = accent, backgroundColor = colors.surfaceVariant)
                Spacer(GlanceModifier.height(10.dp))
                Row(GlanceModifier.fillMaxWidth()) {
                    Stat(c.getString(R.string.home_power), power ?: "—", GlanceModifier.defaultWeight())
                    Stat(c.getString(R.string.home_temp), temp ?: "—", GlanceModifier.defaultWeight())
                    Stat(c.getString(R.string.widget_profile), d.profile, GlanceModifier.defaultWeight())
                }
            }
        }
    }
}

@Composable
private fun Stat(label: String, value: String, modifier: GlanceModifier) {
    Column(modifier) {
        Text(label, style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp), maxLines = 1)
        Text(value, style = TextStyle(color = GlanceTheme.colors.onSurface, fontWeight = FontWeight.Medium, fontSize = 14.sp), maxLines = 1)
    }
}

class LensWidgetReceiver : GlanceAppWidgetReceiver() { override val glanceAppWidget = LensWidget() }

/** Kafelek szybkich ustawień: poziom i moc, aktywny gdy monitor działa; dotknięcie otwiera aplikację. */
class LensTile : TileService() {
    override fun onStartListening() {
        val meta = getSharedPreferences("monitor", 0)
        val running = meta.getBoolean("enabled", false)
        qsTile?.apply {
            icon = Icon.createWithResource(this@LensTile, R.drawable.ic_bolt)
            label = meta.getInt("level", -1).takeIf { it >= 0 }?.let { "$it%" } ?: getString(R.string.app_name)
            subtitle = if (running) listOfNotNull(
                meta.getFloat("mw", Float.NaN).takeIf { !it.isNaN() }?.let { "${fmt(abs(it) / 1000.0, 2)} W" },
                meta.getFloat("temp", Float.NaN).takeIf { !it.isNaN() }?.let { "${fmt(it.toDouble(), 1)} °C" },
            ).joinToString(" · ").ifEmpty { getString(R.string.chip_monitor_on) } else getString(R.string.chip_monitor_off)
            state = if (running) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            updateTile()
        }
    }
    override fun onClick() { startActivityAndCollapse(openApp()) }
}
