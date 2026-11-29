package pl.batterylens.domain

/** Zachowuje rozpoznane pola i pomija brakujące sekcje w wydaniach OEM. */
fun diagnosticSummary(service:String,dump:String,unknownHeader:String="Nieznany układ pól. Fragment zrzutu:"):String {
    val markers=when(service){
        "power" -> listOf("mWakefulness=","mIsPowered=","mStayOn=","mLowPowerStandbyActive=","mLastWakeUpReason=")
        "deviceidle" -> listOf("mState=","mLightState=","mScreenOn=","mCharging=","mForceIdle=")
        "thermalservice" -> listOf("Thermal Status:","Temperature{","IsStatusOverride:")
        "alarm" -> listOf("Wakeup alarm","Top Alarms","Wakeup #","ELAPSED_WAKEUP")
        "jobscheduler" -> listOf("JOB #","Running jobs:","Active jobs:","Pending queue:")
        else -> emptyList()
    }
    val selected=dump.lineSequence().map(String::trim).filter { line->markers.any(line::contains) }.take(24).toList()
    return if(selected.isEmpty()) unknownHeader+"\n"+dump.take(2048) else selected.joinToString("\n")
}
