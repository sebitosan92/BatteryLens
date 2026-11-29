package pl.batterylens.ui

import android.app.Application
import android.app.usage.UsageStatsManager
import android.content.pm.*
import android.net.Uri
import androidx.lifecycle.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.json.JSONObject
import pl.batterylens.*
import pl.batterylens.data.*
import pl.batterylens.domain.*

data class AppRow(val pkg:String,val label:String,val system:Boolean,val protected:Boolean,val drain:UidDrain?,val rare:Boolean,val shared:Boolean,
    val uid:Int=0,val enabled:Boolean=true,val sharedCount:Int=1)
class LensModel(val app:Application):AndroidViewModel(app) {
    val dao=app.lens.db.ledger()
    val controls=Controls(app)
    val profiles=Profiles(app)
    val latest=dao.latest()
    val changes=dao.changes()
    val apps=MutableStateFlow<List<AppRow>>(emptyList())
    val checkin=MutableStateFlow(Checkin(emptyMap(),null,emptyList()))
    val message=MutableStateFlow("")
    val loading=MutableStateFlow(false)
    val updates=UpdateController(this)
    init {
        viewModelScope.launch { pl.batterylens.update.UpdateEvents.failure.collect { updates.state.value=UpdateState.Error(it) } }
    }
    private var loadedWithShizuku:Boolean?=null
    /** Ładuje listę tylko raz (lub po zmianie dostępu do Shizuku), a nie przy każdym wejściu na zakładkę. */
    fun ensureApps(full:Boolean){ if(loadedWithShizuku!=full) refresh() }
    fun task(block:suspend ()->Unit){ viewModelScope.launch(Dispatchers.IO) {
        try { block() } catch(e:CancellationException){throw e} catch(e:Exception){ message.value=e.localizedMessage ?: app.getString(pl.batterylens.R.string.err_generic) }
    } }
    fun refresh()=task { loading.value=true; try { loadApps() } finally { loading.value=false } }
    private suspend fun loadApps() {
        val full=app.lens.bridge.available
        val pm=app.packageManager
        val stats=if(app.lens.bridge.available) runCatching { parseCheckin(app.lens.bridge.run("dumpsys","batterystats","--checkin")) }
            .onFailure { message.value=it.message.orEmpty() }.getOrNull() else null
        checkin.value=stats ?: Checkin(emptyMap(),null,emptyList())
        val installed=pm.getInstalledApplications(PackageManager.MATCH_DISABLED_COMPONENTS)
        val shared=installed.groupingBy { it.uid }.eachCount()
        val end=System.currentTimeMillis()
        val usage=if(usageAccess(app)) app.getSystemService(UsageStatsManager::class.java)
            .queryAndAggregateUsageStats(stats?.epoch?.takeIf { it in 1 until end } ?: (end-86400000),end) else null
        apps.value=installed.map { info ->
            val pkg=info.packageName; val drain=stats?.apps?.get(info.uid)
            AppRow(pkg,info.loadLabel(pm).toString(),info.flags and ApplicationInfo.FLAG_SYSTEM!=0,
                runCatching { controls.protected(pkg) }.getOrDefault(true),drain,
                usage!=null && (usage[pkg]?.totalTimeInForeground ?: 0)<300000 && (drain?.mah ?: 0.0)>=10,
                (shared[info.uid] ?: 0)>1,info.uid,info.enabled,shared[info.uid] ?: 1)
        }.sortedWith(compareByDescending<AppRow>{it.drain?.mah ?: -1.0}.thenBy{it.label.lowercase()})
        loadedWithShizuku=full
    }
    fun export(uri:Uri,json:Boolean)=task {
        val samples=dao.history(System.currentTimeMillis()-AppSettings.retentionMs(app))
        val names=listOf("epochMs","percent","mA","averageMA","mV","mW","celsius","chargeUAh","cycles","charging","screen","doze","thermal","saver","foreground")
        requireNotNull(app.contentResolver.openOutputStream(uri,"wt")).bufferedWriter().use { w ->
            w.write(if(json) "[" else names.joinToString(",")+"\n")
            samples.forEachIndexed { index,v ->
                val values=listOf(v.time,v.level,v.ma,v.average,v.mv,v.mw,v.temp,v.charge,v.cycles,v.charging,v.screen,v.idle,v.thermal,v.saver,v.foreground)
                if(json) {
                    if(index>0) w.write(",")
                    w.write(JSONObject().apply { names.zip(values).forEach { (k,x)->put(k,x ?: JSONObject.NULL) } }.toString())
                } else w.appendLine(values.joinToString(","){it?.toString().orEmpty()})
            }
            if(json) w.write("]")
        }
        message.value=app.resources.getQuantityString(pl.batterylens.R.plurals.exported_samples,samples.size,samples.size)
    }
}


