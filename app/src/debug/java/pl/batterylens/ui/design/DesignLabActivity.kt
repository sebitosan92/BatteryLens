package pl.batterylens.ui.design

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import pl.batterylens.lens
import pl.batterylens.ui.theme.*

/**
 * Laboratorium designu (tylko debug). Parametry intencji: palette = Graphite|Midnight|Dynamic, dark = true|false.
 * Na żywo pokazuje dane z miernika, żeby ocenić warianty na prawdziwym ekranie AMOLED.
 */
class DesignLabActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val palette = runCatching { Palette.valueOf(intent.getStringExtra("palette") ?: "") }.getOrDefault(Palette.Graphite)
        val dark = intent.getStringExtra("dark") != "false"
        enableEdgeToEdge(
            statusBarStyle = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0),
            navigationBarStyle = if (dark) SystemBarStyle.dark(0) else SystemBarStyle.light(0, 0),
        )
        setContent {
            var data by remember { mutableStateOf(MockData(null, null, null, null, false)) }
            LaunchedEffect(Unit) {
                while (true) {
                    val s = withContext(Dispatchers.IO) { lens.meter.sample() }
                    data = MockData(s.level, s.ma, s.mw, s.temp, s.charging)
                    delay(5000)
                }
            }
            BatteryLensTheme(palette, dark) { HomeMock(data, Modifier.fillMaxSize()) }
        }
    }
}
