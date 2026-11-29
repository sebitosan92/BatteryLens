package pl.batterylens

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import pl.batterylens.ui.theme.Palette

/** Tryb jasny/ciemny wybrany w Ustawieniach. */
enum class ThemeMode { System, Dark, Light }

/** Ustawienia wyglądu w pamięci, obserwowane przez motyw (zmiana działa od razu, bez restartu). */
data class LookSettings(val palette: Palette, val mode: ThemeMode)

/**
 * Proste ustawienia aplikacji (SharedPreferences): wygląd, raport nocy, przechowywanie historii.
 * Czytane także przez monitor i zadania w tle, więc nie zależą od UI.
 */
object AppSettings {
    private const val FILE = "ustawienia_aplikacji"
    private fun prefs(c: Context) = c.applicationContext.getSharedPreferences(FILE, 0)

    private var look: MutableStateFlow<LookSettings>? = null
    fun look(c: Context): StateFlow<LookSettings> = look ?: MutableStateFlow(LookSettings(
        runCatching { Palette.valueOf(prefs(c).getString("palette", null) ?: "") }.getOrDefault(Palette.Midnight),
        runCatching { ThemeMode.valueOf(prefs(c).getString("mode", null) ?: "") }.getOrDefault(ThemeMode.System),
    )).also { look = it }

    fun setPalette(c: Context, p: Palette) { prefs(c).edit().putString("palette", p.name).apply(); (look(c) as MutableStateFlow).value = look(c).value.copy(palette = p) }
    fun setMode(c: Context, m: ThemeMode) { prefs(c).edit().putString("mode", m.name).apply(); (look(c) as MutableStateFlow).value = look(c).value.copy(mode = m) }

    fun nightReport(c: Context) = prefs(c).getBoolean("nightReport", true)
    fun setNightReport(c: Context, on: Boolean) = prefs(c).edit().putBoolean("nightReport", on).apply()

    /** Ile dni przechowywać próbki i migawki (domyślnie 30, jak dotąd). */
    fun retentionDays(c: Context) = prefs(c).getInt("retention", 30)
    fun setRetentionDays(c: Context, days: Int) = prefs(c).edit().putInt("retention", days).apply()

    fun retentionMs(c: Context) = retentionDays(c) * 86_400_000L
}
