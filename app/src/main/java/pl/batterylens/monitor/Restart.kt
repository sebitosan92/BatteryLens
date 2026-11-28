package pl.batterylens.monitor

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Wznawia monitor po aktualizacji aplikacji i po restarcie telefonu, jeśli użytkownik go włączył.
 * Instalacja nowej wersji (także z wbudowanych aktualizacji) zatrzymuje proces, a START_STICKY go wtedy nie wznawia.
 * Oba zdarzenia są wyjątkami od ograniczeń uruchamiania usług pierwszoplanowych z tła.
 */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        if (!c.getSharedPreferences("monitor", 0).getBoolean("enabled", false)) return
        runCatching { c.startForegroundService(Intent(c, Monitor::class.java)) }
            .onFailure { Log.w("BatteryLens", "Nie wznowiono monitora po ${intent.action}", it) }
    }
}
