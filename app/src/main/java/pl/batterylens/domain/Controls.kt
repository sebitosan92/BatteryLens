package pl.batterylens.domain

import android.app.role.RoleManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Process
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import org.json.JSONArray
import pl.batterylens.data.Change
import pl.batterylens.lens
import pl.batterylens.privileged.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

data class Action(val kind:String,val target:String,val value:String)
class Controls(private val c:Context) {
    private val shell=c.lens.bridge
    private val dao=c.lens.db.ledger()
    private val prefs=c.getSharedPreferences("ochrona",0)
    val catalog by lazy {
        val data=JSONArray(c.assets.open("katalog.json").bufferedReader().use { it.readText() })
        (0 until data.length()).associate { i -> data.getJSONObject(i).let { it.getString("pkg") to it.getString("detail") } }
    }
    fun personal(pkg:String)=prefs.getBoolean(pkg,false)
    fun protect(pkg:String,on:Boolean){ prefs.edit().putBoolean(pkg,on).apply() }
    /** Czytelny błąd zamiast surowego NameNotFoundException, np. przy literówce w regułach. */
    fun appInfo(pkg:String):ApplicationInfo = try { c.packageManager.getApplicationInfo(pkg,0) }
        catch(e:PackageManager.NameNotFoundException){ throw IllegalArgumentException(c.getString(pl.batterylens.R.string.err_package_not_found,pkg)) }
    fun protected(pkg:String):Boolean {
        val info=appInfo(pkg)
        if(c.packageManager.getPackagesForUid(info.uid).orEmpty().size>1) return true
        if(personal(pkg) || info.uid<10000 || pkg==c.packageName || pkg=="moe.shizuku.privileged.api" ||
            pkg in setOf("com.android.systemui","com.samsung.android.dialer","com.sec.android.app.launcher","com.google.android.gms") ||
            pkg.contains("knox",true) || isWearable(pkg) || (info.flags and ApplicationInfo.FLAG_SYSTEM!=0 && pkg !in catalog)) return true
        return pkg in systemRoles()
    }
    /**
     * Pakiety pełniące role systemowe (pulpit, telefon, SMS, klawiatury). Liczone raz na 30 s,
     * bo wcześniej każde sprawdzenie pakietu robiło kilka wywołań IPC (setki na odświeżenie listy).
     */
    private fun systemRoles():Set<String> {
        val cached=roles
        if(cached!=null && System.currentTimeMillis()-cached.first<30000) return cached.second
        val home=android.content.Intent(android.content.Intent.ACTION_MAIN).addCategory(android.content.Intent.CATEGORY_HOME)
        val set=buildSet {
            c.packageManager.resolveActivity(home,PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.let(::add)
            runCatching { c.getSystemService(android.telecom.TelecomManager::class.java).defaultDialerPackage }.getOrNull()?.let(::add)
            runCatching { android.provider.Telephony.Sms.getDefaultSmsPackage(c) }.getOrNull()?.let(::add)
            c.getSystemService(InputMethodManager::class.java).inputMethodList.forEach { add(it.packageName) }
            // Usługi, których zatrzymanie psuje coś ważnego dla użytkownika.
            fun secureList(key:String)=Settings.Secure.getString(c.contentResolver,key).orEmpty().split(':')
                .mapNotNull { it.substringBefore('/').takeIf(String::isNotBlank) }
            addAll(secureList(Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES))
            addAll(secureList("enabled_notification_listeners"))
            Settings.Secure.getString(c.contentResolver,"assistant")?.substringBefore('/')?.takeIf(String::isNotBlank)?.let(::add)
            runCatching { c.getSystemService(android.app.admin.DevicePolicyManager::class.java).activeAdmins?.forEach { add(it.packageName) } }
            val browser=android.content.Intent(android.content.Intent.ACTION_VIEW,android.net.Uri.parse("https://example.com"))
            c.packageManager.resolveActivity(browser,PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName?.takeIf { it!="android" }?.let(::add)
            c.packageManager.resolveActivity(android.content.Intent(android.provider.AlarmClock.ACTION_SHOW_ALARMS),PackageManager.MATCH_DEFAULT_ONLY)
                ?.activityInfo?.packageName?.takeIf { it!="android" }?.let(::add)
            runCatching { c.getSystemService(android.app.AlarmManager::class.java).nextAlarmClock?.showIntent?.creatorPackage }.getOrNull()?.let(::add)
            runCatching { android.app.WallpaperManager.getInstance(c).wallpaperInfo?.packageName }.getOrNull()?.let(::add)
        }
        roles=System.currentTimeMillis() to set
        return set
    }
    private fun packageGuard(a:Action) {
        require(Process.myUserHandle()==android.os.UserHandle.getUserHandleForUid(0)) { c.getString(pl.batterylens.R.string.err_owner_profile) }
        check(!protected(a.target)) { c.getString(pl.batterylens.R.string.err_protected) }
    }
    suspend fun discovered():Map<String,List<String>> {
        val result=mutableMapOf<String,List<String>>()
        val samsung=pl.batterylens.data.oneUi(c)
        for(ns in listOf("system","secure","global")) {
            for(line in shell.run("settings","list",ns).lineSequence()) {
                val name=line.substringBefore('=')
                displaySettings[name]?.let { if(!it.oneUi || samsung) result["$ns/$name"]=it.values }
            }
        }
        return result
    }
    private suspend fun read(a:Action):String? = when(a.kind) {
        Kind.SCREEN -> shell.run("settings","get",a.target.substringBefore('/'),a.target.substringAfter('/')).also {
            require(it.toDoubleOrNull()!=null) { c.getString(pl.batterylens.R.string.err_setting_value) }
        }
        Kind.RESTRICT -> shell.run("cmd","appops","get","--user","0",a.target,"RUN_ANY_IN_BACKGROUND").let {
            Regex("RUN_ANY_IN_BACKGROUND: (default|allow|deny|ignore|foreground)\\b").find(it)?.groupValues?.get(1)
                ?: if(it.contains("No operations")) "default" else error(c.getString(pl.batterylens.R.string.err_unknown_state))
        }
        Kind.BUCKET -> shell.run("am","get-standby-bucket","--user","0",a.target).also { require(it in listOf("5","10","20","30","40","45","50")) }
        Kind.PACKAGE -> when(c.packageManager.getApplicationEnabledSetting(a.target)) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> "default-state"
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> "enable"
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_USER -> "disable-user"
            // Stany ustawione poza BatteryLens: odczyt nie może się wywracać, cofnięcie do nich jest blokowane przez allowlistę.
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED -> "disable"
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED_UNTIL_USED -> "disable-until-used"
            else -> error(c.getString(pl.batterylens.R.string.err_unknown_state))
        }
        Kind.DOZE -> when(shell.run("cmd","deviceidle","get","force").lowercase()) {
            "true","1" -> "force-idle"; "false","0" -> "unforce"; else -> error(c.getString(pl.batterylens.R.string.err_unknown_state))
        }
        Kind.GRANT -> if(c.checkSelfPermission("android.permission."+a.target)==PackageManager.PERMISSION_GRANTED) "grant" else "revoke"
        Kind.STOP -> null
        else -> error(c.getString(pl.batterylens.R.string.err_unknown_state))
    }
    private suspend fun write(a:Action,v:String) {
        when(a.kind) {
            Kind.SCREEN -> shell.run("settings","put",a.target.substringBefore('/'),a.target.substringAfter('/'),v)
            Kind.RESTRICT -> shell.run("cmd","appops","set","--user","0",a.target,"RUN_ANY_IN_BACKGROUND",v)
            Kind.BUCKET -> shell.run("am","set-standby-bucket","--user","0",a.target,v)
            Kind.PACKAGE -> shell.run("pm",v,"--user","0",a.target)
            Kind.STOP -> shell.run("am","force-stop","--user","0",a.target)
            Kind.DOZE -> shell.run("cmd","deviceidle",v)
            Kind.GRANT -> shell.run("pm",v,c.packageName,"android.permission."+a.target)
        }
    }
    private fun expected(a:Action)=if(a.kind==Kind.BUCKET) mapOf("active" to "10","frequent" to "20","rare" to "40","restricted" to "45")[a.value] else a.value
    /** Wykonuje akcję; zwraca id wpisu w dzienniku albo null, gdy stan już był docelowy. */
    suspend fun apply(a:Action):Long? = lock.withLock {
        if(a.kind in packageActions) packageGuard(a)
        if(a.kind==Kind.SCREEN) require(a.value in discovered()[a.target].orEmpty())
        val previous=read(a)
        if(previous!=null && previous==expected(a)) return@withLock null
        val id=dao.log(Change(time=System.currentTimeMillis(),kind=a.kind,target=a.target,previous=previous,value=a.value,state=ChangeState.PENDING))
        try {
            write(a,a.value)
            check(previous==null || read(a)==expected(a)) { c.getString(pl.batterylens.R.string.err_not_confirmed) }
            dao.mark(id,ChangeState.DONE)
            id
        }
        catch(e:Exception){ dao.mark(id,ChangeState.error(e.message.orEmpty())); throw e }
    }
    suspend fun undo(ch:Change)=lock.withLock {
        val previous=requireNotNull(ch.previous)
        val a=Action(ch.kind,ch.target,ch.value)
        if(a.kind in packageActions && previous in setOf("disable-user","ignore","45","50")) packageGuard(a)
        val current=read(a)
        val expected=expected(a)
        check(current==expected || current==previous) { c.getString(pl.batterylens.R.string.err_state_changed) }
        if(current!=previous) write(a,previous)
        check(read(a)==previous) { c.getString(pl.batterylens.R.string.err_restore_not_confirmed) }
        dao.mark(ch.id,ChangeState.UNDONE)
    }
    /** Aplikacje towarzyszące zegarkom i opaskom: ich ograniczenie zrywa połączenie z urządzeniem. */
    private fun isWearable(pkg:String)=pkg.contains("wearable",true) || pkg.contains("watchmanager",true) ||
        pkg in setOf("com.mc.xiaomi1","com.huami.watch.hmwatchmanager","com.garmin.android.apps.connectmobile","com.fitbit.FitbitMobile")
    companion object {
        private val lock=Mutex()
        @Volatile private var roles:Pair<Long,Set<String>>?=null
        val packageActions=setOf(Kind.STOP,Kind.PACKAGE,Kind.RESTRICT,Kind.BUCKET)
    }
}




