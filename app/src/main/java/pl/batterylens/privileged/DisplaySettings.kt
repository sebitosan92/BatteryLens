package pl.batterylens.privileged

import org.json.JSONArray

data class DisplaySetting(val role:String,val values:List<String>,val oneUi:Boolean)
val displaySettings:Map<String,DisplaySetting> by lazy {
    val stream=DisplaySetting::class.java.getResourceAsStream("/display-settings.json")
    if(stream==null) emptyMap() else {
        val array=JSONArray(stream.bufferedReader().use { it.readText() })
        (0 until array.length()).associate { i->
            val row=array.getJSONObject(i);val values=row.getJSONArray("values")
            row.getString("key") to DisplaySetting(row.getString("role"),(0 until values.length()).map(values::getString),row.optBoolean("oneUi"))
        }
    }
}
