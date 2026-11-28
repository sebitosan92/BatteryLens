package pl.batterylens.domain
import org.junit.Assert.*
import org.junit.Test

class DiagnosticTest {
    @Test fun readsIdleAndPowerAcrossSpacingChanges() {
        assertEquals("mState=IDLE mLightState=OVERRIDE",diagnosticSummary("deviceidle","header\n  mState=IDLE mLightState=OVERRIDE"))
        assertEquals("mWakefulness=Awake",diagnosticSummary("power"," Power Manager State:\n mWakefulness=Awake"))
    }
    @Test fun preservesUnknownVendorOutput(){
        assertTrue(diagnosticSummary("thermalservice","Vendor temp v4").contains("Vendor temp v4"))
    }
    @Test fun boundsLongDiagnostics(){
        assertEquals(24,diagnosticSummary("jobscheduler","JOB #10\n".repeat(1000)).lines().size)
    }
}
