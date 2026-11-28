package pl.batterylens.domain

import org.junit.Assert.*
import org.junit.Test
import pl.batterylens.data.Sample
import pl.batterylens.ui.theme.DrainLevel

class HomeLogicTest {
    private fun s(time: Long, level: Int, charge: Long?, ma: Double?, charging: Boolean = false) =
        Sample(time, level, ma, ma, 4000, 30.0, charge, 0, charging, false, false, 0, false, null)

    @Test fun drainFromChargeCounterIncludesLongSleepGaps() {
        // 2 h snu bez próbek: spadek o 100 mAh → średnio 50 mA, mimo że chwilowy prąd był 400 mA.
        val h = listOf(s(0, 50, 2_500_000, -400.0), s(7_200_000, 48, 2_400_000, -400.0))
        assertEquals(50.0, historicalDrainMa(h, 7_200_000)!!, 0.01)
        val r = estimateRuntime(h.last(), h)!!
        assertTrue(r.fromHistory); assertFalse(r.charging)
        assertEquals(48 * 60L, r.minutes) // 2400 mAh / 50 mA = 48 h
    }
    @Test fun tooLittleHistoryFallsBackToCurrent() {
        val now = s(600_000, 50, 2_000_000, -500.0)
        val r = estimateRuntime(now, listOf(s(0, 50, 2_010_000, -500.0), now))!!
        assertFalse(r.fromHistory)
        assertEquals(240L, r.minutes) // 2000 mAh / 500 mA = 4 h
    }
    @Test fun chargingPeriodsAreExcludedAndChargeEstimated() {
        val h = listOf(s(0, 40, 2_000_000, 1000.0, true), s(3_600_000, 60, 3_000_000, 1000.0, true))
        assertNull(historicalDrainMa(h, 3_600_000))
        val r = estimateRuntime(h.last(), h)!!
        assertTrue(r.charging)
        assertEquals(120L, r.minutes) // pojemność 5000 mAh, brakuje 2000 mAh przy 1000 mA
    }
    @Test fun noCurrentNoEstimate() { assertNull(estimateRuntime(s(0, 50, 2_000_000, null), emptyList())) }

    private val ok = DeviceStatus(70, false, 30.0, 40, 85, monitorOn = true, monitorStale = false, exempt = true,
        notifications = true, usageAccess = true, shizuku = true, updateVersion = null)

    @Test fun healthyDeviceHasNoSuggestions() { assertTrue(suggestions(ok).isEmpty()) }
    @Test fun criticalFirstAndLimited() {
        val list = suggestions(ok.copy(temp = 44.0, monitorOn = false, exempt = false, usageAccess = false, shizuku = false, level = 10))
        assertEquals(4, list.size)
        assertEquals(DrainLevel.Critical, list[0].severity); assertEquals(DrainLevel.Critical, list[1].severity)
        assertEquals(listOf("hot", "low", "monitor", "exempt"), list.map { it.id })
    }
    @Test fun staleMonitorOnlyWhenEnabled() {
        assertEquals(listOf("stale"), suggestions(ok.copy(monitorStale = true)).map { it.id })
        assertEquals(listOf("monitor"), suggestions(ok.copy(monitorOn = false, monitorStale = true)).map { it.id })
    }
}
