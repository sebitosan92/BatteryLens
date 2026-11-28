package pl.batterylens.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.*
import android.os.*
import kotlin.math.abs

class Meter(private val c: Context) {
    private val bm = c.getSystemService(BatteryManager::class.java)
    private val pm = c.getSystemService(PowerManager::class.java)
    private val calibration = c.getSharedPreferences("kalibracja-"+Build.FINGERPRINT.hashCode(),0)
    private var baseline: Triple<Long, Long, Boolean>? = null
    private var currents = mutableListOf<Long>()
    private var lastQuery = 0L
    private var foreground: String? = null

    @Synchronized fun sample(): Sample {
        val now = System.currentTimeMillis()
        val b = c.registerReceiver(null,IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        fun extra(key: String) = b?.takeIf { it.hasExtra(key) }?.getIntExtra(key,0)
        fun prop(id: Int) = bm.getLongProperty(id).takeUnless { it == Long.MIN_VALUE }
        val charge = prop(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)?.takeIf { it > 0 }
        val status = extra(BatteryManager.EXTRA_STATUS)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING
        val raw = prop(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val elapsed = SystemClock.elapsedRealtime()
        val base = baseline
        if (charge != null && raw != null && (charging || status == BatteryManager.BATTERY_STATUS_DISCHARGING)) {
            if (base == null || base.third != charging || elapsed-base.first > 600000) {
                baseline = Triple(elapsed, charge, charging)
                currents.clear()
            } else {
                currents.add(raw)
                val dt = elapsed-base.first
                val delta = charge-base.second
                if (dt >= 90000 && abs(delta) >= 250) {
                    val measuredMa = delta * 3600.0 / dt
                    val mean = currents.average()
                    val ratio = abs(mean / measuredMa)
                    val scale = when (ratio) { in 0.25..4.0 -> 1; in 250.0..4000.0 -> 1000; else -> 0 }
                    if (scale != 0 && (delta > 0) == charging)
                        calibration.edit().putInt("factor"+charging, if(mean*delta>0) scale else -scale).apply()
                    baseline=Triple(elapsed,charge,charging)
                    currents.clear()
                }
            }
        } else { baseline=null; currents.clear() }
        val factor = calibration.getInt("factor"+charging,0)
        fun normalized(value: Long?) = value?.takeIf { factor!=0 }?.div(factor.toDouble())
        val level=extra(BatteryManager.EXTRA_LEVEL)
        val scale=extra(BatteryManager.EXTRA_SCALE)
        return Sample(now, if(level!=null && scale!=null && scale>0) level*100/scale else null,
            normalized(raw), normalized(prop(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)),
            extra(BatteryManager.EXTRA_VOLTAGE)?.takeIf { it>0 },extra(BatteryManager.EXTRA_TEMPERATURE)?.div(10.0),
            charge,extra(BatteryManager.EXTRA_CYCLE_COUNT),charging,pm.isInteractive,pm.isDeviceIdleMode,
            pm.currentThermalStatus,pm.isPowerSaveMode,if(pm.isInteractive) foreground(now) else null)
    }
    private fun foreground(now: Long): String? {
        if (!usageAccess(c)) { foreground=null; return null }
        val events = c.getSystemService(UsageStatsManager::class.java).queryEvents(
            lastQuery.takeIf { it in 1..now } ?: (now-86400000), now) ?: return null
        val e = UsageEvents.Event()
        while(events.hasNextEvent()) {
            events.getNextEvent(e)
            when(e.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> foreground=e.packageName
                UsageEvents.Event.ACTIVITY_PAUSED -> if(e.packageName==foreground) foreground=null
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> foreground=null
            }
        }
        lastQuery=now
        return foreground
    }
}
fun usageAccess(c: Context) = c.getSystemService(AppOpsManager::class.java)
    .unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS,Process.myUid(),c.packageName)==AppOpsManager.MODE_ALLOWED

/**
 * Wykrywa One UI bez uruchamiania procesu `getprop` (wcześniej blokowało to główny wątek do 1 s).
 * Wynik jest liczony raz na proces.
 */
fun oneUi(c: Context): Boolean = oneUiCache ?: detectOneUi(c).also { oneUiCache = it }
@Volatile private var oneUiCache: Boolean? = null
private fun detectOneUi(c: Context): Boolean {
    if (!Build.MANUFACTURER.equals("samsung", true)) return false
    val sem = runCatching { Build.VERSION::class.java.getField("SEM_PLATFORM_INT").getInt(null) }.getOrNull()
    if (sem != null) return sem > 0
    return c.packageManager.hasSystemFeature("com.samsung.feature.samsung_experience_mobile")
}
