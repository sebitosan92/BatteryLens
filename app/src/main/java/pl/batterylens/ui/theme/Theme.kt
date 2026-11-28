package pl.batterylens.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalContext

/**
 * Motyw BatteryLens. Tryb ciemny jest głównym trybem (czarne tło na AMOLED), jasny jest pełnoprawny.
 * [palette] = Dynamic bierze kolory z tapety; pozostałe to własne palety zapasowe.
 */
@Composable
fun BatteryLensTheme(
    palette: Palette = Palette.Graphite,
    dark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val scheme = when (palette) {
        Palette.Graphite -> if (dark) graphiteDark else graphiteLight
        Palette.Midnight -> if (dark) midnightDark else midnightLight
        Palette.Dynamic -> if (dark) dynamicDarkColorScheme(context).amoledBackground() else dynamicLightColorScheme(context)
    }
    CompositionLocalProvider(LocalBatteryColors provides if (dark) darkBatteryColors else lightBatteryColors) {
        MaterialTheme(colorScheme = scheme, typography = LensTypography, content = content)
    }
}

object LensTheme {
    val battery: BatteryColors @Composable get() = LocalBatteryColors.current
}
