package pl.batterylens.monitor

import android.app.*
import android.content.*
import android.os.IBinder
import androidx.work.*
import androidx.glance.appwidget.updateAll
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import pl.batterylens.*
import pl.batterylens.data.*
import pl.batterylens.domain.*
import pl.batterylens.ui.MainActivity
import java.time.LocalTime
import java.util.concurrent.TimeUnit
import kotlin.math.abs

fun Sample.summary()=listOfNotNull(level?.let{"$it%"},ma?.let{"%.0f mA".format(it)},mw?.let{"%.2f W".format(it/1000)}).joinToString(" · ")
/** Otwiera aplikację, opcjonalnie na wskazanym ekranie (np. „analysis”, „apps/pakiet”). */
fun Context.openApp(route:String?=null)=PendingIntent.getActivity(this,route?.hashCode() ?: 0,
    Intent(this,MainActivity::class.java).apply { route?.let { putExtra(MainActivity.EXTRA_ROUTE,it) } },
    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
/** Przycisk w powiadomieniu otwierający ekran aplikacji. */
data class NoticeAction(val label:String,val route:String)
internal fun Context.notice(channel:String,title:String,body:String,route:String?=null,actions:List<NoticeAction> = emptyList()):Notification =
    Notification.Builder(this,channel)
        .setSmallIcon(pl.batterylens.R.drawable.ic_bolt).setContentTitle(title).setContentText(body)
        .setStyle(Notification.BigTextStyle().bigText(body)).setContentIntent(openApp(route)).setOnlyAlertOnce(true).setAutoCancel(route!=null)
        .apply { actions.forEach { a -> addAction(Notification.Action.Builder(null,a.label,openApp(a.route)).build()) } }
        .build()
internal fun Context.channels():NotificationManager = getSystemService(NotificationManager::class.java).apply {
    createNotificationChannel(NotificationChannel("monitor",getString(pl.batterylens.R.string.monitor_channel),NotificationManager.IMPORTANCE_LOW))
    createNotificationChannel(NotificationChannel("alerts",getString(pl.batterylens.R.string.alerts_channel),NotificationManager.IMPORTANCE_DEFAULT))
    createNotificationChannel(NotificationChannel("reports",getString(pl.batterylens.R.string.reports_channel),NotificationManager.IMPORTANCE_LOW))
}
/**
 * Przypomnienie o Shizuku: jeśli było połączone, a po restarcie telefonu nie działa, jedno powiadomienie na restart.
 * Odczekuje 3 min od startu monitora, żeby nie alarmować, zanim Shizuku zdąży się połączyć.
 */
/** Wyzwalacze reguł monitora. Tylko część z nich jest alertem dla użytkownika. */
enum class Trigger { LOW, HOT, LIMIT, PLUGGED, NIGHT, SCREEN_OFF, DRAIN }

/**
 * Powiadomienie dla wyzwalacza, z przyciskiem prowadzącym do właściwego ekranu.
 * NIGHT i SCREEN_OFF to wewnętrzne wyzwalacze reguł (bez powiadomienia); PLUGGED to jednorazowa wskazówka.
 */
private fun Context.alert(manager:NotificationManager,meta:android.content.SharedPreferences,t:Trigger,v:Sample,p:Profile,sinceOff:Long,off:Sample?,cpu:String) {
    val pct={ x:Int -> "$x%" }
    when(t) {
        Trigger.LOW -> manager.notify(10,notice("alerts",getString(pl.batterylens.R.string.al_low_title,v.level ?: 0),
            getString(pl.batterylens.R.string.al_low_body),route="optimize",actions=listOf(NoticeAction(getString(pl.batterylens.R.string.nav_profiles),"optimize"))))
        Trigger.HOT -> manager.notify(11,notice("alerts",getString(pl.batterylens.R.string.al_hot_title,pl.batterylens.ui.screens.fmt(v.temp ?: 0.0,1)),
            getString(if(v.charging) pl.batterylens.R.string.al_hot_charging else pl.batterylens.R.string.al_hot_body)+
                (if(cpu.isNotEmpty()) " "+getString(pl.batterylens.R.string.al_hot_cpu,cpu) else ""),
            route="more/hardware",actions=listOf(NoticeAction(getString(pl.batterylens.R.string.nav_apps),"apps"))))
        Trigger.LIMIT -> manager.notify(12,notice("alerts",getString(pl.batterylens.R.string.al_limit_title,pct(v.level ?: 0)),
            getString(pl.batterylens.R.string.al_limit_body),route="more/hardware"))
        Trigger.DRAIN -> {
            val rate=((off?.level ?: 0)-(v.level ?: 0))/(sinceOff/3_600_000.0)
            manager.notify(13,notice("alerts",getString(pl.batterylens.R.string.al_drain_title),
                getString(pl.batterylens.R.string.al_drain_body,pl.batterylens.ui.screens.fmt(rate,1)),route="analysis",
                actions=listOf(NoticeAction(getString(pl.batterylens.R.string.nav_apps),"apps"))))
        }
        Trigger.PLUGGED -> if(!meta.getBoolean("plugTipShown",false)) {
            meta.edit().putBoolean("plugTipShown",true).apply()
            manager.notify(14,notice("alerts",getString(pl.batterylens.R.string.al_plug_title),getString(pl.batterylens.R.string.al_plug_body),route="more/hardware"))
        }
        Trigger.NIGHT,Trigger.SCREEN_OFF -> {}
    }
}

private val serviceStart=System.currentTimeMillis()
private fun Context.checkShizuku(manager:NotificationManager,meta:android.content.SharedPreferences,now:Long) {
    if(lens.bridge.available) { meta.edit().putBoolean("shizukuSeen",true).apply(); manager.cancel(5); return }
    if(!meta.getBoolean("shizukuSeen",false) || now-serviceStart<3*60_000) return
    val boot=android.provider.Settings.Global.getInt(contentResolver,android.provider.Settings.Global.BOOT_COUNT,-1)
    if(meta.getInt("shizukuWarnedBoot",-2)==boot) return
    meta.edit().putInt("shizukuWarnedBoot",boot).apply()
    manager.notify(5,notice("alerts",getString(pl.batterylens.R.string.shz_lost_title),getString(pl.batterylens.R.string.shz_lost_body),route="more/access"))
}

class Monitor:Service() {
    companion object {
        /** Czy usługa działa w tym procesie (po aktualizacji/zabiciu procesu zawsze false). */
        @Volatile var running=false; private set
    }
    private val scope=CoroutineScope(SupervisorJob()+Dispatchers.IO)
    private var running:Job?=null
    private val meta by lazy { getSharedPreferences("monitor",0) }
    /** Zdarzenia ekranu i zasilania budzą pętlę od razu (np. zdjęcie wymuszonego Doze po włączeniu ekranu). */
    private val wake=Channel<Unit>(Channel.CONFLATED)
    private val events=object:BroadcastReceiver(){ override fun onReceive(c:Context,i:Intent){ wake.trySend(Unit) } }
    override fun onCreate(){
        super.onCreate()
        registerReceiver(events,IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_POWER_CONNECTED); addAction(Intent.ACTION_POWER_DISCONNECTED)
        },RECEIVER_NOT_EXPORTED)
    }
    override fun onBind(i:Intent?):IBinder?=null
    override fun onStartCommand(i:Intent?,flags:Int,startId:Int):Int {
        val manager=channels()
        startForeground(1,notice("monitor",getString(pl.batterylens.R.string.app_name),getString(pl.batterylens.R.string.mon_starting)))
        Monitor.running=true
        meta.edit().putBoolean("enabled",true).apply()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork("monitor",ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<Watchdog>(60,TimeUnit.MINUTES).build())
        scope.launch { runCatching { val pr=Profiles(this@Monitor); NightReportWorker.schedule(this@Monitor,pr.get(pr.active()).nightEnd) } }
        if(running?.isActive!=true) running=scope.launch {
            val meter=lens.meter; val profiles=Profiles(this@Monitor); val controls=Controls(this@Monitor)
            val dao=lens.db.ledger()
            var off:Sample?=null; var lastMaintenance=0L; var lastCounters=0L; var lastPublish=0L; var wasScreen=false
            var triggers=emptySet<Trigger>()
            while(isActive) {
                var interval=60_000L
                try {
                    val v=meter.sample(); dao.add(v)
                    val selected=profiles.active()
                    val base=profiles.get(selected)
                    val hour=LocalTime.now().hour
                    val night=if(base.nightStart>base.nightEnd) hour>=base.nightStart || hour<base.nightEnd else hour in base.nightStart until base.nightEnd
                    val name=if(night && base.automatic) "Noc" else selected
                    val p=if(name==selected) base else profiles.get(name)
                    if(v.screen || v.charging) off=null else if(off==null) off=v
                    val sinceOff=off?.let { v.time-it.time } ?: 0L
                    interval=sampleInterval(v.screen,v.charging,sinceOff)
                    // Powiadomienie i zapis stanu tylko gdy ktoś może je zobaczyć (przy wygaszonym ekranie co 10 min).
                    if(shouldPublish(v.screen,v.time-lastPublish)) {
                        lastPublish=v.time
                        meta.edit().putLong("beat",v.time).putString("summary",v.summary()).putString("profile",name)
                            .putInt("level",v.level ?: -1).putFloat("mw",v.mw?.toFloat() ?: Float.NaN).putFloat("temp",v.temp?.toFloat() ?: Float.NaN).apply()
                        if(v.screen) runCatching { android.service.quicksettings.TileService.requestListeningState(this@Monitor,ComponentName(this@Monitor,LensTile::class.java)) }
                        manager.notify(1,notice("monitor",v.summary(),getString(pl.batterylens.domain.profileLabel(name))))
                    }
                    if(v.screen && !wasScreen) runCatching { LensWidget().updateAll(this@Monitor) }
                    wasScreen=v.screen
                    val now=buildSet {
                        if(v.level!=null && v.level<p.threshold && !v.charging) add(Trigger.LOW)
                        if(v.temp!=null && v.temp>=p.hot) add(Trigger.HOT)
                        if(v.charging && v.level!=null && v.level>=p.limit) add(Trigger.LIMIT)
                        if(v.charging) add(Trigger.PLUGGED)
                        if(night && name=="Noc") add(Trigger.NIGHT)
                        if(sinceOff>=900000) add(Trigger.SCREEN_OFF)
                        if(sinceOff>=1800000 && (off?.level ?: 0)-(v.level ?: 100)>3.0*sinceOff/3600000) add(Trigger.DRAIN)
                    }
                    val changes=now-triggers
                    val cpuReport = if(Trigger.HOT in changes && lens.bridge.available) runCatching {
                        captureCounters(this@Monitor,v.time)
                        val recent=totals(lens.db.counters().read(v.time-1800000),p.nightStart,p.nightEnd)
                        recent.filter {it.cpu>0}.sortedByDescending {it.cpu}.take(3).joinToString { appName(it.label)+" ("+it.cpu/1000+" s)" }
                    }.getOrNull().orEmpty() else ""
                    for(flag in changes) alert(manager,meta,flag,v,p,sinceOff,off,cpuReport)
                    // Doze wymuszony przez monitor zdejmujemy po włączeniu ekranu lub podłączeniu ładowarki.
                    if((v.screen || v.charging) && meta.getBoolean("forcedIdle",false) && lens.bridge.available) {
                        runCatching { controls.apply(Action(Kind.DOZE,"urządzenie","unforce")) }
                            .onSuccess { meta.edit().putBoolean("forcedIdle",false).apply() }
                            .onFailure { manager.notify(3,notice("alerts",getString(pl.batterylens.R.string.mon_doze_failed),it.message.orEmpty())) }
                    }
                    if(base.automatic && lens.bridge.available) {
                        val actions=mutableListOf<Action>()
                        if(changes.any { it==Trigger.LOW || it==Trigger.NIGHT }) actions+=profiles.plan(controls,p)
                        if(Trigger.SCREEN_OFF in changes && p.idle) {
                            p.targets.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { actions+=Action(Kind.STOP,it,"stop") }
                            actions+=Action(Kind.DOZE,"urządzenie","force-idle")
                        }
                        for(a in actions) runCatching { controls.apply(a) }.onSuccess {
                            if(a.kind==Kind.DOZE && a.value=="force-idle") meta.edit().putBoolean("forcedIdle",true).apply()
                        }.onFailure {
                            manager.notify(3,notice("alerts",getString(pl.batterylens.R.string.mon_rule_skipped),it.message.orEmpty()))
                        }
                    }
                    triggers=now
                    checkShizuku(manager,meta,v.time)
                    if(v.time-lastCounters>=COUNTER_INTERVAL_MS && lens.bridge.available) {
                        lastCounters=v.time
                        runCatching { captureCounters(this@Monitor,v.time) }.onFailure { android.util.Log.w("BatteryLens","Migawka UID",it) }
                    }
                    if(v.time-lastMaintenance>=COUNTER_INTERVAL_MS) {
                        lastMaintenance=v.time
                        val keep=AppSettings.retentionMs(this@Monitor)
                        lens.db.counters().prune(v.time-keep)
                        dao.prune(v.time-keep)
                        lens.db.audit().prune(v.time-keep)
                        runCatching { recordHealth(v.time) }
                        LensWidget().updateAll(this@Monitor)
                    }
                } catch(e:CancellationException){throw e}
                catch(e:Exception){android.util.Log.w("BatteryLens","Próbka monitora",e)}
                withTimeoutOrNull(interval){ wake.receive() }
            }
        }
        return START_STICKY
    }
    override fun onDestroy(){ Monitor.running=false; runCatching { unregisterReceiver(events) }; scope.cancel(); super.onDestroy() }
}
/** Zapisuje dzienny punkt kondycji baterii (mediana pojemności szacowanej z dzisiejszych próbek). */
private suspend fun Context.recordHealth(now:Long) {
    val zone=java.time.ZoneId.systemDefault()
    val day=java.time.Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    val samples=lens.db.ledger().history(day.atStartOfDay(zone).toInstant().toEpochMilli())
    healthPoint(day.toEpochDay(),samples)?.let { lens.db.audit().health(it) }
}

class Watchdog(c:Context,p:WorkerParameters):CoroutineWorker(c,p) {
    override suspend fun doWork():Result {
        val c=applicationContext; val meta=c.getSharedPreferences("monitor",0)
        c.lens.db.ledger().prune(System.currentTimeMillis()-AppSettings.retentionMs(c))
        c.lens.db.counters().prune(System.currentTimeMillis()-AppSettings.retentionMs(c))
        if(meta.getBoolean("enabled",false) && System.currentTimeMillis()-meta.getLong("beat",0)>20*60_000) {
            // Aplikacja z wyjątkiem od optymalizacji może wznowić usługę z tła; inaczej prosimy o otwarcie aplikacji.
            val restarted=runCatching { c.startForegroundService(Intent(c,Monitor::class.java)) }.isSuccess
            if(!restarted) c.channels().notify(2,c.notice("alerts",c.getString(pl.batterylens.R.string.mon_gap_title),c.getString(pl.batterylens.R.string.mon_gap_body)))
        }
        return Result.success()
    }
}




