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
import pl.batterylens.ui.components.LocalSharedScope
import pl.batterylens.ui.components.LocalNavAnimScope

class MainActivity:ComponentActivity(){
    companion object { const val EXTRA_ROUTE="route" }
    /** Ekran do otwarcia z powiadomienia lub widżetu. */
    private var pendingRoute by mutableStateOf<String?>(null)
    override fun onNewIntent(intent:Intent){ super.onNewIntent(intent); intent.getStringExtra(EXTRA_ROUTE)?.let { pendingRoute=it } }
    private val vm:LensModel by viewModels()
    private var tick by mutableIntStateOf(0)
    private val permission=Shizuku.OnRequestPermissionResultListener { _,_->tick++ }
    private val binder=Shizuku.OnBinderReceivedListener { tick++ }
    private val death=Shizuku.OnBinderDeadListener { tick++ }
    override fun onResume(){
        super.onResume();tick++
        // Monitor włączony, ale nie działa (np. system pominął wznowienie po aktualizacji): uruchom go ponownie.
        val meta=getSharedPreferences("monitor",0)
        if(meta.getBoolean("enabled",false) && !Monitor.running)
            runCatching { startForegroundService(Intent(this,Monitor::class.java)) }
    }
    override fun onDestroy(){Shizuku.removeRequestPermissionResultListener(permission);Shizuku.removeBinderReceivedListener(binder);Shizuku.removeBinderDeadListener(death);super.onDestroy()}
    fun open(vararg intents:Intent){
        if(intents.none { runCatching { startActivity(it) }.isSuccess }) vm.message.value=getString(R.string.err_no_screen)
    }
    fun care(type:Int){
        val links=listOf("com.samsung.android.lool","com.samsung.android.sm.devicecare").map {
            Intent("com.samsung.android.sm.ACTION_OPEN_CHECKABLE_LISTACTIVITY").setPackage(it).putExtra("activity_type",type)
        }
        open(*(links+Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)+Intent(Settings.ACTION_SETTINGS)).toTypedArray())
    }
    override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState)
        if(savedInstanceState==null) { vm.updates.checkDaily(); pendingRoute=intent.getStringExtra(EXTRA_ROUTE) }
        Shizuku.addRequestPermissionResultListener(permission);Shizuku.addBinderReceivedListenerSticky(binder);Shizuku.addBinderDeadListener(death)
        enableEdgeToEdge()
        setContent {
            val look by AppSettings.look(this).collectAsState()
            val dark = when(look.mode){ ThemeMode.Dark -> true; ThemeMode.Light -> false; ThemeMode.System -> isSystemInDarkTheme() }
            // Ikony paska stanu zgodne z wybranym trybem (także gdy różni się od systemowego).
            LaunchedEffect(dark){ enableEdgeToEdge(
                statusBarStyle=if(dark) androidx.activity.SystemBarStyle.dark(0) else androidx.activity.SystemBarStyle.light(0,0),
                navigationBarStyle=if(dark) androidx.activity.SystemBarStyle.dark(0) else androidx.activity.SystemBarStyle.light(0,0)) }
            BatteryLensTheme(look.palette,dark) {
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
                LaunchedEffect(Unit){ if(!getPreferences(0).getBoolean("welcome",false)){ getPreferences(0).edit().putBoolean("welcome",true).apply(); go("onboarding") } }
                LaunchedEffect(pendingRoute){ pendingRoute?.let { r -> pendingRoute=null; go(r) } }
                val entry by nav.currentBackStackEntryAsState()
                val selectTab:(String)->Unit={ route ->
                    // Pulpit (cel startowy) zawsze wraca do czystego ekranu; pozostałe zakładki zachowują swój stan.
                    if(route=="home") nav.popBackStack("home",inclusive=false)
                    else nav.navigate(route){ popUpTo(nav.graph.findStartDestination().id){saveState=true}; launchSingleTop=true; restoreState=true }
                }
                // Niski ekran (poziomo, podzielony ekran): boczna szyna zamiast dolnego paska.
                val compactHeight=androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp<480
                Scaffold(
                    snackbarHost={SnackbarHost(snack)},
                    containerColor=MaterialTheme.colorScheme.background,
                    bottomBar={ if(!compactHeight && entry?.destination?.route!="onboarding") LensNavBar(entry?.destination?.route,selectTab) },
                ) { inset ->
                    Row(Modifier.fillMaxSize()){
                    if(compactHeight && entry?.destination?.route!="onboarding") LensNavRail(entry?.destination?.route,inset,selectTab)
                    // Na szerokich ekranach (poziomo, podzielony ekran, DeX) treść ma czytelną szerokość.
                    Box(Modifier.weight(1f).fillMaxHeight(),contentAlignment=androidx.compose.ui.Alignment.TopCenter){ Box(Modifier.widthIn(max=pl.batterylens.ui.theme.Size.contentMax)){
                    androidx.compose.animation.SharedTransitionLayout { CompositionLocalProvider(LocalSharedScope provides this) {
                    NavHost(nav,startDestination="home"){
                        composable("home"){ HomeScreen(vm,full,tick,HomeActions(
                            startMonitor={ startForegroundService(Intent(this@MainActivity,Monitor::class.java)); tick++ },
                            openAccess={ go("more/access") },
                            openBatterySaver={ open(Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)) },
                            openSettings={ go("more/settings") },
                            showUndo=showUndo),inset) }
                        composable("analysis"){ AnalysisScreen(vm,full,inset) }
                        composable("apps"){ CompositionLocalProvider(LocalNavAnimScope provides this) { AppsListScreen(vm,full,inset,{ go("apps/$it") },{ go("more/access") }) } }
                        composable("apps/{pkg}"){ e -> CompositionLocalProvider(LocalNavAnimScope provides this) { AppDetailScreen(vm,e.arguments?.getString("pkg").orEmpty(),full,inset,
                            { nav.popBackStack() },{ open(it) },{ care(it) },showUndo) } }
                        composable("optimize"){ ProfilesScreen(vm,full,inset,showUndo) }
                        composable("more"){ MoreScreen(inset,go) }
                        composable("more/access"){ AccessScreen(vm,tick,inset,{ nav.popBackStack() },{ open(it) },{ care(it) },{ tick++ },
                            firstRun=!getPreferences(0).getBoolean("setupDone",false)){
                            getPreferences(0).edit().putBoolean("setupDone",true).apply()
                            nav.navigate("home"){ popUpTo(nav.graph.findStartDestination().id){inclusive=false}; launchSingleTop=true } } }
                        composable("more/settings"){ SettingsScreen(vm,inset,{ nav.popBackStack() },{ open(it) },{ go("onboarding") }) }
                        composable("onboarding"){ OnboardingScreen(tick,inset,{ open(it) },
                            { startForegroundService(Intent(this@MainActivity,Monitor::class.java)) },{ tick++ }){
                            getPreferences(0).edit().putBoolean("setupDone",true).apply()
                            nav.navigate("home"){ popUpTo(nav.graph.findStartDestination().id){inclusive=false}; launchSingleTop=true } } }
                        composable("more/journal"){ JournalScreen(vm,full,inset){ nav.popBackStack() } }
                        composable("more/hardware"){ HardwareScreen(vm,full,inset,{ nav.popBackStack() },{ open(it) },
                            { startForegroundService(Intent(this@MainActivity,Monitor::class.java)); tick++ },{ stopMonitor() }) }
                    } } } } } }
                }
            }
        }
    }
    /** Zatrzymuje monitor; jeśli to on wymusił głęboki sen, zdejmuje go. */
    private fun stopMonitor(){
        val meta=getSharedPreferences("monitor",0)
        meta.edit().putBoolean("enabled",false).apply();stopService(Intent(this,Monitor::class.java))
        if(meta.getBoolean("forcedIdle",false)) vm.task { vm.controls.apply(Action(Kind.DOZE,"urządzenie","unforce"));meta.edit().putBoolean("forcedIdle",false).apply() }
        tick++
    }
}
