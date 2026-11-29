package pl.batterylens.privileged

import android.content.*
import android.content.pm.PackageManager
import android.os.*
import android.util.Log
import kotlinx.coroutines.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import rikka.shizuku.Shizuku
import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

private val services=setOf("power","deviceidle","alarm","jobscheduler","thermalservice")
val grantNames=setOf("BATTERY_STATS","DUMP","WRITE_SECURE_SETTINGS")
val buckets=listOf("active","frequent","rare","restricted")
/** Pakiet tej aplikacji: jedyny, który shell może dodać do wyjątków optymalizacji baterii. */
const val SELF="pl.batterylens"
private val pkgPattern=Regex("[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z0-9_]+)+")
private fun allowed(a:List<String>):Boolean {

    return when(a.firstOrNull()) {
        "dumpsys" -> a==listOf("dumpsys","batterystats","--checkin") || (a.size==2 && a[1] in services)
        "settings" -> a.size>=3 && a[2] in listOf("system","secure","global") && when(a[1]){
            "list" -> a.size==3
            "get" -> a.size==4 && a[3] in displaySettings
            "put" -> a.size==5 && a[3] in displaySettings && a[4].matches(Regex("-?[0-9]{1,10}(\\.[0-9]{1,6})?"))
            else -> false
        }
        "pm" -> (a.size==4 && a[1] in listOf("grant","revoke") && a[2]==SELF && a[3] in grantNames.map{"android.permission."+it}) ||
            (a.size==5 && a[1] in listOf("disable-user","default-state","enable") && a.slice(2..3)==listOf("--user","0") && pkgPattern.matches(a[4]))
        "am" -> (a.size==5 && a[1]=="force-stop" && a.slice(2..3)==listOf("--user","0") && pkgPattern.matches(a[4])) ||
            (a.size in 5..6 && a.slice(2..3)==listOf("--user","0") && pkgPattern.matches(a[4]) &&
                (a[1]=="get-standby-bucket" && a.size==5 || a[1]=="set-standby-bucket" && a.size==6 && (a[5] in buckets || a[5] in listOf("5","10","20","30","40","45","50"))))
        "cmd" -> a in listOf(listOf("cmd","deviceidle","force-idle"),listOf("cmd","deviceidle","unforce"),listOf("cmd","deviceidle","get","force"),
                listOf("cmd","deviceidle","whitelist","+$SELF")) ||
            (a.size in 7..8 && a[1]=="appops" && a.slice(3..4)==listOf("--user","0") && pkgPattern.matches(a[5]) && a[6]=="RUN_ANY_IN_BACKGROUND" &&
              (a[2]=="get" && a.size==7 || a[2]=="set" && a.size==8 && a[7] in listOf("allow","ignore","deny","default","foreground")))
        else -> false
    }
}

class ShellService : IShell.Stub() {
    override fun destroy() = kotlin.system.exitProcess(0)
    override fun execute(argv:Array<String>,output:ParcelFileDescriptor):Int = output.use {
        require(allowed(argv.toList()))
        val p=ProcessBuilder(argv.toList()).redirectErrorStream(true).start()
        var overflow=false
        val reader=thread(isDaemon=true) {
            runCatching {
                ParcelFileDescriptor.AutoCloseOutputStream(it.dup()).use { dest ->
                    p.inputStream.use { src ->
                        val buf=ByteArray(8192); var count=0
                        while(true) {
                            val n=src.read(buf); if(n<0) break
                            count+=n
                            if(count>16*1024*1024) { overflow=true; p.destroyForcibly(); break }
                            dest.write(buf,0,n)
                        }
                    }
                }
            }.onFailure { overflow=true }
        }
        val finished=p.waitFor(12,TimeUnit.SECONDS)
        if(!finished) p.destroyForcibly()
        reader.join(1500)
        when { !finished -> 124; reader.isAlive || overflow -> 125; else -> p.exitValue() }
    }
}

interface PrivilegedExecutor { suspend fun run(vararg args:String):String }
/** Brak Shizuku: każde polecenie kończy się czytelnym błędem. */
class Unavailable(private val c:Context) : PrivilegedExecutor {
    override suspend fun run(vararg args:String):String = error(c.getString(pl.batterylens.R.string.err_shizuku_unavailable))
}
class Bridge(private val c:Context):PrivilegedExecutor {
    val available get()=runCatching { Shizuku.pingBinder() && Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED }.getOrDefault(false)
    private val mutex=Mutex()
    @Volatile private var remote:IShell?=null
    private var connection:ServiceConnection?=null
    private val config=Shizuku.UserServiceArgs(ComponentName(c,ShellService::class.java)).daemon(false).processNameSuffix("diagnostyka").version(1)
    private suspend fun connect():IShell {
        remote?.takeIf { it.asBinder().isBinderAlive }?.let { return it }
        // Poprzednie, martwe połączenie zwalniamy, zamiast tworzyć kolejne przy każdej próbie.
        connection?.let { old -> runCatching { Shizuku.unbindUserService(config,old,true) } }
        connection=null; remote=null
        val ready=CompletableDeferred<IShell>()
        val conn=object:ServiceConnection {
            override fun onServiceConnected(n:ComponentName,b:IBinder){ ready.complete(IShell.Stub.asInterface(b)) }
            override fun onServiceDisconnected(n:ComponentName){ remote=null }
        }
        connection=conn
        Shizuku.bindUserService(config,conn)
        // withTimeout rzuca CancellationException, które wcześniej było po cichu połykane przez wywołujących.
        return withTimeoutOrNull(6000){ready.await()}?.also { remote=it }
            ?: error(c.getString(pl.batterylens.R.string.err_shizuku_timeout))
    }
    /**
     * Jedyne miejsce wykonywania poleceń uprzywilejowanych: allowlista (w procesie Shizuku), limit czasu,
     * limit rozmiaru wyjścia i zapis każdego wywołania w logu poleceń (widocznym w Dzienniku).
     */
    override suspend fun run(vararg args:String):String=withContext(Dispatchers.IO) {
        mutex.withLock {
            val start=System.currentTimeMillis()
            var code:Int?=null
            try {
                if(!available) return@withLock Unavailable(c).run(*args)
                val service=connect()
                val file=File.createTempFile("diagnostyka-",null,c.cacheDir)
                try {
                    code=ParcelFileDescriptor.open(file,ParcelFileDescriptor.MODE_WRITE_ONLY).use { service.execute(args,it) }
                    val result=file.readText().trim()
                    Log.i("BatteryLens","Polecenie ${args.take(2)}: $code")
                    check(code==0 && !result.startsWith("Error:") && !result.startsWith("Security exception")) { result.take(250).ifBlank { "Kod $code" } }
                    audit(args,code,start,null)
                    result
                } finally { file.delete() }
            } catch(e:Exception) {
                if(e !is kotlinx.coroutines.CancellationException) audit(args,code,start,e.message ?: e.javaClass.simpleName)
                throw e
            }
        }
    }
    private suspend fun audit(args:Array<out String>,code:Int?,start:Long,error:String?) {
        runCatching { (c.applicationContext as pl.batterylens.LensApp).db.audit()
            .add(pl.batterylens.data.CommandLog(time=start,command=args.joinToString(" "),code=code,durationMs=System.currentTimeMillis()-start,error=error?.take(300))) }
    }
}

