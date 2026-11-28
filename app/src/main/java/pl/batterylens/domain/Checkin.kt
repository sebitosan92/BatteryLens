package pl.batterylens.domain

data class UidDrain(val uid:Int, var mah:Double?=null, var cpuMs:Long?=null, val locks:MutableMap<String,Long> = mutableMapOf(), val details:MutableList<String> = mutableListOf())
data class Checkin(val apps:Map<Int,UidDrain>, val awakePercent:Double?, val hardware:List<String>, val epoch:Long?=null)

fun parseCheckin(input:String): Checkin {
    val rows=mutableMapOf<Int,UidDrain>()
    val hardware=mutableListOf<String>()
    var epoch:Long?=null
    var awake:Double?=null
    for(line in input.lineSequence()) {
        val f=csvLine(line)
        if(f.size<5 || f[2]!="l" || f[0].toIntOrNull()==null) continue
        val uid=f[1].toIntOrNull() ?: continue
        fun n(i:Int)=f.getOrNull(i)?.toLongOrNull()?.takeIf { it>=0 }
        if(f[3]=="bt" && uid==0) {
            epoch=n(9)
            val off=n(10); val up=n(11)
            if(off!=null && off>0 && up!=null && up<=off) awake=100.0*up/off
        }
        if(f[3]=="pwi" && uid==0 && f[4]!="uid") {
            f.getOrNull(5)?.toDoubleOrNull()?.let { hardware.add("${f[4]} · $it mAh") }; continue
        }
        if(uid<=0) continue
        val app=rows.getOrPut(uid){UidDrain(uid)}
        if(f[3]=="cpu" && n(4)!=null && n(5)!=null) app.cpuMs=n(4)!!+n(5)!!
        if(f[3]=="wl") {val i=f.indexOf("p"); if(i>5) n(i-1)?.let {app.locks[f[4]]=it}}
        val detail=when(f[3]) {
            "ctf" -> {
                val label=mapOf("T" to "aktywna", "F" to "pierwszy plan","B" to "tło","FS" to "usługa pierwszoplanowa")[f[4]]
                val count=n(5)?.takeIf { it in 1..1024 }?.toInt()
                if(label!=null && count!=null && f.size>=6+count) {
                    val times=(6 until 6+count).mapNotNull(::n)
                    if(times.size==count) "CPU ($label) · ${times.sum()} ms" else null
                } else null
            }
            "pwi" -> { if(f[4]=="uid") { app.mah=f.getOrNull(5)?.toDoubleOrNull()
                f.getOrNull(7)?.toDoubleOrNull()?.let { app.details.add("Ekran · $it mAh") } }; null }
            "cpu" -> if(n(4)!=null && n(5)!=null) "CPU użytkownik / jądro · ${n(4)} / ${n(5)} ms" else null
            "wl" -> { val p=f.indexOf("p"); if(p>5 && n(p-1)!=null) "Wakelock ${f[4]} · ${n(p-1)} ms (częściowy)" else null }
            "wua" -> n(5)?.let { "Alarm ${f[4]} · $it wybudzeń" }
            "jb","sy" -> n(5)?.let { "${if(f[3]=="jb") "Zadanie" else "Synchronizacja"} ${f[4]} · $it ms" }
            "sr" -> n(5)?.let { "${if(f[4]=="-10000") "GPS" else "Czujnik "+f[4]} · $it ms" }
            "nt" -> if(n(7)!=null) "Sieć RX/TX [B] · komórkowa ${f[4]}/${f[5]}, Wi-Fi ${f[6]}/${f[7]}, Bluetooth ${n(14) ?: "?"}/${n(15) ?: "?"}" else null
            else -> null
        }
        detail?.let(app.details::add)
    }
    return Checkin(rows,awake,hardware,epoch)
}

internal fun csvLine(line:String):List<String> {
    val fields=mutableListOf<String>(); val field=StringBuilder()
    var quote=false; var i=0
    while(i<line.length) {
        val ch=line[i++]
        when {
            ch=='"' && quote && line.getOrNull(i)=='"' -> { field.append(ch); i++ }
            ch=='"' -> quote=!quote
            ch==',' && !quote -> { fields.add(field.toString()); field.clear() }
            else -> field.append(ch)
        }
    }
    fields.add(field.toString())
    return if(quote) emptyList() else fields
}

