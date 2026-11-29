package pl.batterylens.ui

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import pl.batterylens.R
import pl.batterylens.ui.components.*
import pl.batterylens.ui.design.HomeMock
import pl.batterylens.ui.design.MockData
import pl.batterylens.ui.theme.*

/**
 * Zrzuty ekranu w trybie jasnym i ciemnym (Roborazzi).
 * Nagranie wzorców: `gradlew recordRoborazziDebug`, porównanie: `gradlew verifyRoborazziDebug`.
 */
@RunWith(AndroidJUnit4::class)
@Config(application = Application::class, qualifiers = "pl-w412dp-h915dp-xxhdpi")
class ScreenshotTest {
    private val discharging = MockData(72, -486.0, -1880.0, 31.4, false)
    private val charging = MockData(54, 1890.0, 7950.0, 36.8, true)

    private fun shot(name: String, dark: Boolean, content: @Composable () -> Unit) =
        captureRoboImage("src/test/screenshots/${name}_${if (dark) "dark" else "light"}.png") {
            BatteryLensTheme(Palette.Midnight, dark = dark) { content() }
        }

    @Test fun homeDark() = shot("home", true) { HomeMock(discharging) }
    @Test fun homeLight() = shot("home", false) { HomeMock(discharging) }
    @Test fun homeChargingDark() = shot("home_charging", true) { HomeMock(charging) }
    @Test fun componentsDark() = shot("components", true) { Gallery() }
    @Test fun componentsLight() = shot("components", false) { Gallery() }

    @Composable
    private fun Gallery() {
        Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
            SectionHeader("Sekcja")
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
                StatCard("Moc", "1,88", "W", Modifier.weight(1f))
                StatCard("Temperatura", "41,2", "°C", Modifier.weight(1f), accent = LensTheme.battery.critical, supporting = "Wysoka")
            }
            SuggestionCard("Allegro budzi telefon w nocy", "42 wybudzenia · 18 min", DrainLevel.High, "Ogranicz", {})
            SuggestionCard("Połącz Shizuku", "Odblokuje zużycie aplikacji", DrainLevel.Good, null, {})
            GroupCard {
                InfoRow(R.drawable.ic_wifi, "Sieć komórkowa", "329,1 MB", supporting = "↓ 321,2 MB  ↑ 7,9 MB")
                RowDivider()
                ActionRow(R.drawable.ic_block, "Ogranicz tło", "Blokuje działanie w tle", tint = LensTheme.battery.moderate) {}
            }
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                Badge("Wakelocki", LensTheme.battery.high); Badge("Tło", LensTheme.battery.moderate); Badge("Chroniona", LensTheme.battery.good)
            }
            ShareBar(0.62f, MaterialTheme.colorScheme.primary)
        }
    }
}
