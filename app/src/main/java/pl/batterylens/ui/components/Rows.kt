package pl.batterylens.ui.components

import android.content.Context
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import pl.batterylens.ui.theme.*

/** Zaokrąglona karta grupująca wiersze (styl One UI). */
@Composable
fun GroupCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(Radius.lg), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(vertical = Spacing.xs), content = content)
    }
}

/** Separator między wierszami w [GroupCard], wcięty pod ikoną. */
@Composable
fun RowDivider() = HorizontalDivider(Modifier.padding(start = Spacing.lg + Size.icon + Spacing.lg),
    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))

/** Wiersz informacji: ikona, etykieta, wartość po prawej (cyfry tabelaryczne). */
@Composable
fun InfoRow(icon: Int?, label: String, value: String, valueColor: Color = MaterialTheme.colorScheme.onSurface, supporting: String? = null) {
    Row(Modifier.fillMaxWidth().heightIn(min = Size.touch).padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically) {
        if (icon != null) {
            Icon(painterResource(icon), null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(Size.icon))
            Spacer(Modifier.width(Spacing.lg))
        }
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
            supporting?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (value.isNotEmpty()) {
            Spacer(Modifier.width(Spacing.md))
            Text(value, style = NumberStyle.inline, color = valueColor, textAlign = androidx.compose.ui.text.style.TextAlign.End,
                modifier = Modifier.widthIn(max = Size.valueMax))
        }
    }
}

/** Wiersz akcji: ikona w kolorowym kółku, tytuł, opis; cały wiersz jest celem dotyku. */
@Composable
fun ActionRow(
    icon: Int, title: String, body: String? = null, enabled: Boolean = true,
    tint: Color = MaterialTheme.colorScheme.primary, trailing: (@Composable () -> Unit)? = null, onClick: () -> Unit,
) {
    val alpha = if (enabled) 1f else 0.4f
    Row(
        Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).heightIn(min = Size.touch + Spacing.md)
            .padding(horizontal = Spacing.lg, vertical = Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(Size.icon + Spacing.md).clip(CircleShape).background(tint.copy(alpha = 0.14f * alpha)), contentAlignment = Alignment.Center) {
            Icon(painterResource(icon), null, tint = tint.copy(alpha = alpha), modifier = Modifier.size(Size.iconSmall + Spacing.xxs))
        }
        Spacer(Modifier.width(Spacing.lg))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
            body?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = alpha)) }
        }
        trailing?.invoke()
    }
}

/** Mała odznaka (np. „Wakelocki”, „Chroniona”). */
@Composable
fun Badge(text: String, color: Color) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = color,
        modifier = Modifier.clip(RoundedCornerShape(Radius.pill)).background(color.copy(alpha = 0.14f))
            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs))
}

private object IconCache {
    val cache = object : LruCache<String, ImageBitmap>(200) {}
}

/** Ikona aplikacji ładowana w tle, z pamięcią podręczną, aby przewijanie listy było płynne. */
@Composable
fun AppIcon(pkg: String, size: Dp = Size.appIcon, modifier: Modifier = Modifier) {
    val c = LocalContext.current
    val bitmap by produceState(IconCache.cache.get(pkg), pkg) {
        if (value == null) value = withContext(Dispatchers.IO) { loadIcon(c, pkg) }?.also { IconCache.cache.put(pkg, it) }
    }
    val b = bitmap
    if (b != null) Image(b, null, modifier.size(size))
    else Box(modifier.size(size).clip(RoundedCornerShape(Radius.md)).background(MaterialTheme.colorScheme.surfaceContainerHighest))
}

private fun loadIcon(c: Context, pkg: String): ImageBitmap? = runCatching {
    c.packageManager.getApplicationIcon(pkg).toBitmap(144, 144).asImageBitmap()
}.getOrNull()
