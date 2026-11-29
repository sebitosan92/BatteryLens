package pl.batterylens.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import pl.batterylens.ui.theme.*

/**
 * Prosty wykres słupkowy z etykietami pod słupkami i wartościami nad nimi; ostatni słupek wyróżniony.
 * Wartości null pokazane jako brak danych (pusty słupek).
 */
@Composable
fun BarChart(values: List<Double?>, labels: List<String>, valueLabel: (Double) -> String, description: String,
             modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary) {
    val grow = remember { Animatable(0f) }
    LaunchedEffect(values) { grow.snapTo(0f); grow.animateTo(1f, tween(700, easing = FastOutSlowInEasing)) }
    val max = values.filterNotNull().maxOrNull()?.takeIf { it > 0 } ?: 1.0
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val muted = color.copy(alpha = 0.55f)
    Column(modifier.semantics { contentDescription = description }) {
        Row(Modifier.fillMaxWidth()) {
            values.forEach { v ->
                Text(v?.let(valueLabel) ?: "—", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f), maxLines = 1)
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        Canvas(Modifier.fillMaxWidth().height(Size.ring / 2)) {
            val slot = size.width / values.size
            val w = slot * 0.56f
            values.forEachIndexed { i, v ->
                val x = slot * i + (slot - w) / 2
                drawRoundRect(track, Offset(x, 0f), androidx.compose.ui.geometry.Size(w, size.height), CornerRadius(w / 3))
                if (v != null && v > 0) {
                    val h = (size.height * (v / max).toFloat() * grow.value).coerceAtLeast(w / 2)
                    drawRoundRect(if (i == values.lastIndex) color else muted, Offset(x, size.height - h),
                        androidx.compose.ui.geometry.Size(w, h), CornerRadius(w / 3))
                }
            }
        }
        Spacer(Modifier.height(Spacing.xs))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            labels.forEach { l ->
                Text(l, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center, modifier = Modifier.weight(1f), maxLines = 1)
            }
        }
    }
}
