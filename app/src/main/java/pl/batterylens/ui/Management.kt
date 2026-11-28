package pl.batterylens.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import pl.batterylens.data.*
import pl.batterylens.domain.*
import pl.batterylens.privileged.buckets
import kotlinx.coroutines.*

@Composable fun Apps(vm:LensModel,a:MainActivity,full:Boolean){
    val apps by vm.apps.collectAsState();val stats by vm.checkin.collectAsState()
    var query by remember {mutableStateOf("")};var filter by remember {mutableStateOf("Wszystkie")}
    var selected by remember {mutableStateOf<String?>(null)};var action by remember {mutableStateOf<Action?>(null)}
    LaunchedEffect(full){vm.ensureApps(full)}
    val loading by vm.loading.collectAsState()
    val row=apps.firstOrNull {it.pkg==selected}
    if(row!=null){
        androidx.activity.compose.BackHandler{selected=null}
        Column(Modifier.verticalScroll(rememberScrollState())){
            Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_wroc_do_listy)){selected=null};Title(row.label);Text(row.pkg)
            vm.controls.catalog[row.pkg]?.let {Text(it)}
            if(row.shared) Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_statystyki_wspolnego_uid_obejmuja_rowniez_inne_pakiety))
            row.drain?.details?.forEach { Text(it) }
            Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_ustawienia_aplikacji)){a.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+row.pkg)))}
            Btn(if(vm.controls.personal(row.pkg)) "Usuń moją ochronę" else "Chroń tę aplikację"){
                vm.controls.protect(row.pkg,!vm.controls.personal(row.pkg));vm.refresh()
            }
            if(row.protected) Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_pakiet_chroniony)) else {
                Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_zatrzymaj_procesy),full){action=Action("Zatrzymanie",row.pkg,"stop")}
                Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_ogranicz_tlo),full){action=Action("Ograniczenie",row.pkg,"ignore")}
                buckets.forEach { Btn("Kubełek · $it",full){action=Action("Kubełek",row.pkg,it)} }
                Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_wylacz_pakiet),full){action=Action("Pakiet",row.pkg,"disable-user")}
                Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_wlacz_pakiet),full){action=Action("Pakiet",row.pkg,"enable")}
                if(row.rare && remember { oneUi(a) }) Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_dodaj_do_glebokiego_uspienia_w_device_care)){a.care(1)}
            }
        }
        action?.let { act->Confirm("Zastosować zmianę?", "${act.kind} · ${row.pkg} → ${act.value}"+
            (if(row.system) "\nTo pakiet systemowy. Powiązane funkcje mogą przestać działać." else "")+
            (if(act.kind=="Zatrzymanie") "\nPonowne otwarcie aplikacji wznowi jej działanie. Stan procesów zostanie utracony." else ""),
            {action=null},{action=null;vm.task {vm.controls.apply(act);vm.message.value="Wykonano";vm.refresh()}}) }
        return
    }
    Column {
        Title(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_zuzycie_aplikacji))
        Text(if(full) "Szacunki systemowe od naładowania · według UID" else "Szacunki energii wymagają połączenia z Shizuku.")
        stats.awakePercent?.let {Text("Czas czuwania CPU przy wygaszonym ekranie · "+num(it,"%"))}
        OutlinedTextField(query,{query=it},label={Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_szukaj_aplikacji))},singleLine=true)
        Row(Modifier.horizontalScroll(rememberScrollState())){listOf("Wszystkie","Systemowe","Użytkownika","W tle").forEach { FilterChip(filter==it,{filter=it},{Text(it)}) }}
        Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_odswiez_dane),!loading){vm.refresh()}
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        LazyColumn {
            items(apps.filter { (it.pkg.contains(query,true)||it.label.contains(query,true)) && when(filter){
                "Systemowe"->it.system;"Użytkownika"->!it.system;"W tle"->it.rare;else->true
            } },key={it.pkg}) { r->
                ListItem(headlineContent={Text(r.label)},supportingContent={Text(r.pkg)},trailingContent={Text(num(r.drain?.mah,"mAh"))},
                    modifier=Modifier.clickable {selected=r.pkg})
            }
            items(stats.hardware){Text(it)}
        }
    }
}
@Composable fun Confirm(title:String,body:String,cancel:()->Unit,ok:()->Unit){
    AlertDialog(onDismissRequest=cancel,title={Text(title)},text={Text(body,Modifier.verticalScroll(rememberScrollState()))},
        confirmButton={TextButton(ok){Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_potwierdz))}},dismissButton={TextButton(cancel){Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_anuluj))}})
}
@Composable fun Journal(vm:LensModel,full:Boolean){
    val log by vm.changes.collectAsState(emptyList())
    var restore by remember {mutableStateOf<List<Change>>(emptyList())}
    val pending=log.filter { it.previous!=null && it.state!="Cofnięto" }
    Column { Title(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_dziennik_zmian))
        Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_przywroc_wszystko),full && pending.isNotEmpty()){restore=pending}
        if(log.isEmpty()) Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_wykonane_zmiany_pojawia_sie_tutaj))
        LazyColumn { items(log,key={it.id}) { ch->
            ListItem(headlineContent={Text(ch.kind+" · "+ch.target)},supportingContent={Text("${ch.previous ?: "—"} → ${ch.value}\n${ch.state}")},
                trailingContent={if(ch in pending) Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_cofnij),full){restore=listOf(ch)}})
        } }
    }
    if(restore.isNotEmpty()) Confirm("Przywrócić poprzednie wartości?",restore.joinToString("\n"){it.target+" → "+it.previous},
        {restore=emptyList()},{ val list=restore;restore=emptyList();vm.task {
            val errors=list.mapNotNull { runCatching {vm.controls.undo(it)}.exceptionOrNull()?.message }
            vm.message.value="Przywrócono ${list.size-errors.size}/${list.size}. "+errors.firstOrNull().orEmpty()
        } })
}
@Composable fun Rules(vm:LensModel,full:Boolean){
    var name by remember {mutableStateOf("")}
    var p by remember {mutableStateOf(Profile(20,30000,60))}
    var preview by remember {mutableStateOf<List<Action>?>(null)}
    var settings by remember {mutableStateOf<Map<String,List<String>>>(emptyMap())}
    val scope=rememberCoroutineScope()
    LaunchedEffect(Unit){name=vm.profiles.active()}
    LaunchedEffect(name){if(name.isNotEmpty()) p=vm.profiles.get(name)}
    LaunchedEffect(full){if(full) settings=runCatching {vm.controls.discovered()}.getOrDefault(emptyMap())}
    Column(Modifier.verticalScroll(rememberScrollState())){
        Title(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_profile_i_automatyzacja))
        Row(Modifier.horizontalScroll(rememberScrollState())){profileNames.forEach { FilterChip(name==it,{scope.launch { vm.profiles.select(it);name=it }},{Text(it)}) }}
        Text("Niski poziom · ${p.threshold}%");Slider(p.threshold.toFloat(),{p=p.copy(threshold=it.toInt())},valueRange=5f..50f)
        Text("Temperatura ostrzeżenia · ${p.hot} °C");Slider(p.hot.toFloat(),{p=p.copy(hot=it.toInt())},valueRange=35f..48f)
        Text("Alert ładowania · ${p.limit}%");Slider(p.limit.toFloat(),{p=p.copy(limit=it.toInt())},valueRange=60f..100f)
        Text("Godziny nocy · ${p.nightStart}:00 – ${p.nightEnd}:00")
        Slider(p.nightStart.toFloat(),{p=p.copy(nightStart=it.toInt())},valueRange=0f..23f)
        Slider(p.nightEnd.toFloat(),{p=p.copy(nightEnd=it.toInt())},valueRange=0f..23f)
        Row {listOf(60,120).forEach {FilterChip(p.hz==it,{p=p.copy(hz=it)},{Text("$it Hz")})}}
        Row {listOf(15,30,60).forEach {FilterChip(p.timeout==it*1000,{p=p.copy(timeout=it*1000)},{Text("$it s")})}}
        OutlinedTextField(p.targets,{p=p.copy(targets=it)},label={Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_pakiety_uzytkownika_oddzielone_przecinkami))})
        Row { Checkbox(p.idle,{p=p.copy(idle=it)});Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_po_15_min_wygaszenia_zatrzymaj_wybrane_pakiety_i_wymus_doze)) }
        Row { Checkbox(p.automatic,{p=p.copy(automatic=it)});Text(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_stosuj_reguly_automatycznie_podczas_monitorowania)) }
        Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_zapisz_profil)){val draft=p;val n=name;vm.task {
            draft.targets.split(',').map {it.trim()}.filter {it.isNotEmpty()}.forEach {
                require(!vm.controls.protected(it) && vm.controls.appInfo(it).flags and android.content.pm.ApplicationInfo.FLAG_SYSTEM==0){"Do reguł wybierz niechroniony pakiet użytkownika"}
            }
            vm.profiles.save(n,draft);vm.message.value="Zapisano profil"
        }}
        Btn(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_podglad_optymalizacji),full){scope.launch { runCatching { vm.profiles.plan(vm.controls,p) }.onSuccess { preview=it }.onFailure {vm.message.value=it.message.orEmpty()} }}
        if(settings.isNotEmpty()) Title(androidx.compose.ui.res.stringResource(pl.batterylens.R.string.ui_dostepne_ustawienia_ekranu))
        settings.forEach { (key,values)-> Text(key);Row {values.forEach {v->Btn(v){preview=listOf(Action("Ekran",key,v))}}} }
    }
    preview?.let { list->Confirm("Podgląd zmian",list.joinToString("\n"){it.target+" → "+it.value}.ifEmpty {"Brak obsługiwanych zmian"},
        {preview=null},{preview=null;vm.task {
            val errors=list.mapNotNull {runCatching {vm.controls.apply(it)}.exceptionOrNull()?.message}
            vm.message.value="Zastosowano lub już aktywne: ${list.size-errors.size}/${list.size}. "+errors.firstOrNull().orEmpty()
        }}) }
}


