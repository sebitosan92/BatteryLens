package pl.batterylens.data

import org.junit.Assert.*
import org.junit.Test

class DownsampleTest {
    @Test fun shortSeriesIsUnchanged() {
        val p = listOf(Point(0, 1.0), Point(10, 2.0))
        assertSame(p, downsample(p, 100))
    }
    @Test fun longSeriesIsBoundedAndAveraged() {
        val p = (0 until 10_000).map { Point(it * 30_000L, (it % 2).toDouble()) }
        val r = downsample(p, 500)
        assertTrue(r.size <= 500)
        r.forEach { assertEquals(0.5, it.value, 0.2) }
        assertEquals(p.first().time.toDouble(), r.first().time.toDouble(), 600_000.0)
    }
    @Test fun gapsStayEmpty() {
        val p = (0 until 1000).map { Point(it * 1000L, 1.0) } + (0 until 1000).map { Point(10_000_000L + it * 1000L, 2.0) }
        val r = downsample(p, 100)
        // Przedziały z przerwy nie mają punktów, więc wynik jest krótszy niż liczba przedziałów.
        assertTrue(r.size < 100)
        assertEquals(1.0, r.first().value, 0.0); assertEquals(2.0, r.last().value, 0.0)
    }
}
