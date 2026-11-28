package pl.batterylens.domain

import pl.batterylens.data.Sample
import kotlin.math.abs

/** Szacunek czasu: do rozładowania albo do pełnego naładowania. */
data class Runtime(val minutes: Long, val charging: Boolean, val fromHistory: Boolean)

private const val MIN_CURRENT_MA = 30.0
private const val MAX_MINUTES = 7L * 24 * 60

/**
 * Szacuje czas pracy lub ładowania.
 *
 * Rozładowanie: średni pobór liczony z różnic licznika ładunku między kolejnymi próbkami
 * (także przez długie przerwy w nocy, gdy telefon śpi i próbek jest mało), z ostatnich 24 h.
 * Dopiero gdy historii jest mniej niż 30 min, używa bieżącego prądu.
 */
fun estimateRuntime(now: Sample, history: List<Sample>): Runtime? {
    val charge = now.charge ?: return null
    val current = abs(now.average ?: now.ma ?: return null)
    if (now.charging) {
        val level = now.level?.takeIf { it in 1..99 } ?: return null
        if (current < MIN_CURRENT_MA) return null
        val capacity = charge * 100.0 / level
        val hours = (capacity - charge) / 1000.0 / current
        return Runtime((hours * 60).toLong().coerceIn(1, MAX_MINUTES), charging = true, fromHistory = false)
    }
    val rate = historicalDrainMa(history, now.time)
    val ma = rate ?: current.takeIf { it >= MIN_CURRENT_MA } ?: return null
    val hours = charge / 1000.0 / ma
    return Runtime((hours * 60).toLong().coerceIn(1, MAX_MINUTES), charging = false, fromHistory = rate != null)
}

/** Średni pobór [mA] z różnic ładunku w okresach rozładowania z ostatnich 24 h; null przy < 30 min danych. */
fun historicalDrainMa(history: List<Sample>, now: Long): Double? {
    var drained = 0.0; var time = 0L
    history.asSequence().filter { it.time >= now - 86_400_000 }.zipWithNext().forEach { (a, b) ->
        val ca = a.charge; val cb = b.charge
        val dt = b.time - a.time
        if (!a.charging && !b.charging && ca != null && cb != null && dt in 1..21_600_000 && cb <= ca) {
            drained += (ca - cb); time += dt
        }
    }
    if (time < 1_800_000 || drained <= 0) return null
    return drained / 1000.0 / (time / 3_600_000.0)
}
