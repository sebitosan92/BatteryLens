package pl.batterylens.update

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.util.Log

/** Wynik sesji instalatora: przy potrzebie zgody otwiera systemowe okno potwierdzenia aktualizacji. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java) ?: return
                c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            PackageInstaller.STATUS_SUCCESS -> Log.i("BatteryLens", "Aktualizacja zainstalowana")
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                Log.w("BatteryLens", "Instalacja aktualizacji: status $status $msg")
                UpdateEvents.failure.tryEmit(msg.ifBlank { c.getString(pl.batterylens.R.string.upd_install_aborted, status) })
            }
        }
    }
}

/** Kanał błędów instalacji do pokazania w UI. */
object UpdateEvents {
    val failure = kotlinx.coroutines.flow.MutableSharedFlow<String>(extraBufferCapacity = 1)
}
