package pl.batterylens.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import pl.batterylens.data.Point
import pl.batterylens.ui.theme.*
import kotlin.math.abs

/** Widoczny zakres osi czasu (po przybliżeniu). */
data class Viewport(val start: Long, val end: Long)

/**
 * Wykres liniowy serii czasowej.
 * Jeden palec: kursor z wartością ([onSelect]). Dwa palce: przybliżanie i przesuwanie osi czasu.
 * Pionowy ruch jednym palcem nie jest przechwytywany, więc strona przewija się normalnie.
 */
@Composable
fun LineChart(
    points: List<Point>,
    gap: Long,
    viewport: Viewport,
    onViewport: (Viewport) -> Unit,
    selected: Point?,
    onSelect: (Point?) -> Unit,
    yLabel: (Double) -> String,
    xLabel: (Long) -> String,
    description: String,
    modifier: Modifier = Modifier,
    height: Dp = Size.ring,
    color: Color = MaterialTheme.colorScheme.primary,
    fullRange: Viewport = viewport,
) {
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(points) { reveal.snapTo(0f); reveal.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
    val measurer = rememberTextMeasurer()
    val grid = MaterialTheme.colorScheme.outlineVariant
    val label = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val cursorColor = MaterialTheme.colorScheme.onSurface
    val visible = remember(points, viewport) { points.filter { it.time in viewport.start..viewport.end } }
    val lo = visible.minOfOrNull { it.value } ?: 0.0
    val hi = visible.maxOfOrNull { it.value } ?: 1.0
    val span = (hi - lo).takeIf { it > 1e-6 } ?: 1.0
    val yMin = lo - span * 0.08; val yMax = hi + span * 0.08
    val currentViewport by rememberUpdatedState(viewport)
    val currentPoints by rememberUpdatedState(visible)

    Canvas(
        modifier.fillMaxWidth().height(height).semantics { contentDescription = description }
            .pointerInput(fullRange) {
                val left = 0f
                fun timeAt(x: Float): Long {
                    val v = currentViewport
                    return v.start + ((x - left) / size.width * (v.end - v.start)).toLong()
                }
                fun nearest(x: Float): Point? = currentPoints.minByOrNull { abs(it.time - timeAt(x)) }
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    onSelect(nearest(down.position.x))
                    var dx = 0f; var dy = 0f
                    var scrubbing = false
                    do {
                        val event = awaitPointerEvent()
                        val pressed = event.changes.filter { it.pressed }
                        if (pressed.size >= 2) {
                            val zoom = event.calculateZoom(); val pan = event.calculatePan(); val c = event.calculateCentroid()
                            val v = currentViewport
                            val width = v.end - v.start
                            val minSpan = 30L * 60_000
                            val newWidth = (width / zoom).toLong().coerceIn(minSpan, fullRange.end - fullRange.start)
                            val anchor = timeAt(c.x)
                            var start = anchor - ((anchor - v.start) * newWidth / width.coerceAtLeast(1))
                            start -= (pan.x / size.width * newWidth).toLong()
                            start = start.coerceIn(fullRange.start, fullRange.end - newWidth)
                            onViewport(Viewport(start, start + newWidth))
                            event.changes.forEach { it.consume() }
                        } else if (pressed.size == 1) {
                            val ch = pressed[0]
                            dx += abs(ch.position.x - ch.previousPosition.x); dy += abs(ch.position.y - ch.previousPosition.y)
                            if (!scrubbing && dy > dx && dy > viewConfiguration.touchSlop) break
                            if (dx > viewConfiguration.touchSlop) scrubbing = true
                            if (scrubbing) { onSelect(nearest(ch.position.x)); ch.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            },
    ) {
        val labelH = 18f * density
        val chartH = size.height - labelH
        val v = viewport
        val w = (v.end - v.start).coerceAtLeast(1).toFloat()
        fun pos(p: Point) = Offset(((p.time - v.start) / w) * size.width, (chartH * (1 - (p.value - yMin) / (yMax - yMin))).toFloat())

        // Siatka pozioma z etykietami wartości.
        for (i in 0..2) {
            val value = lo + span * i / 2
            val y = (chartH * (1 - (value - yMin) / (yMax - yMin))).toFloat()
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 8f)))
            drawLabel(measurer, yLabel(value), label, Offset(0f, y - labelH), size.width)
        }
        // Etykiety osi czasu.
        listOf(0f, 0.5f, 1f).forEach { f ->
            val text = xLabel(v.start + (w * f).toLong())
            val layout = measurer.measure(text, label)
            val x = (size.width * f - layout.size.width * f).coerceIn(0f, size.width - layout.size.width)
            drawText(layout, topLeft = Offset(x, chartH + 2f))
        }

        clipRect(right = size.width * reveal.value, bottom = chartH) {
            // Linie i wypełnienie gradientem dla każdego ciągłego odcinka (przerwy w pomiarach zostają puste).
            var segment = mutableListOf<Offset>()
            fun flush() {
                if (segment.size >= 2) {
                    val line = Path().apply { moveTo(segment[0].x, segment[0].y); segment.drop(1).forEach { lineTo(it.x, it.y) } }
                    val fill = Path().apply { addPath(line); lineTo(segment.last().x, chartH); lineTo(segment[0].x, chartH); close() }
                    drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = 0.28f), color.copy(alpha = 0f)), endY = chartH))
                    drawPath(line, color, style = Stroke(2.5f * density, cap = StrokeCap.Round))
                } else if (segment.size == 1) drawCircle(color, 2.5f * density, segment[0])
                segment = mutableListOf()
            }
            var prev: Point? = null
            for (p in visible) {
                if (prev != null && p.time - prev.time > gap) flush()
                segment += pos(p); prev = p
            }
            flush()
        }
        selected?.takeIf { it.time in v.start..v.end }?.let { s ->
            val o = pos(s)
            drawLine(cursorColor.copy(alpha = 0.5f), Offset(o.x, 0f), Offset(o.x, chartH), 1.5f * density)
            drawCircle(color, 6f * density, o)
            drawCircle(cursorColor, 3f * density, o)
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawLabel(
    m: TextMeasurer, text: String, style: androidx.compose.ui.text.TextStyle, at: Offset, maxX: Float,
) {
    val layout = m.measure(text, style)
    drawText(layout, topLeft = Offset(at.x.coerceAtMost(maxX - layout.size.width), at.y.coerceAtLeast(0f)))
}
