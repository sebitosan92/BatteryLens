package pl.batterylens.domain

import pl.batterylens.data.Sample
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.abs

/** Okres w czasie [start, end) w ms. */
data class Window(val start: Long, val end: Long)

/** Podsumowanie okresu: czas ekranu, ile procent ubyło przy rozładowaniu, średni pobór i najbardziej prądożerna aplikacja. */
data class PeriodStats(
    val window: Window,
    val screenMs: Long,
    val dischargePct: Int,
    val chargedPct: Int,
    val drainMa: Double?,
    val topApp: String?,
    val covered: Boolean,
)

/** Raport nocy z porównaniem do poprzednich nocy. */
data class NightReport(
    val window: Window,
    val dropPct: Int,
    val hours: Double,
    val pctPerHour: Double,
    val charged: Boolean,
    val usualPctPerHour: Double?,
) {
    /** -1 lepiej niż zwykle, 0 podobnie, 1 gorzej; null gdy brak porównania. */
    val comparison: Int? get() = usualPctPerHour?.takeIf { it > 0 }?.let {
        when { pctPerHour < it * 0.8 -> -1; pctPerHour > it * 1.25 -> 1; else -> 0 }
    }
}

/** Statystyki okresu z próbek monitora. */
fun periodStats(samples: List<Sample>, w: Window): PeriodStats {
    val inside = samples.filter { it.time >= w.start && it.time < w.end }
    var screen = 0L; var discharge = 0; var charged = 0
    val perApp = mutableMapOf<String, Double>()
    inside.zipWithNext().forEach { (a, b) ->
        val dt = b.time - a.time
        if (dt in 1..120_000 && a.screen) screen += dt
        val la = a.level; val lb = b.level
        if (la != null && lb != null) { if (lb < la && !b.charging) discharge += la - lb; if (lb > la) charged += lb - la }
        if (dt in 1..120_000 && a.foreground != null && a.ma != null && !a.charging) perApp.merge(a.foreground, abs(a.ma) * dt, Double::plus)
    }
    return PeriodStats(w, screen, discharge, charged, historicalDrainMa(inside, w.end), perApp.maxByOrNull { it.value }?.key,
        covered = inside.size >= 2 && inside.last().time - inside.first().time >= (w.end - w.start) / 2)
}

/** Okno ostatniej zakończonej nocy względem [now] (godziny nocy jak w profilu, np. 22–7). */
fun lastNight(now: Long, from: Int, to: Int, zone: ZoneId = ZoneId.systemDefault()): Window {
    val t = Instant.ofEpochMilli(now).atZone(zone)
    var endDate = t.toLocalDate()
    if (t.toLocalTime() < LocalTime.of(to, 0)) endDate = endDate.minusDays(1)
    val end = endDate.atTime(to, 0).atZone(zone)
    val startDate = if (from > to) endDate.minusDays(1) else endDate
    val start = startDate.atTime(from, 0).atZone(zone)
    return Window(start.toInstant().toEpochMilli(), end.toInstant().toEpochMilli())
}

/** Raport nocy z próbek; null gdy pomiary nie obejmują nocy. */
fun nightReport(samples: List<Sample>, w: Window, previousRates: List<Double>): NightReport? {
    val inside = samples.filter { it.time >= w.start && it.time <= w.end && it.level != null }
    if (inside.size < 2) return null
    val first = inside.first(); val last = inside.last()
    val hours = (last.time - first.time) / 3_600_000.0
    if (hours < 2) return null
    val charged = inside.any { it.charging }
    val drop = (first.level!! - last.level!!).coerceAtLeast(0)
    val rate = if (charged) 0.0 else drop / hours
    return NightReport(w, drop, hours, rate, charged, previousRates.takeIf { it.size >= 2 }?.average())
}

/** Początki ostatnich [days] dni kalendarzowych (od najstarszego), do raportu tygodnia. */
fun dayWindows(now: Long, days: Int, zone: ZoneId = ZoneId.systemDefault()): List<Window> {
    val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
    return (days - 1 downTo 0).map { back ->
        val d: LocalDate = today.minusDays(back.toLong())
        Window(d.atStartOfDay(zone).toInstant().toEpochMilli(), minOf(now, d.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()))
    }
}
