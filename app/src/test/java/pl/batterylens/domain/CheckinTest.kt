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
}
