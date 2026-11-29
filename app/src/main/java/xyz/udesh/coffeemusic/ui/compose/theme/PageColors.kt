package xyz.udesh.coffeemusic.ui.compose.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * The colour scheme of the page on screen when it has its own (album, artist and playlist pages in
 * their artwork's colours, Favorites in pink), so the app-wide dialogs and options menus, which
 * are composed outside the pages, match it. Null: the section's colours.
 */
class PageColors {
    var scheme by mutableStateOf<ColorScheme?>(null)
        private set
    private var owner: Any? = null

    internal fun set(owner: Any, scheme: ColorScheme) {
        this.owner = owner
        this.scheme = scheme
    }

    internal fun clear(owner: Any) {
        if (this.owner !== owner) return
        this.owner = null
        scheme = null
    }
}

val LocalPageColors = staticCompositionLocalOf<PageColors?> { null }

/**
 * Shares the current [MaterialTheme] colours as the page's ([PageColors]) while this page is the
 * resumed navigation destination (during a transition, the page being left lets go first).
 */
@Composable
fun SharePageColors() {
    val pageColors = LocalPageColors.current ?: return
    val scheme = MaterialTheme.colorScheme
    val state by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    val resumed = state.isAtLeast(Lifecycle.State.RESUMED)
    val key = remember { Any() }
    if (resumed) SideEffect { pageColors.set(key, scheme) }
    DisposableEffect(pageColors, resumed) { onDispose { pageColors.clear(key) } }
}
