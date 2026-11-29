package pl.batterylens.ui.components

import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import pl.batterylens.ui.theme.*

/** Liczba całkowita, która płynnie „dolicza” do nowej wartości. */
@Composable
fun AnimatedNumber(value: Int, style: TextStyle, color: Color = Color.Unspecified, modifier: Modifier = Modifier) {
    val shown by animateIntAsState(value, tween(700), label = "number")
    Text(shown.toString(), style = style, color = color, modifier = modifier)
}

/** Nagłówek sekcji z opcjonalną akcją po prawej. */
@Composable
fun SectionHeader(title: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier.fillMaxWidth().padding(top = Spacing.xl, bottom = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f).semantics { heading() })
        action?.invoke()
    }
}

/** Karta statystyki: etykieta, duża liczba z jednostką i opcjonalny kolor akcentu. */
@Composable
fun StatCard(
    label: String,
    value: String,
    unit: String,
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    supporting: String? = null,
) {
    Surface(modifier, shape = RoundedCornerShape(Radius.lg), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(Spacing.lg)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(Spacing.sm).clip(CircleShape).background(accent))
                Spacer(Modifier.width(Spacing.sm))
                Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.height(Spacing.sm))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, style = NumberStyle.stat, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.width(Spacing.xs))
                Text(unit, style = NumberStyle.unit, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = Spacing.xxs))
            }
            supporting?.let {
                Spacer(Modifier.height(Spacing.xs))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Karta sugestii z kolorowym znacznikiem wagi i akcją. */
@Composable
fun SuggestionCard(
    title: String,
    body: String,
    level: DrainLevel,
    actionLabel: String?,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    val tint = LensTheme.battery.of(level)
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(Radius.lg), color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.padding(Spacing.lg), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(Spacing.xs).height(Spacing.xxxl).clip(RoundedCornerShape(Radius.pill)).background(tint))
            Spacer(Modifier.width(Spacing.md))
            if (leading != null) { leading(); Spacer(Modifier.width(Spacing.md)) }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (actionLabel != null) {
                Spacer(Modifier.width(Spacing.sm))
                FilledTonalButton(onAction, Modifier.heightIn(min = Size.touch)) { Text(actionLabel) }
            }
        }
    }
}

/** Pasek udziału (np. zużycie aplikacji). */
@Composable
fun ShareBar(fraction: Float, color: Color, modifier: Modifier = Modifier) {
    LinearProgressIndicator(
        progress = { fraction.coerceIn(0f, 1f) },
        modifier = modifier.fillMaxWidth().height(Size.bar).clip(RoundedCornerShape(Radius.pill)),
        color = color, trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
        gapSize = Spacing.none, drawStopIndicator = {},
    )
}
