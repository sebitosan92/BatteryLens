package pl.batterylens.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Kolory stanów baterii. Każdy ma parę „on” o kontraście WCAG AA wobec swojego tła. */
@Immutable
data class BatteryColors(
    val good: Color, val onGood: Color,
    val moderate: Color, val onModerate: Color,
    val high: Color, val onHigh: Color,
    val critical: Color, val onCritical: Color,
    val charging: Color, val onCharging: Color,
)

enum class DrainLevel { Good, Moderate, High, Critical, Charging }

fun BatteryColors.of(level: DrainLevel): Color = when (level) {
    DrainLevel.Good -> good; DrainLevel.Moderate -> moderate; DrainLevel.High -> high
    DrainLevel.Critical -> critical; DrainLevel.Charging -> charging
}

val LocalBatteryColors = staticCompositionLocalOf { darkBatteryColors }

val darkBatteryColors = BatteryColors(
    good = Color(0xFF6EE7A0), onGood = Color(0xFF00391C),
    moderate = Color(0xFFFFD166), onModerate = Color(0xFF3D2E00),
    high = Color(0xFFFF9F5A), onHigh = Color(0xFF4A1E00),
    critical = Color(0xFFFF6B6B), onCritical = Color(0xFF4A0008),
    charging = Color(0xFF7CC8FF), onCharging = Color(0xFF00304D),
)
val lightBatteryColors = BatteryColors(
    good = Color(0xFF1B7F4A), onGood = Color.White,
    moderate = Color(0xFF8A6500), onModerate = Color.White,
    high = Color(0xFFB5520A), onHigh = Color.White,
    critical = Color(0xFFC62828), onCritical = Color.White,
    charging = Color(0xFF0A66B0), onCharging = Color.White,
)

/** Warianty identyfikacji do wyboru w Etapie 1. */
enum class Palette(val label: String) {
    Graphite("A · Grafit + limonka"),
    Midnight("B · Północ + cyjan"),
    Dynamic("C · Material You (tapeta)"),
}

/** Prawdziwa czerń tła (AMOLED) z tonalnymi powierzchniami kart. */
private fun amoled(
    primary: Color, onPrimary: Color, primaryContainer: Color, onPrimaryContainer: Color,
    secondary: Color, secondaryContainer: Color, onSecondaryContainer: Color, tertiary: Color, surfaceTint: Color,
    s1: Color, s2: Color, s3: Color, s4: Color, outline: Color,
) = darkColorScheme(
    primary = primary, onPrimary = onPrimary,
    primaryContainer = primaryContainer, onPrimaryContainer = onPrimaryContainer,
    secondary = secondary, secondaryContainer = secondaryContainer, onSecondaryContainer = onSecondaryContainer, tertiary = tertiary,
    background = Color.Black, onBackground = Color(0xFFECECEC),
    surface = Color.Black, onSurface = Color(0xFFECECEC),
    surfaceVariant = s2, onSurfaceVariant = Color(0xFFB8B8B8),
    surfaceContainerLowest = Color.Black, surfaceContainerLow = s1, surfaceContainer = s2,
    surfaceContainerHigh = s3, surfaceContainerHighest = s4,
    surfaceTint = surfaceTint, outline = outline, outlineVariant = s4,
    error = Color(0xFFFF6B6B), onError = Color(0xFF4A0008),
)

val graphiteDark = amoled(
    primary = Color(0xFFC8F169), onPrimary = Color(0xFF1E2D00),
    primaryContainer = Color(0xFF2E3D10), onPrimaryContainer = Color(0xFFDDF8A0),
    secondary = Color(0xFFB9C7A8), secondaryContainer = Color(0xFF2A3320), onSecondaryContainer = Color(0xFFD5E8B8), tertiary = Color(0xFF8FD9C8), surfaceTint = Color(0xFFC8F169),
    s1 = Color(0xFF0E0F0D), s2 = Color(0xFF151614), s3 = Color(0xFF1C1E1A), s4 = Color(0xFF262823),
    outline = Color(0xFF5C6055),
)
val graphiteLight = lightColorScheme(
    primary = Color(0xFF4A6400), onPrimary = Color.White,
    primaryContainer = Color(0xFFCDF36F), onPrimaryContainer = Color(0xFF141F00),
    secondary = Color(0xFF586249), secondaryContainer = Color(0xFFDCE7C8), onSecondaryContainer = Color(0xFF161E0B), tertiary = Color(0xFF386A5F),
    background = Color(0xFFF8FAF0), surface = Color(0xFFF8FAF0),
    surfaceContainerLow = Color(0xFFF2F4EA), surfaceContainer = Color(0xFFECEEE4),
    surfaceContainerHigh = Color(0xFFE6E9DE), surfaceContainerHighest = Color(0xFFE1E3D9),
)

val midnightDark = amoled(
    primary = Color(0xFF6FE3F2), onPrimary = Color(0xFF00363D),
    primaryContainer = Color(0xFF0F3440), onPrimaryContainer = Color(0xFFA6F1FB),
    secondary = Color(0xFFA9C2E0), secondaryContainer = Color(0xFF1C2B3D), onSecondaryContainer = Color(0xFFCFE3FA), tertiary = Color(0xFFC6B6FF), surfaceTint = Color(0xFF6FE3F2),
    s1 = Color(0xFF0A0D12), s2 = Color(0xFF10151C), s3 = Color(0xFF161C25), s4 = Color(0xFF1F2733),
    outline = Color(0xFF55627A),
)
val midnightLight = lightColorScheme(
    primary = Color(0xFF006876), onPrimary = Color.White,
    primaryContainer = Color(0xFFA2EEFB), onPrimaryContainer = Color(0xFF001F25),
    secondary = Color(0xFF4A6080), secondaryContainer = Color(0xFFD3E4FA), onSecondaryContainer = Color(0xFF041C33), tertiary = Color(0xFF5B4E9A),
    background = Color(0xFFF5F9FC), surface = Color(0xFFF5F9FC),
    surfaceContainerLow = Color(0xFFEFF3F7), surfaceContainer = Color(0xFFE9EEF2),
    surfaceContainerHigh = Color(0xFFE3E8ED), surfaceContainerHighest = Color(0xFFDDE3E8),
)

/** Material You z tapety, ale tło zawsze prawdziwie czarne w trybie ciemnym. */
fun ColorScheme.amoledBackground(): ColorScheme = copy(
    background = Color.Black, surface = Color.Black, surfaceContainerLowest = Color.Black,
)
