package pl.batterylens.ui.design

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import pl.batterylens.ui.components.*
import pl.batterylens.ui.theme.*
import java.util.Locale

/** Dane dla makiety Pulpitu (w laboratorium pochodzą z prawdziwego miernika). */
data class MockData(val level: Int?, val ma: Double?, val mw: Double?, val temp: Double?, val charging: Boolean)

/**
 * Makieta nowego Pulpitu do wyboru kierunku wizualnego (Etap 1).
 * Duży nagłówek u góry (styl One UI), wskaźnik, statystyki, sugestie i akcja w zasięgu kciuka.
 */
@Composable
fun HomeMock(data: MockData, modifier: Modifier = Modifier) {
    val b = LensTheme.battery
    Scaffold(
        modifier,
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Button(
                    onClick = {},
                    modifier = Modifier.navigationBarsPadding().fillMaxWidth().padding(horizontal = Spacing.screen, vertical = Spacing.md).heightIn(min = Size.touch + Spacing.sm),
                    shape = RoundedCornerShape(Radius.pill),
                ) { Text("Optymalizuj · 3 zmiany", style = MaterialTheme.typography.titleSmall) }
            }
        },
    ) { inner ->
        Column(
            Modifier.fillMaxSize().padding(inner).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.screen),
        ) {
            Spacer(Modifier.height(Spacing.xxl))
            Text("Pulpit", style = MaterialTheme.typography.headlineLarge)
            Text("Profil: Zrównoważony · monitor aktywny", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(Spacing.xl))
            BatteryRing(data.level, data.charging, if (data.charging) "Ładowanie" else "Rozładowanie",
                Modifier.align(Alignment.CenterHorizontally))
            Text(if (data.charging) "1 h 5 min do pełna" else "Ok. 9 h 40 min pracy",
                style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(Spacing.xl))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                StatCard("Moc", data.mw?.let { fmt(kotlin.math.abs(it) / 1000, 2) } ?: "—", "W", Modifier.weight(1f),
                    accent = if (data.charging) b.charging else b.moderate)
                StatCard("Prąd", data.ma?.let { fmt(kotlin.math.abs(it), 0) } ?: "—", "mA", Modifier.weight(1f),
                    accent = if (data.charging) b.charging else b.moderate)
            }
            Spacer(Modifier.height(Spacing.md))
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                StatCard("Temperatura", data.temp?.let { fmt(it, 1) } ?: "—", "°C", Modifier.weight(1f),
                    accent = if ((data.temp ?: 0.0) >= 40) b.high else b.good, supporting = "W normie")
                StatCard("Głęboki sen", "87", "%", Modifier.weight(1f), accent = b.good, supporting = "Ostatnia noc")
            }
            SectionHeader("Sugestie") { TextButton({}) { Text("Wszystkie") } }
            Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                SuggestionCard("Allegro budzi telefon w nocy", "42 wybudzenia · 18 min wakelocków", DrainLevel.High, "Ogranicz", {})
                SuggestionCard("Ekran 120 Hz przy niskiej baterii", "Profil Noc może przełączyć na 60 Hz", DrainLevel.Moderate, "Ustaw", {})
            }
            SectionHeader("Największe zużycie")
            listOf(Triple("Instagram", 0.62f, "312 mAh"), Triple("Mapy Google", 0.35f, "176 mAh"), Triple("Ekran", 0.22f, "110 mAh")).forEach { (name, f, v) ->
                Row(Modifier.fillMaxWidth().padding(vertical = Spacing.sm), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row { Text(name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f)); Text(v, style = NumberStyle.inline) }
                        Spacer(Modifier.height(Spacing.xs))
                        ShareBar(f, MaterialTheme.colorScheme.primary)
                    }
                }
            }
            Spacer(Modifier.height(Spacing.xl))
        }
    }
}

private fun fmt(v: Double, digits: Int) = String.format(Locale.forLanguageTag("pl"), "%.${digits}f", v)

private val sample = MockData(72, -486.0, -1880.0, 31.4, false)

@Preview(name = "A · Grafit ciemny", widthDp = 412, heightDp = 915)
@Composable private fun PreviewGraphite() = BatteryLensTheme(Palette.Graphite, dark = true) { HomeMock(sample) }
@Preview(name = "B · Północ ciemny", widthDp = 412, heightDp = 915)
@Composable private fun PreviewMidnight() = BatteryLensTheme(Palette.Midnight, dark = true) { HomeMock(sample) }
@Preview(name = "A · Grafit jasny", widthDp = 412, heightDp = 915)
@Composable private fun PreviewGraphiteLight() = BatteryLensTheme(Palette.Graphite, dark = false) { HomeMock(sample) }
@Preview(name = "B · Północ jasny", widthDp = 412, heightDp = 915)
@Composable private fun PreviewMidnightLight() = BatteryLensTheme(Palette.Midnight, dark = false) { HomeMock(sample) }
