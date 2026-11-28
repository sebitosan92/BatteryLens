package pl.batterylens.ui

import android.Manifest
import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*
import pl.batterylens.*
import pl.batterylens.R
import pl.batterylens.data.*
import pl.batterylens.domain.*
import pl.batterylens.monitor.*
import pl.batterylens.privileged.grantNames
import rikka.shizuku.Shizuku
import androidx.activity.enableEdgeToEdge
import androidx.navigation.compose.*
import androidx.navigation.NavGraph.Companion.findStartDestination
import pl.batterylens.ui.screens.*
import pl.batterylens.ui.theme.BatteryLensTheme

class MainActivity:ComponentActivity(){
    private val vm:LensModel by viewModels()
    private var tick by mutableIntStateOf(0)
    private val permission=Shizuku.OnRequestPermissionResultListener { _,_->tick++ }
    private val binder=Shizuku.OnBinderReceivedListener { tick++ }
    private val death=Shizuku.OnBinderDeadListener { tick++ }
    override fun onResume(){super.onResume();tick++}
    override fun onDestroy(){Shizuku.removeRequestPermissionResultListener(permission);Shizuku.removeBinderReceivedListener(binder);Shizuku.removeBinderDeadListener(death);super.onDestroy()}
    fun open(vararg intents:Intent){
        if(intents.none { runCatching { startActivity(it) }.isSuccess }) vm.message.value="Brak dostępnego ekranu ustawień"
    }
    fun care(type:Int){
        val links=listOf("com.samsung.android.lool","com.samsung.android.sm.devicecare").map {
            Intent("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY").setPackage(it).putExtra("activity_type",type)
        }
        open(*(links+Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)+Intent(Settings.ACTION_SETTINGS)).toTypedArray())
    }
    override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
        if(savedInstanceState==null) vm.updates.checkDaily()
        Shizuku.addRequestPermissionResultListener(permission);Shizuku.addBinderReceivedListenerSticky(binder);Shizuku.addBinderDeadListener(death)
        enableEdgeToEdge()
        setContent {
            BatteryLensTheme {
                val nav=rememberNavController()
                val full=remember(tick){lens.bridge.available}
                val msg by vm.message.collectAsState()
                val snack=remember { SnackbarHostState() }
                val scope=rememberCoroutineScope()
                LaunchedEffect(msg){ if(msg.isNotBlank()){snack.showSnackbar(msg);vm.message.value=""} }
                // Snackbar z „Cofnij” po zmianach systemowych: przywraca wpisy dziennika w odwrotnej kolejności.
                val showUndo:(String,List<Long>)->Unit={ text,ids -> scope.launch {
                    val r=snack.showSnackbar(text,actionLabel=if(ids.isEmpty()) null else getString(R.string.opt_undo),duration=SnackbarDuration.Long)
                    if(r==SnackbarResult.ActionPerformed) vm.task {
                        vm.dao.byIds(ids).forEach { vm.controls.undo(it) }
                        vm.message.value=getString(R.string.opt_undone)
                    }
                } }
                val go:(String)->Unit={ route -> nav.navigate(route){ launchSingleTop=true } }
                // Konfiguracja dostępu pokazuje się sama tylko przy pierwszym uruchomieniu.
                LaunchedEffect(Unit){ if(!getPreferences(0).getBoolean("welcome",false)){ getPreferences(0).edit().putBoolean("welcome",true).apply(); go("more/access") } }
                val entry by nav.currentBackStackEntryAsState()
                Scaffold(
                    snackbarHost={SnackbarHost(snack)},
                    containerColor=MaterialTheme.colorScheme.background,
                    bottomBar={ LensNavBar(entry?.destination?.route){ route ->
                        // Pulpit (cel startowy) zawsze wraca do czystego ekranu; pozostałe zakładki zachowują swój stan.
                        if(route=="home") nav.popBackStack("home",inclusive=false)
                        else nav.navigate(route){ popUpTo(nav.graph.findStartDestination().id){saveState=true}; launchSingleTop=true; restoreState=true }
                    } },
                ) { inset ->
                    NavHost(nav,startDestination="home"){
                        composable("home"){ HomeScreen(vm,full,tick,HomeActions(
                            startMonitor={ startForegroundService(Intent(this@MainActivity,Monitor::class.java)); tick++ },
                            openAccess={ go("more/access") },
                            openBatterySaver={ open(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) },
                            showUndo=showUndo),inset) }
                        composable("analysis"){ Section(R.string.nav_analysis,inset){ History(vm) } }
                        composable("apps"){ Section(R.string.nav_apps,inset){ Apps(vm,this@MainActivity,full) } }
                        composable("optimize"){ Section(R.string.nav_optimize,inset){ Rules(vm,full) } }
                        composable("more"){ MoreScreen(inset,go) }
                        composable("more/access"){ Section(R.string.more_access,inset,back={nav.popBackStack()}){
                            Setup(full){ getPreferences(0).edit().putBoolean("welcome",true).apply()
                                nav.navigate("home"){ popUpTo(nav.graph.findStartDestination().id){inclusive=false}; launchSingleTop=true } }
                        } }
                        composable("more/journal"){ Section(R.string.more_journal,inset,back={nav.popBackStack()}){ Journal(vm,full) } }
                        composable("more/hardware"){ Section(R.string.more_hardware,inset,back={nav.popBackStack()}){ Dashboard(vm,this@MainActivity) } }
                    }
                }
            }
        }
    }
    @Composable private fun Setup(full:Boolean,done:()->Unit){
        val notify=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){tick++}
        val samsung=remember { oneUi(this) }
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Title(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_konfiguracja_dostepu))
            UpdateSection(vm.updates)
            Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_podstawowy_pomiary_baterii_i_temperatury_sa_dostepne_od_razu))
            Text("Rozszerzony · statystyki użycia: "+if(usageAccess(this@MainActivity)) "dostępne" else "wyłączone")
            Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_dostep_do_danych_o_uzyciu)){open(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))}
            Btn("Powiadomienia · "+if(checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)"włączone" else "udziel dostępu"){notify.launch(Manifest.permission.POST_NOTIFICATIONS)}
            val exempt=remember(tick){getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)}
            if(exempt) Text(getString(R.string.battery_exempt_ok)) else {
                Text(getString(R.string.battery_exempt_missing))
                Btn(getString(R.string.battery_exempt_request)){
                    open(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,android.net.Uri.fromParts("package",packageName,null)),
                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                }
                if(full) Btn(getString(R.string.battery_exempt_shizuku)){
                    vm.task { lens.bridge.run("cmd","deviceidle","whitelist","+"+packageName);runOnUiThread {tick++};vm.message.value=getString(R.string.battery_exempt_done) }
                }
            }
            if(samsung) {
                Text(getString(if(exempt) R.string.samsung_sleep_exempt else R.string.samsung_sleep_help))
                if(!exempt) Btn(getString(R.string.app_battery_options)) {
                    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.fromParts("package", packageName, null)))
                }
                listOf("Uśpione","W głębokim uśpieniu","Nigdy nieusypiane").forEachIndexed { i,label->Btn(label){care(i)} }
            }
            Text("Pełny · Shizuku "+if(full)"połączone" else "wymaga konfiguracji")
            Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_1_zainstaluj_shizuku_w_ustawieniach_telefonu_otworz_informacje))
            Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_2_polacz_telefon_z_wi_fi_w_opcjach_programisty_wlacz_debugowan))
            Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_opcje_programisty)){open(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),Intent(Settings.ACTION_SETTINGS))}
            Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_3_w_shizuku_wybierz_parowanie_w_ustawieniach_debugowania_wybie))
            Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_otworz_shizuku)){packageManager.getLaunchIntentForPackage("moe.shizuku.privileged.api")?.let { open(it) } ?: run { vm.message.value="Zainstaluj aplikację Shizuku" }}
            Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_polacz_batterylens)){runCatching { Shizuku.requestPermission(5) }.onFailure {vm.message.value="Uruchom usługę w Shizuku"}}
            if(full) grantNames.forEach { perm->
                val granted=checkSelfPermission("android.permission."+perm)==PackageManager.PERMISSION_GRANTED
                Btn(if(granted) "$perm · nadano" else "Nadaj $perm",!granted){
                    vm.task {vm.controls.apply(Action("Dostęp",perm,"grant"));runOnUiThread {tick++};vm.message.value="Sprawdzono $perm"}
                }
            }
            Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_przejdz_do_pomiarow),action=done)
        }
    }
}
@Composable fun Title(t:String){Text(t,style=MaterialTheme.typography.titleLarge,modifier=Modifier.padding(vertical=8.dp))}
@Composable fun Btn(t:String,on:Boolean=true,action:()->Unit){OutlinedButton(onClick=action,enabled=on){Text(t)}}
fun num(n:Number?,unit:String)=n?.let { "%.1f %s".format(it.toDouble(),unit) } ?: "brak odczytu"

@Composable fun Dashboard(vm:LensModel,a:MainActivity){
    val saved by vm.latest.collectAsState(null)
    var live by remember { mutableStateOf<Sample?>(null) }
    LaunchedEffect(Unit){val meter=a.lens.meter;while(true){live=withContext(Dispatchers.IO){meter.sample()};delay(10000)}}
    val v=live ?: saved
    Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(6.dp)){
        Title(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_bateria_teraz))
        Text(v?.level?.let{"$it%"} ?: "—",style=MaterialTheme.typography.displayLarge)
        Text("Prąd · "+num(v?.ma,"mA")+"     Średni · "+num(v?.average,"mA"))
        Text("Moc · "+num(v?.mw,"mW")+"     Napięcie · "+num(v?.mv,"mV"))
        Text("Temperatura · "+num(v?.temp,"°C")+"     Cykle · "+(v?.cycles ?: "—"))
        Text("Ładunek · "+num(v?.charge?.div(1000.0),"mAh"))
        val cap=v?.level?.takeIf { it>=20 }?.let { v.charge?.div(10.0*it) }
        Text("Pojemność z bieżącego SOC · "+num(cap,"mAh"))
        if(Build.MODEL.startsWith("SM-S918B")) Text("Względem typowych 5000 mAh · "+num(cap?.div(50),"%"))
        if(v?.ma==null) Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_kalibracja_pradu_wymaga_zmiany_licznika_ladunku_pozostaw_monit))
        Text("Doze · ${v?.idle}     Oszczędzanie · ${v?.saver}     Stan termiczny · ${v?.thermal ?: "—"}")
        Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_wlacz_monitor_w_tle)){a.startForegroundService(Intent(a,Monitor::class.java))}
        Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_zatrzymaj_monitor)){
            val meta=a.getSharedPreferences("monitor",0)
            meta.edit().putBoolean("enabled",false).apply();a.stopService(Intent(a,Monitor::class.java))
            if(meta.getBoolean("forcedIdle",false)) vm.task { vm.controls.apply(Action("Doze","urządzenie","unforce"));meta.edit().putBoolean("forcedIdle",false).apply() }
        }
        Text("Ostatni zapis · "+(saved?.let { java.util.Date(it.time).toString() } ?: "brak"))
        Title(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_sprzet))
        Text("Tryb ekranu · "+num(a.display?.mode?.refreshRate,"Hz")+"     Jasność · "+Settings.System.getInt(a.contentResolver,Settings.System.SCREEN_BRIGHTNESS,-1))
        Text("Lokalizacja · "+a.getSystemService(android.location.LocationManager::class.java).isLocationEnabled+
            "     NFC · "+(android.nfc.NfcAdapter.getDefaultAdapter(a)?.isEnabled ?: false))
        Btn("Płynność ruchu i jasność"){a.open(Intent(Settings.ACTION_DISPLAY_SETTINGS))}
        Radios()
        val tele=a.getSystemService(android.telephony.TelephonyManager::class.java)
        Text("Sygnał · "+(runCatching {tele.signalStrength?.level}.getOrNull()?.let{"$it/4"} ?: "brak odczytu"))
        if(remember { oneUi(a) }) {
            val aod=pl.batterylens.privileged.displaySettings.entries.firstOrNull {it.value.role=="aod"}?.key
            val state=aod?.let { Settings.System.getString(a.contentResolver,it) ?: Settings.Secure.getString(a.contentResolver,it) }
            Text("Always On Display · "+when(state){"1"->"włączony";"0"->"wyłączony";else->"brak odczytu"})
            Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_ochrona_baterii_i_bateria_adaptacyjna)){
                val intents=listOf("com.samsung.android.lool","com.samsung.android.sm.devicecare").mapNotNull(a.packageManager::getLaunchIntentForPackage)
                a.open(*(intents+Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)).toTypedArray())
            }
            Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_oszczedzanie_energii)){a.open(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS))}
        }
        if(a.lens.bridge.available) {
            var text by remember { mutableStateOf("") };val scope=rememberCoroutineScope()
            listOf("power","deviceidle","alarm","jobscheduler","thermalservice").forEach { name->
                Btn("Diagnostyka · $name"){scope.launch {text=runCatching{diagnosticSummary(name,a.lens.bridge.run("dumpsys",name))}.getOrElse { it.message.orEmpty() } }}
            };if(text.isNotEmpty()) Text(text)
        }
    }
}







