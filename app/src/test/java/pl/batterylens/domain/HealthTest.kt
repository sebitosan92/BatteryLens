package pl.batterylens.domain

import org.junit.Assert.*
import org.junit.Test
import pl.batterylens.data.Counter
import pl.batterylens.data.Sample
import java.time.LocalDateTime
import java.time.ZoneId

class HealthTest {
    private val zone = ZoneId.of("Europe/Warsaw")
    private fun at(d: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 11, d, h, m).atZone(zone).toInstant().toEpochMilli()
    private fun s(t: Long, level: Int, charge: Long?, charging: Boolean = false) =
        Sample(t, level, -300.0, -300.0, 4000, 30.0, charge, 0, charging, false, false, 0, false, null)

    @Test fun capacityIsMedianOfHighLevelSamples() {
        val samples = listOf(s(1, 80, 3_760_000), s(2, 70, 3_290_000), s(3, 60, 2_820_000), s(4, 50, 2_350_000), s(5, 45, 2_115_000),
            s(6, 30, 2_000_000)) // 30% pominięte
        val p = healthPoint(10, samples)!!
        assertEquals(4700.0, p.capacityMah, 0.5)
        assertEquals(5, p.samples)
        assertNull(healthPoint(10, samples.take(3)))
    }

    @Test fun chargingHabitsCountSessions() {
        val samples = listOf(
            s(at(28, 22), 30, 1), s(at(28, 22, 5), 31, 1, true), s(at(29, 6), 100, 1, true), s(at(29, 7), 99, 1),
            s(at(29, 15), 50, 1, true), s(at(29, 16), 85, 1, true), s(at(29, 16, 5), 85, 1),
        )
        val h = chargingHabits(samples, zone)
        assertEquals(2, h.sessions)
        assertEquals(40, h.avgStartLevel)
        assertEquals(92, h.avgEndLevel)
        assertEquals(0.5, h.highEndShare!!, 1e-9)
        assertEquals(1, h.overnight)
    }

    @Test fun dailyUsageSumsDeltasPerDay() {
        val rows = listOf(
            Counter(at(28, 10), 7, 1, "x", 0.0, 0, "{}"), Counter(at(28, 11), 7, 1, "x", 5.0, 0, "{}"),
            Counter(at(29, 9), 7, 1, "x", 5.0, 0, "{}"), Counter(at(29, 10), 7, 1, "x", 12.0, 0, "{}"),
            Counter(at(29, 10), 8, 1, "y", 99.0, 0, "{}"),
        )
        val days = listOf(Window(at(27, 0), at(28, 0)), Window(at(28, 0), at(29, 0)), Window(at(29, 0), at(30, 0)))
        assertEquals(listOf(null, 5.0, 7.0), dailyUsage(rows, 7, days))
    }
}
