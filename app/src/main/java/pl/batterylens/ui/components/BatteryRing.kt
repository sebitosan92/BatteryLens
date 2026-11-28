package pl.batterylens.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import pl.batterylens.ui.theme.*

/** Poziom naładowania → stan semantyczny pierścienia. */
fun levelState(level: Int?, charging: Boolean): DrainLevel = when {
    charging -> DrainLevel.Charging
    level == null -> DrainLevel.Moderate
    level <= 15 -> DrainLevel.Critical
    level <= 30 -> DrainLevel.High
    level <= 50 -> DrainLevel.Moderate
    else -> DrainLevel.Good
}

/**
 * Duży wskaźnik baterii: pierścień 300° z animowanym wypełnieniem i kolorem stanu.
 * Przy ładowaniu delikatnie „oddycha”.
 */
@Composable
fun BatteryRing(
    level: Int?,
    charging: Boolean,
    caption: String,
    modifier: Modifier = Modifier,
    size: Dp = Size.ring,
    stroke: Dp = Size.ringStroke,
) {
    val target = (level ?: 0) / 100f
    val progress by animateFloatAsState(target, tween(900, easing = FastOutSlowInEasing), label = "ring")
    val color by animateColorAsState(LensTheme.battery.of(levelState(level, charging)), tween(600), label = "ringColor")
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val pulse = if (charging) {
        val t = rememberInfiniteTransition(label = "pulse")
        t.animateFloat(0.55f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing), RepeatMode.Reverse), label = "alpha").value
    } else 1f
    Box(
        modifier.size(size).semantics { contentDescription = "Bateria ${level ?: "—"} procent, $caption" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val w = stroke.toPx()
            val inset = w / 2
            val arc = androidx.compose.ui.geometry.Size(this.size.width - w, this.size.height - w)
            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
            drawArc(track, 120f, 300f, false, topLeft, arc, style = Stroke(w, cap = StrokeCap.Round))
            if (progress > 0f) drawArc(color.copy(alpha = pulse), 120f, 300f * progress, false, topLeft, arc, style = Stroke(w, cap = StrokeCap.Round))
        }
        // Treść mieści się we wnętrzu pierścienia: szerokość ograniczona do średnicy wewnętrznej z marginesem.
        Column(Modifier.widthIn(max = size - stroke * 2 - Spacing.xl * 2), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.Bottom) {
                AnimatedNumber(level ?: 0, NumberStyle.hero, MaterialTheme.colorScheme.onSurface)
                Text("%", style = NumberStyle.stat, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = Spacing.sm))
            }
            Text(caption, style = MaterialTheme.typography.labelLarge, color = color,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
        }
    }
}
