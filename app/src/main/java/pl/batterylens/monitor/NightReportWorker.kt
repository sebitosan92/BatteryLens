package pl.batterylens.monitor

import android.app.Notification
import android.content.Context
import androidx.work.*
import pl.batterylens.R
import pl.batterylens.data.Sample
import pl.batterylens.data.totals
import pl.batterylens.domain.*
import pl.batterylens.lens
import pl.batterylens.AppSettings
import pl.batterylens.ui.screens.fmt
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.TimeUnit

/** Średnie tempo rozładowania [%/h] z poprzednich nocy (2.–8. noc wstecz), do porównania „jak zwykle”. */
fun usualNightRates(samples: List<Sample>, now: Long, from: Int, to: Int): List<Double> =
    (1..7).mapNotNull { back ->
        val w = lastNight(now - back * 86_400_000L, from, to)
        nightReport(samples, w, emptyList())?.takeIf { !it.charged }?.pctPerHour
    }

/**
 * Poranny raport nocy: raz dziennie, 30 min po końcu nocy z aktywnego profilu.
 * Zadanie planuje samo siebie na kolejny dzień; wyłączane w Ustawieniach.
 */
class NightReportWorker(c: Context, p: WorkerParameters) : CoroutineWorker(c, p) {
    override suspend fun doWork(): Result {
        val c = applicationContext
        val profiles = Profiles(c)
        val profile = profiles.get(profiles.active())
        try {
            if (!AppSettings.nightReport(c)) return Result.success()
            val now = System.currentTimeMillis()
            val samples = c.lens.db.ledger().history(now - 9 * 86_400_000L)
            val w = lastNight(now, profile.nightStart, profile.nightEnd)
            val meta = c.getSharedPreferences("monitor", 0)
            if (meta.getLong("nightReported", 0) == w.end) return Result.success()
            val report = nightReport(samples, w, usualNightRates(samples, w.end, profile.nightStart, profile.nightEnd)) ?: return Result.success()
            val waker = runCatching {
                totals(c.lens.db.counters().read(w.start - 3_600_000), profile.nightStart, profile.nightEnd)
                    .map { it.label to it.night.values.sum() }.filter { it.second >= 5 * 60_000 }.maxByOrNull { it.second }
            }.getOrNull()
            c.channels().notify(4, c.reportNotice(report, waker))
            meta.edit().putLong("nightReported", w.end).apply()
        } finally {
            schedule(c, profile.nightEnd)
        }
        return Result.success()
    }

    companion object {
        private const val NAME = "nightReport"
        /** Planuje raport na najbliższą godzinę końca nocy + 30 min. */
        fun schedule(c: Context, nightEnd: Int) {
            val now = LocalDateTime.now(ZoneId.systemDefault())
            var next = now.toLocalDate().atTime(nightEnd, 30)
            if (!next.isAfter(now)) next = next.plusDays(1)
            val delay = Duration.between(now, next).toMillis()
            WorkManager.getInstance(c).enqueueUniqueWork(NAME, ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<NightReportWorker>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build())
        }
        fun cancel(c: Context) { WorkManager.getInstance(c).cancelUniqueWork(NAME) }
    }
}

/** Treść raportu nocy zwykłym językiem. */
fun Context.reportNotice(r: NightReport, waker: Pair<String, Long>?): Notification {
    val title = if (r.charged) getString(R.string.nr_title_charged)
        else getString(R.string.nr_title, r.dropPct, fmt(r.hours, 1))
    val parts = buildList {
        if (!r.charged) add(getString(R.string.nr_rate, fmt(r.pctPerHour, 1)) + " " + getString(when (r.comparison) {
            -1 -> R.string.nr_better; 1 -> R.string.nr_worse; 0 -> R.string.nr_usual; else -> R.string.nr_no_history }))
        waker?.let { (label, ms) -> add(getString(R.string.nr_waker, appName(label), ms / 60_000)) }
    }
    val pkg = waker?.first?.split(" + ")?.first()?.takeIf { it.contains('.') }
    return notice("reports", title, parts.joinToString(" "), route = "analysis",
        actions = listOfNotNull(pkg?.let { NoticeAction(getString(R.string.nr_show_app), "apps/$it") }))
}

/** Nazwa aplikacji z etykiety migawki (pakiet albo kilka pakietów połączonych „ + ”). */
fun Context.appName(label: String): String = label.split(" + ").first().let { pkg ->
    runCatching { packageManager.getApplicationInfo(pkg, 0).loadLabel(packageManager).toString() }.getOrDefault(pkg)
}
