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
