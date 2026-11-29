package pl.batterylens.ui.components

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Modifier

/** Zakres przejść współdzielonych (ustawiany wokół NavHost). */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }

/** Zakres animacji bieżącego celu nawigacji. */
val LocalNavAnimScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Element współdzielony między ekranami (np. ikona aplikacji z listy do szczegółów); bez zakresów nic nie robi. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.shared(key: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val anim = LocalNavAnimScope.current ?: return this
    return with(shared) { this@shared.sharedElement(rememberSharedContentState(key), anim) }
}
