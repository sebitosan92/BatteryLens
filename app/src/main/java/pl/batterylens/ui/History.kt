package pl.batterylens.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import pl.batterylens.lens
import pl.batterylens.data.Sample
import java.text.DateFormat
import java.util.Date
import kotlin.math.*

@Composable fun History(vm:LensModel){
    var days by remember { mutableIntStateOf(1) }
    val last by vm.latest.collectAsState(null)
    // Pełny odczyt historii co 5 min zamiast przy każdej nowej próbce (wcześniej co 30 s, do 86 tys. wierszy).
    val rows by produceState(emptyList<Sample>(),days,last?.time?.div(300_000)){
        value=vm.dao.history(System.currentTimeMillis()-days*86400000L)
    }
    val csv=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")){ it?.let { vm.export(it,false) } }
    val json=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){ it?.let { vm.export(it,true) } }
    Column(Modifier.verticalScroll(rememberScrollState())){
        Title(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_historia_i_raport))
        Row { listOf(1,7,30).forEach { FilterChip(days==it,{days=it},{Text(if(it==1) "1 dzień" else "$it dni")}) } }
        Row { Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_eksport_csv)){csv.launch("BatteryLens.csv")};Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_eksport_json)){json.launch("BatteryLens.json")} }
        if(rows.isEmpty()) {Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_brak_probek_w_tym_okresie_wlacz_monitor_w_zakladce_pomiary));return@Column}
        var metric by remember {mutableStateOf("Poziom")}
        Row { listOf("Poziom","Moc","Temperatura").forEach { FilterChip(metric==it,{metric=it},{Text(it)}) } }
        fun value(s:Sample)=when(metric){"Moc"->s.mw;"Temperatura"->s.temp;else->s.level?.toDouble()}
        val points=remember(rows,metric){ pl.batterylens.data.downsample(rows.mapNotNull { v->value(v)?.let { pl.batterylens.data.Point(v.time,it) } },720) }
        val gap=remember(points){ pl.batterylens.data.maxGap(points) }
        val lo=points.minOfOrNull { it.value } ?: 0.0; val hi=points.maxOfOrNull { it.value } ?: 0.0
        val start=rows.first().time;val end=rows.last().time
        val color=MaterialTheme.colorScheme.primary
        val unit=when(metric){"Moc"->"mW";"Temperatura"->"°C";else->"%"}
        Text("Zakres · "+num(lo,unit)+" – "+num(hi,unit))
        Canvas(Modifier.fillMaxWidth().height(150.dp)){
            fun pos(p:pl.batterylens.data.Point)=Offset(size.width*((p.time-start).toDouble()/(end-start).coerceAtLeast(1)).toFloat(),
                size.height*(1-((p.value-lo)/(hi-lo).coerceAtLeast(0.001))).toFloat())
            points.asSequence().zipWithNext().forEach { (a,b)->if(b.time-a.time<=gap) drawLine(color,pos(a),pos(b),2.dp.toPx()) }
            if(points.size==1) drawCircle(color,3.dp.toPx(),pos(points.first()))
        }
        var cursor by remember {mutableFloatStateOf(1f)}
        Slider(cursor,{cursor=it})
        val selected=rows[((rows.size-1)*cursor).roundToInt()]
        Text(DateFormat.getDateTimeInstance().format(Date(selected.time))+" · "+num(value(selected),unit))
        Text("Pierwszy plan · "+(selected.foreground ?: "brak danych"))
        Title(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_podsumowanie_okresu))
        val segments=remember(rows){rows.zipWithNext().filter { (a,b)-> b.time-a.time in 1..120000 && a.screen==b.screen && a.charging==b.charging }}
        val modes=remember(segments){ listOf("Ekran włączony","Ekran wyłączony","Doze").map { mode->
            val group=segments.filter { (a,_)->when(mode){"Doze"->a.idle;"Ekran włączony"->a.screen;else->!a.screen} }
            val duration=group.sumOf { (a,b)->b.time-a.time }
            val power=group.filter { (a,_)->a.mw!=null && !a.charging }
            val mean=power.takeIf{it.isNotEmpty()}?.let { it.sumOf{(a,b)->abs(a.mw!!)*(b.time-a.time)}/it.sumOf{(a,b)->b.time-a.time} }
            "$mode · ${duration/60000} min · "+num(mean,"mW")
        } }
        modes.forEach { Text(it) }
        val ranking by produceState(emptyList<pl.batterylens.data.Totals>(),days,last?.time?.div(900000)){
            val profile=vm.profiles.get(vm.profiles.active())
            value=pl.batterylens.data.totals(vm.app.lens.db.counters().read(System.currentTimeMillis()-days*86400000L),profile.nightStart,profile.nightEnd)
        }
        Title(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_zuzycie_aplikacji_w_okresie))
        if(ranking.isEmpty()) Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_podlacz_shizuku_i_zbierz_dwa_odczyty_monitora_w_odstepie_15_mi))
        ranking.take(5).forEach { Text(it.label+" · "+num(it.mah,"mAh")) }
        ranking.flatMap { app->app.night.filterValues { it>=60000 }.map { (lock,time)->time to (app.label+" · "+lock) } }
            .sortedByDescending { it.first }.take(3).forEach { Text("Nocny wakelock · "+it.second+" · "+it.first/60000+" min") }
        val log by vm.changes.collectAsState(emptyList())
        log.firstOrNull { it.state=="Wykonano" && it.kind in setOf("Ekran","Ograniczenie","Kubełek") && it.time in start..end }?.let { change->
            fun rate(before:Boolean):Double? {
                val subset=segments.filter { (a,b)->!a.screen && !a.charging && a.ma!=null &&
                    if(before) a.time>=change.time-86400000 && b.time<=change.time else a.time>=change.time && b.time<=change.time+86400000 }
                val t=subset.sumOf { (a,b)->b.time-a.time }
                return if(t>=1800000) subset.sumOf { (a,b)->abs(a.ma!!)*(b.time-a.time) }/t else null
            }
            val before=rate(true);val after=rate(false)
            Text("Pobór przy wygaszonym ekranie przed / po zmianie · "+num(before,"mA")+" / "+num(after,"mA"))
            if(before!=null && after!=null && before>0 && after>0)
                Text("Model dla 1000 mAh · różnica "+num(1000/after-1000/before,"h")+" przy podobnym obciążeniu")
        }
        val observed=remember(segments){ segments.filter { (a,_)->a.ma!=null && !a.charging }.groupBy { it.first.foreground }.filterKeys { it!=null }.mapValues { (_,pairs)->
            pairs.sumOf { (a,b)->if(!a.charging) abs(a.ma ?: 0.0)*(b.time-a.time)/3600000 else 0.0 }
        }.entries.sortedByDescending { it.value }.take(5) }
        if(observed.isNotEmpty()) Title(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_pobor_telefonu_podczas_uzywania_aplikacji))
        observed.forEach { Text("${it.key} · "+num(it.value,"mAh")) }
    }
}



