package pl.batterylens.domain

import org.junit.Assert.*
import org.junit.Test
import pl.batterylens.data.Sample
import java.time.LocalDateTime
import java.time.ZoneId

class ReportsTest {
    private val zone = ZoneId.of("Europe/Warsaw")
    private fun at(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 11, d, h, m).atZone(zone).toInstant().toEpochMilli()
    private fun s(t: Long, level: Int, screen: Boolean = false, charging: Boolean = false, app: String? = null, ma: Double = -300.0) =
        Sample(t, level, ma, ma, 4000, 30.0, level * 50_000L, 0, charging, screen, false, 0, false, app)

    @Test fun lastNightBeforeAndAfterMorning() {
        val w = lastNight(at(29, 9), 22, 7, zone)
        assertEquals(at(28, 22), w.start); assertEquals(at(29, 7), w.end)
        val early = lastNight(at(29, 3), 22, 7, zone)
        assertEquals(at(27, 22), early.start); assertEquals(at(28, 7), early.end)
    }

    @Test fun nightReportComparesWithUsual() {
        val w = Window(at(28, 22), at(29, 7))
        val r = nightReport(listOf(s(at(28, 22), 80), s(at(29, 2), 77), s(at(29, 6, 50), 71)), w, listOf(2.0, 2.2, 1.8))!!
        assertEquals(9, r.dropPct)
        assertEquals(1.0, r.pctPerHour, 0.05)
        assertEquals(-1, r.comparison)
        assertFalse(r.charged)
    }

    @Test fun nightWithChargingIsMarked() {
        val w = Window(at(28, 22), at(29, 7))
        val r = nightReport(listOf(s(at(28, 22), 40), s(at(29, 1), 70, charging = true), s(at(29, 6), 100, charging = true)), w, emptyList())!!
        assertTrue(r.charged); assertNull(r.comparison)
    }

    @Test fun shortCoverageGivesNoReport() {
        assertNull(nightReport(listOf(s(at(29, 6), 70), s(at(29, 6, 30), 69)), Window(at(28, 22), at(29, 7)), emptyList()))
    }

    @Test fun periodStatsCountScreenDischargeAndTopApp() {
        val w = Window(at(29, 0), at(29, 23))
        val samples = (0 until 60).map { i -> s(at(29, 12) + i * 60_000L, 80 - i / 10, screen = true, app = if (i < 40) "tiktok" else "chrome") }
        val p = periodStats(samples, w)
        assertEquals(59 * 60_000L, p.screenMs)
        assertEquals(5, p.dischargePct)
        assertEquals("tiktok", p.topApp)
    }

    @Test fun dayWindowsCoverLastDays() {
        val ws = dayWindows(at(29, 15), 7, zone)
        assertEquals(7, ws.size)
        assertEquals(at(23, 0), ws.first().start)
        assertEquals(at(29, 15), ws.last().end)
    }
}
