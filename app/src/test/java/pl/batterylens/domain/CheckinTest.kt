package pl.batterylens.domain

import org.junit.Assert.*
import org.junit.Test

class CheckinTest {
    @Test fun parsesCountersAndSharedUidWindow() {
        val input=requireNotNull(javaClass.getResource("/checkin.csv")).readText()
        val report=parseCheckin(input)
        assertEquals(25.0,report.awakePercent!!,0.0001)
        val app=report.apps.getValue(10231)
        assertEquals(12.75,app.mah!!,0.0001)
        assertTrue(app.details.any{it.contains("sync,calendar") && it.contains("3200 ms")})
        assertTrue(app.details.any{it.contains("3 wybudzeń")})
        assertTrue(app.details.any{it.contains("GPS")})
        assertTrue(app.details.any{it.contains("Bluetooth 12/14")})
        assertEquals(listOf("screen · 24.5 mAh"),report.hardware)
    }
    @Test fun unknownFirmwareKeepsMissingValuesAbsent() {
        val result=parseCheckin("garbage\n9,0,l,bt,3,0\n9,21,l,pwi,uid,unknown\n9,21,l,wl,\"unfinished")
        assertNull(result.awakePercent)
        assertNull(result.apps[21]?.mah)
    }
    @Test fun repeatedQuotesAndEmptyFields() {
        assertEquals(listOf("abc","a\"b","","c"),csvLine("abc,\"a\"\"b\",,c"))
    }
    @Test fun sleepStatsFromRealDevice() {
        // Linie z Galaxy S23 Ultra (One UI 9), 9,6 h na baterii.
        val r = parseCheckin("""9,0,l,bt,0,34554799,5804717,38520364,9770281,1795902272056,30425771,1675689,5000,5000000,5000000,103384
9,0,l,m,4129028,4212,1151829,1062936,17383426,0,4121004,0,240,25029574,3,25188717,1,396,4267,4474971,10,4695106,5,1163444,14227896""")
        val s = r.sleep!!
        assertEquals(34_554_799L, s.onBatteryMs)
        assertEquals(4_129_028L, s.screenOnMs)
        assertEquals(30_425_771L, s.screenOffMs)
        assertEquals(25_029_574L, s.deepIdleMs)
        assertEquals(4_474_971L, s.lightIdleMs)
        assertEquals(1_675_689L, s.awakeOffMs)
        assertTrue(s.deepIdleMs + s.lightIdleMs <= s.screenOffMs)
    }
}
