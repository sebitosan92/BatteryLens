package pl.batterylens.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import pl.batterylens.R
import pl.batterylens.ui.theme.*

private data class Tab(val route: String, val label: Int, val icon: Int, val selectedIcon: Int)

private val tabs = listOf(
    Tab("home", R.string.nav_home, R.drawable.ic_home, R.drawable.ic_home_fill),
    Tab("analysis", R.string.nav_analysis, R.drawable.ic_monitoring, R.drawable.ic_monitoring_fill),
    Tab("apps", R.string.nav_apps, R.drawable.ic_apps, R.drawable.ic_apps_fill),
    Tab("optimize", R.string.nav_profiles, R.drawable.ic_tune, R.drawable.ic_tune_fill),
    Tab("more", R.string.nav_more, R.drawable.ic_more_horiz, R.drawable.ic_more_horiz),
)

/** Dolny pasek nawigacji (5 sekcji). Podstrony „Więcej” podświetlają zakładkę „Więcej”. */
@Composable
fun LensNavBar(route: String?, onSelect: (String) -> Unit) {
    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        tabs.forEach { t ->
            val selected = route == t.route || route?.startsWith(t.route + "/") == true
            NavigationBarItem(
                selected = selected,
                onClick = { if (!selected || route != t.route) onSelect(t.route) },
                icon = { Icon(painterResource(if (selected) t.selectedIcon else t.icon), null) },
                label = { NavLabel(t.label) },
            )
        }
    }
}

/** Etykieta nawigacji: rośnie z czcionką systemową najwyżej do 1,2×, żeby 5 zakładek się mieściło. */
@Composable
private fun NavLabel(label: Int) {
    val scale = androidx.compose.ui.platform.LocalDensity.current.fontScale
    val style = MaterialTheme.typography.labelMedium
    Text(stringResource(label), maxLines = 1, style = if (scale > 1.2f) style.copy(fontSize = style.fontSize * (1.2f / scale)) else style)
}

/** Boczna szyna nawigacji dla niskich ekranów (tryb poziomy, podzielony ekran). */
@Composable
fun LensNavRail(route: String?, inset: PaddingValues, onSelect: (String) -> Unit) {
    NavigationRail(Modifier.padding(top = inset.calculateTopPadding()), containerColor = MaterialTheme.colorScheme.surfaceContainerLow) {
        Spacer(Modifier.weight(1f))
        tabs.forEach { t ->
            val selected = route == t.route || route?.startsWith(t.route + "/") == true
            NavigationRailItem(
                selected = selected,
                onClick = { if (!selected || route != t.route) onSelect(t.route) },
                icon = { Icon(painterResource(if (selected) t.selectedIcon else t.icon), null) },
                label = { NavLabel(t.label) },
            )
        }
        Spacer(Modifier.weight(1f))
    }
}

/**
 * Szkielet sekcji: duży nagłówek w górnej części (styl One UI) i treść w pozostałej przestrzeni.
 * Treść ma własne przewijanie, więc szkielet go nie dodaje.
 */
@Composable
fun Section(title: Int, inset: PaddingValues, back: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxSize().padding(inset).padding(horizontal = Spacing.screen)) {
        Spacer(Modifier.height(if (back != null) Spacing.md else Spacing.xxl))
        if (back != null) IconButton(back, Modifier.offset(x = -Spacing.md)) {
            Icon(painterResource(R.drawable.ic_chevron_right), stringResource(R.string.back),
                Modifier.graphicsLayerRotate180())
        }
        Text(stringResource(title), style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(Spacing.md))
        Box(Modifier.weight(1f).fillMaxWidth()) { content() }
    }
}

private fun Modifier.graphicsLayerRotate180() = this.rotate(180f)

private data class MoreItem(val route: String, val title: Int, val body: Int, val icon: Int)

@Composable
fun MoreScreen(inset: PaddingValues, go: (String) -> Unit) {
    val items = listOf(
        MoreItem("more/settings", R.string.st_title, R.string.st_more_body, R.drawable.ic_settings),
        MoreItem("more/access", R.string.more_access, R.string.more_access_body, R.drawable.ic_shield),
        MoreItem("more/journal", R.string.more_journal, R.string.more_journal_body, R.drawable.ic_history),
        MoreItem("more/hardware", R.string.more_hardware, R.string.more_hardware_body, R.drawable.ic_battery_charging_full),
    )
    Column(Modifier.fillMaxSize().padding(inset).padding(horizontal = Spacing.screen)) {
        Spacer(Modifier.height(Spacing.xxl))
        Text(stringResource(R.string.nav_more), style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(Spacing.lg))
        Surface(shape = RoundedCornerShape(Radius.lg), color = MaterialTheme.colorScheme.surfaceContainer) {
            Column {
                items.forEachIndexed { i, it ->
                    Row(
                        Modifier.fillMaxWidth().clickable { go(it.route) }.padding(Spacing.lg).heightIn(min = Size.touch),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(painterResource(it.icon), null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(Spacing.lg))
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(it.title), style = MaterialTheme.typography.titleMedium)
                            Text(stringResource(it.body), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Icon(painterResource(R.drawable.ic_chevron_right), null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (i < items.lastIndex) HorizontalDivider(Modifier.padding(start = Spacing.xxxl + Spacing.lg),
                        color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}
