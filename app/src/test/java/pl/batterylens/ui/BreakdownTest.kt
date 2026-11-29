package pl.batterylens.ui

import org.junit.Assert.*
import org.junit.Test
import pl.batterylens.ui.screens.breakdown
import pl.batterylens.ui.screens.formatBytes
import pl.batterylens.ui.screens.formatMs
import pl.batterylens.ui.screens.wakelockName

/** Rozbicie zużycia aplikacji ma być czytelne: bez zer, z jednostkami i nazwami zamiast surowych tagów. */
class BreakdownTest {
    @Test fun formatsUnits() {
        assertEquals("984 ms", formatMs(984))
        assertEquals("12 min", formatMs(12 * 60_000L + 5_000))
        assertEquals("2 h 5 min", formatMs(2 * 3_600_000L + 5 * 60_000))
        assertTrue(formatBytes(336_780_964).endsWith("MB"))
    }
    @Test fun readableItemsWithoutZerosOrRawTags() {
        val items = breakdown(listOf(
            "Ekran · 131.0 mAh",
            "Wakelock GOOGLE_C2DM · 984 ms (częściowy)",
            "Wakelock AudioMix · 0 ms (częściowy)",
            "Sieć RX/TX [B] · komórkowa 336780964/8258893, Wi-Fi 0/0, Bluetooth 0/0",
            "CPU użytkownik / jądro · 20 / 12 ms",
        ))
        assertEquals(listOf("Ekran", "Sieć komórkowa", "CPU", "Powiadomienia push (Google)"), items.map { it.title })
        assertFalse(items.any { it.title.contains("RX/TX") || it.value == "0 ms" })
        assertEquals("984 ms", items.last().value)
    }
    @Test fun onlyTopFiveWakelocks() {
        val items = breakdown((1..8).map { "Wakelock tag$it · ${it * 1000} ms (częściowy)" })
        assertEquals(5, items.size)
        assertEquals("8,0 s", items.first().value)
    }
    @Test fun knownWakelockNames() {
        assertEquals("Wyświetlanie powiadomienia", wakelockName("NotificationManagerService:post:com.x"))
        assertEquals("Wakelock aplikacji", wakelockName("custom_tag_42"))
    }
}
