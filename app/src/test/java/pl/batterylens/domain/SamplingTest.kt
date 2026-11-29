package pl.batterylens.domain

import org.junit.Assert.*
import org.junit.Test
import pl.batterylens.data.Counter
import pl.batterylens.data.totals

class SamplingTest {
    @Test fun intervalsAdaptToState() {
        assertEquals(30_000L, sampleInterval(screen = true, charging = true, sinceOffMs = 0))
        assertEquals(60_000L, sampleInterval(screen = false, charging = true, sinceOffMs = 3_600_000))
        assertEquals(60_000L, sampleInterval(screen = false, charging = false, sinceOffMs = 14 * 60_000))
        assertEquals(180_000L, sampleInterval(screen = false, charging = false, sinceOffMs = 16 * 60_000))
    }
    @Test fun publishThrottledWhileScreenOff() {
        assertTrue(shouldPublish(true, 0))
        assertFalse(shouldPublish(false, 9 * 60_000))
        assertTrue(shouldPublish(false, 10 * 60_000))
    }
    @Test fun hourlySnapshotsStillProduceTotals() {
        val h = 3_600_000L
        val rows = listOf(
            Counter(0, 10100, 1, "app", 10.0, 1000, "{}"),
            Counter(h, 10100, 1, "app", 15.0, 3000, "{}"),
            Counter(2 * h, 10100, 1, "app", 18.0, 4000, "{}"),
        )
        val t = totals(rows, 22, 7).single()
        assertEquals(8.0, t.mah, 1e-9)
        assertEquals(3000L, t.cpu)
    }
    @Test fun newBatteryStatsWindowIsNotCounted() {
        val rows = listOf(Counter(0, 10100, 1, "app", 50.0, 0, "{}"), Counter(3_600_000, 10100, 2, "app", 5.0, 0, "{}"))
        assertTrue(totals(rows, 22, 7).isEmpty())
    }
}
