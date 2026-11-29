package pl.batterylens.domain

import android.content.Context
import androidx.datastore.preferences.core.*
import kotlinx.coroutines.flow.first
import pl.batterylens.preferences
import org.json.JSONObject

val profileNames=listOf("Zrównoważony","Maks. oszczędzanie","Gaming","Podróż","Noc")
/** Nazwa profilu do wyświetlenia (klucze zapisu pozostają stałe, niezależne od języka). */
fun profileLabel(name:String):Int = when(name) {
    "Maks. oszczędzanie" -> pl.batterylens.R.string.profile_max; "Gaming" -> pl.batterylens.R.string.profile_gaming
    "Podróż" -> pl.batterylens.R.string.profile_travel; "Noc" -> pl.batterylens.R.string.profile_night
    else -> pl.batterylens.R.string.profile_balanced
}
data class Profile(val threshold:Int,val timeout:Int,val hz:Int,val hot:Int=40,val limit:Int=85,
    val nightStart:Int=22,val nightEnd:Int=7,val targets:String="",val idle:Boolean=false,val automatic:Boolean=false)
class Profiles(private val c:Context) {
    private val nameKey=stringPreferencesKey("aktywny")
    suspend fun active()=c.preferences.data.first()[nameKey] ?: profileNames.first()
    suspend fun select(name:String){ require(name in profileNames); c.preferences.edit { it[nameKey]=name } }
    suspend fun get(name:String):Profile {
        val d=when(name) {
            "Maks. oszczędzanie" -> Profile(35,15000,60)
            "Gaming" -> Profile(15,60000,120)
            "Podróż" -> Profile(30,30000,60)
            "Noc" -> Profile(25,15000,60)
            else -> Profile(20,30000,60)
        }
        val j=JSONObject(c.preferences.data.first()[stringPreferencesKey(name)] ?: "{}")
        return Profile(j.optInt("low",d.threshold),j.optInt("timeout",d.timeout),j.optInt("hz",d.hz),j.optInt("hot",40),
            j.optInt("limit",85),j.optInt("from",22),j.optInt("to",7),j.optString("targets"),j.optBoolean("idle"),j.optBoolean("auto"))
    }
    suspend fun save(name:String,p:Profile) {
        val value=JSONObject().put("low",p.threshold).put("timeout",p.timeout).put("hz",p.hz).put("hot",p.hot)
            .put("limit",p.limit).put("from",p.nightStart).put("to",p.nightEnd).put("targets",p.targets)
            .put("idle",p.idle).put("auto",p.automatic)
        c.preferences.edit { it[stringPreferencesKey(name)]=value.toString() }
    }
    suspend fun plan(controls:Controls,p:Profile):List<Action> = buildList {
        controls.discovered().forEach { (key,_) ->
            val value=when(pl.batterylens.privileged.displaySettings[key.substringAfter('/')]?.role) {
                "rate" -> p.hz.toDouble().toString()
                // One UI: 0 = standardowa płynność (60 Hz), 1 = adaptacyjna (do 120 Hz).
                "rate_mode" -> if(p.hz>60) "1" else "0"
                "timeout" -> p.timeout.toString()
                "aod" -> "0"
                else -> null
            }
            if(value!=null) add(Action(Kind.SCREEN,key,value))
        }
        for(pkg in p.targets.split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct())
            if(!controls.protected(pkg) && controls.appInfo(pkg).flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM==0) add(Action(Kind.RESTRICT,pkg,"ignore"))
    }
}


