package pl.batterylens.domain

import pl.batterylens.data.Counter
import pl.batterylens.data.HealthPoint
import pl.batterylens.data.Sample
import java.time.Instant
import java.time.ZoneId

/**
 * Punkt kondycji z próbek jednego dnia: mediana pojemności szacowanej jako ładunek ÷ poziom.
 * Bierze tylko próbki z poziomem ≥ 40% (mniejszy błąd zaokrąglenia procentów). Za mało próbek → null.
 */
fun healthPoint(day: Long, samples: List<Sample>): HealthPoint? {
    val caps = samples.mapNotNull { s ->
        val level = s.level?.takeIf { it >= 40 } ?: return@mapNotNull null
        s.charge?.takeIf { it > 0 }?.let { it / 10.0 / level }
    }.sorted()
    if (caps.size < 5) return null
    return HealthPoint(day, caps[caps.size / 2], caps.size, samples.lastOrNull { (it.cycles ?: 0) > 0 }?.cycles)
}

/** Nawyki ładowania z historii próbek. */
data class ChargingHabits(
    val sessions: Int,
    val avgStartLevel: Int?,
    val avgEndLevel: Int?,
    val highEndShare: Double?,
    val overnight: Int,
)

/** Sesja ładowania: od pierwszej do ostatniej próbki z ładowaniem w ciągłym odcinku. */
fun chargingHabits(samples: List<Sample>, zone: ZoneId = ZoneId.systemDefault()): ChargingHabits {
    val sessions = mutableListOf<Pair<Sample, Sample>>()
    var start: Sample? = null; var last: Sample? = null
    for (s in samples) {
        if (s.charging) { if (start == null) start = s; last = s }
        else if (start != null) { sessions += start to last!!; start = null }
    }
    if (start != null) sessions += start to last!!
    val real = sessions.filter { (a, b) -> b.time - a.time >= 10 * 60_000 && a.level != null && b.level != null }
    val overnight = real.count { (a, b) ->
        val h = Instant.ofEpochMilli(a.time).atZone(zone).hour
        (h >= 21 || h < 4) && b.time - a.time >= 3 * 3_600_000
    }
    return ChargingHabits(
        sessions = real.size,
        avgStartLevel = real.takeIf { it.isNotEmpty() }?.map { it.first.level!! }?.average()?.toInt(),
        avgEndLevel = real.takeIf { it.isNotEmpty() }?.map { it.second.level!! }?.average()?.toInt(),
        highEndShare = real.takeIf { it.isNotEmpty() }?.let { l -> l.count { it.second.level!! >= 95 }.toDouble() / l.size },
        overnight = overnight,
    )
}

/**
 * Dzienne zużycie jednej aplikacji [mAh] z godzinnych migawek: suma przyrostów w obrębie dnia,
 * tylko w tym samym oknie batterystats i przy przerwach do 3 h (jak w rankingu okresu).
 */
fun dailyUsage(rows: List<Counter>, uid: Int, days: List<Window>): List<Double?> {
    val mine = rows.filter { it.uid == uid }.sortedBy { it.time }
    return days.map { w ->
        val inDay = mine.zipWithNext().filter { (a, b) -> b.time >= w.start && b.time < w.end && a.epoch == b.epoch && b.time - a.time in 1..10_800_000 }
        if (inDay.isEmpty()) null else inDay.sumOf { (a, b) -> if (a.mah != null && b.mah != null) (b.mah - a.mah).coerceAtLeast(0.0) else 0.0 }
    }
}
