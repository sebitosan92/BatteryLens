package pl.batterylens.data

/** Punkt serii czasowej: czas w ms i wartość. */
data class Point(val time: Long, val value: Double)

/**
 * Redukuje serię do najwyżej [buckets] punktów (średnia w równych przedziałach czasu),
 * aby wykres z 30 dni (~86 tys. próbek) rysował się płynnie. Puste przedziały zostają pominięte,
 * dzięki czemu przerwy w pomiarach pozostają widoczne.
 */
fun downsample(points: List<Point>, buckets: Int): List<Point> {
    if (points.size <= buckets || buckets <= 0) return points
    val start = points.first().time
    val span = points.last().time - start + 1
    val sum = DoubleArray(buckets); val time = LongArray(buckets); val count = IntArray(buckets)
    for (p in points) {
        val i = ((p.time - start).toDouble() / span * buckets).toInt().coerceIn(0, buckets - 1)
        sum[i] += p.value; time[i] += p.time - start; count[i]++
    }
    return (0 until buckets).filter { count[it] > 0 }.map { Point(start + time[it] / count[it], sum[it] / count[it]) }
}

/** Maksymalna przerwa między punktami, przy której linia wykresu jest jeszcze ciągła. */
fun maxGap(points: List<Point>, sampleGap: Long = 120_000): Long {
    if (points.size < 2) return sampleGap
    val bucket = (points.last().time - points.first().time) / points.size
    return maxOf(sampleGap, bucket * 3)
}
