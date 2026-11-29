package pl.batterylens.data

import android.content.Context
import androidx.room.*
import org.json.JSONObject
import pl.batterylens.lens
import pl.batterylens.domain.parseCheckin
import java.time.*

@Entity(primaryKeys=["time","uid"])
data class Counter(val time:Long,val uid:Int,val epoch:Long,val label:String,val mah:Double?,val cpu:Long?,val locks:String)
@Dao
interface CounterDao {
    @Insert(onConflict=OnConflictStrategy.REPLACE) suspend fun save(rows:List<Counter>)
    @Query("SELECT * FROM Counter WHERE time>=:start ORDER BY uid,time") suspend fun read(start:Long):List<Counter>
    @Query("DELETE FROM Counter WHERE time<:start") suspend fun prune(start:Long)
}
suspend fun captureCounters(c:Context,time:Long){
    val report=parseCheckin(c.lens.bridge.run("dumpsys","batterystats","--checkin"))
    val epoch=report.epoch ?: return
    val rows=report.apps.values.filter {it.mah!=null || it.locks.isNotEmpty() || it.cpuMs!=null}.map {
        // UID z innych profili (np. Folder bezpieczny) nie są dostępne dla aplikacji: zapytanie rzuca SecurityException.
        val pkgs=runCatching { c.packageManager.getPackagesForUid(it.uid)?.toList() }.getOrNull().orEmpty()
        val name=when {
            pkgs.isEmpty() -> "UID "+it.uid
            pkgs.size<=3 -> pkgs.joinToString(" + ")
            else -> pkgs.take(2).joinToString(" + ")+" + ${pkgs.size-2}"
        }
        Counter(time,it.uid,epoch,name,it.mah,it.cpuMs,JSONObject(it.locks.toMap()).toString())
    }
    c.lens.db.counters().save(rows)
}
data class Totals(val label:String,var mah:Double=0.0,var cpu:Long=0,val night:MutableMap<String,Long> = mutableMapOf())
fun totals(rows:List<Counter>,from:Int,to:Int):List<Totals>{
    val result=mutableMapOf<String,Totals>()
    fun night(t:Long):Boolean {
        val h=Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).hour
        return if(from>to) h>=from || h<to else h in from until to
    }
    rows.groupBy { it.uid }.values.forEach { group->group.zipWithNext().forEach { (a,b)->
        if(a.epoch==b.epoch && a.label==b.label && b.time-a.time in 1..10_800_000) {
            val total=result.getOrPut(b.label){Totals(b.label)}
            if(a.mah!=null && b.mah!=null) total.mah+=(b.mah-a.mah).coerceAtLeast(0.0)
            if(a.cpu!=null && b.cpu!=null) total.cpu+=(b.cpu-a.cpu).coerceAtLeast(0)
            if(night(a.time) && night(b.time)) {
                val old=JSONObject(a.locks);val next=JSONObject(b.locks)
                for(key in next.keys()) total.night[key]=(total.night[key] ?: 0L)+(next.optLong(key)-old.optLong(key)).coerceAtLeast(0)
            }
        }
    } }
    return result.values.sortedByDescending {it.mah}
}
