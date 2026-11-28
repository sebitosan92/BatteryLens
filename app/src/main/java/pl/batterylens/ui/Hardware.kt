package pl.batterylens.ui

import android.Manifest.permission.*
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import android.telephony.TelephonyManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import android.content.pm.PackageManager
import android.telephony.TelephonyCallback
import android.telephony.TelephonyDisplayInfo
import android.net.TetheringManager
import android.net.TetheringInterface

@Composable fun Radios(){
    val c=LocalContext.current
    var revision by remember { mutableIntStateOf(0) }
    val grant=rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()){revision++}
    val radio=remember(revision){c.checkSelfPermission(READ_PHONE_STATE)==PackageManager.PERMISSION_GRANTED}
    val blue=remember(revision){c.checkSelfPermission(BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED}
    if(!radio || !blue) Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_zezwol_na_odczyt_stanu_telefonu_i_bluetooth)){grant.launch(arrayOf(READ_PHONE_STATE,BLUETOOTH_CONNECT))}
    var network by remember {mutableStateOf("brak danych")}
    DisposableEffect(radio){
        val tm=c.getSystemService(TelephonyManager::class.java)
        val cb=object:TelephonyCallback(),TelephonyCallback.DisplayInfoListener {
            override fun onDisplayInfoChanged(info:TelephonyDisplayInfo){
                network=when {
                    info.networkType==TelephonyManager.NETWORK_TYPE_NR || info.overrideNetworkType in listOf(3,4,5) -> "5G"
                    info.networkType==TelephonyManager.NETWORK_TYPE_LTE -> "LTE"
                    else -> "typ ${info.networkType}"
                }
            }
        }
        if(radio) runCatching {tm.registerTelephonyCallback(c.mainExecutor,cb)}
        onDispose { if(radio) runCatching {tm.unregisterTelephonyCallback(cb)} }
    }
    val bluetooth=if(blue) runCatching {c.getSystemService(BluetoothManager::class.java)?.adapter?.isEnabled}.getOrNull() else null
    Text("Modem · $network     Bluetooth · "+when(bluetooth){true->"włączony";false->"wyłączony";null->"brak danych"})
    if(Build.VERSION.SDK_INT>=36) Hotspot(c) else Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_hotspot_sprawdz_w_ustawieniach_sieci))
}
@androidx.annotation.RequiresApi(36)
@Composable private fun Hotspot(c:Context){
    var mode by remember {mutableStateOf("brak danych")}
    DisposableEffect(c){
        val tm=c.getSystemService(TetheringManager::class.java)
        val cb=object:TetheringManager.TetheringEventCallback {
            override fun onTetheredInterfacesChanged(interfaces:Set<TetheringInterface>){
                mode=if(interfaces.any {it.type==TetheringManager.TETHERING_WIFI}) "włączony" else "wyłączony"
            }
        }
        val registered=runCatching {tm.registerTetheringEventCallback(c.mainExecutor,cb)}.isSuccess
        onDispose {if(registered) runCatching {tm.unregisterTetheringEventCallback(cb)}}
    }
    Text("Hotspot Wi-Fi · $mode")
}

