package xyz.udesh.coffeemusic.ui.compose.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import xyz.udesh.coffeemusic.utils.CoverArtCache

/**
 * Pull-to-refresh for a ViewModel whose data comes from a server. [refresh] restarts the loads and
 * [refreshing] stays true until they finish; loads run through [track] so it knows. A refresh also
 * has every server cover fetched again ([CoverArtCache.refreshAll]).
 */
class Refresher(private val scope: CoroutineScope) {
    private val _refreshing = MutableStateFlow(false)
    /** A refresh is running (the pull indicator shows). */
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    /** Loads running now, and loads started so far (which can't be missed the way a quick 0 → 1 → 0 can). */
    private val active = MutableStateFlow(0)
    private val started = MutableStateFlow(0)

    /** Whether a load is part of a refresh, so it keeps the old content on screen instead of a loading state. */
    val isRefreshing: Boolean get() = _refreshing.value

    /** Runs a server load, so a running refresh waits for it. */
    suspend fun <T> track(load: suspend () -> T): T {
        active.update { it + 1 }
        started.update { it + 1 }
        try {
            return load()
        } finally {
            active.update { it - 1 }
        }
    }

    /**
     * Refetches through [restart], which restarts loads that use [track] (bumping a reload flow).
     * Ends once they've finished (or if none starts within a second).
     */
    fun refresh(restart: () -> Unit) {
        if (_refreshing.value) return
        _refreshing.value = true
        CoverArtCache.refreshAll()
        val before = started.value
        restart()
        scope.launch {
            try {
                if (withTimeoutOrNull(START_TIMEOUT_MS) { started.first { it > before } } != null) active.first { it == 0 }
            } finally {
                _refreshing.value = false
            }
        }
    }

    /** Refetches with [load], a single suspend call. */
    fun refreshWith(load: suspend () -> Unit) {
        if (_refreshing.value) return
        _refreshing.value = true
        CoverArtCache.refreshAll()
        scope.launch {
            try {
                load()
            } finally {
                _refreshing.value = false
            }
        }
    }

    private companion object {
        const val START_TIMEOUT_MS = 1_000L
    }
}

/**
 * A top bar's scroll connection (the colour change when content is scrolled under it), offered to a
 * [RefreshBox] inside the page. The [RefreshBox] [claimed] it applies it inside the pull: applied
 * outside (on the Scaffold), the bar would take the pull distance for a scroll and stay coloured at
 * the top of the list. Scaffolds apply it themselves while nothing has claimed it.
 */
class TopBarScroll(val connection: NestedScrollConnection) {
    var claimed by mutableStateOf(false)

    /** For the Scaffold: the connection, unless a [RefreshBox] has claimed it. */
    val scaffoldModifier: Modifier get() = if (claimed) Modifier else Modifier.nestedScroll(connection)
}

val LocalTopBarScroll = staticCompositionLocalOf<TopBarScroll?> { null }

/**
 * Pull-to-refresh around a page's scrolling [content] (the standard spinner indicator). [indicatorTop]
 * places the indicator below a top bar the content scrolls under. With [enabled] false (device music,
 * which updates by itself) nothing can be pulled. On TV, where nothing can be pulled, pages also put a
 * [RefreshButton] in their top bar; the indicator shows while that refresh runs.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RefreshBox(
        refreshing: Boolean,
        onRefresh: () -> Unit,
        modifier: Modifier = Modifier,
        enabled: Boolean = true,
        indicatorTop: Dp = 0.dp,
        content: @Composable BoxScope.() -> Unit
) {
    val state = rememberPullToRefreshState()
    val topBar = LocalTopBarScroll.current
    DisposableEffect(topBar) {
        topBar?.claimed = true
        onDispose { topBar?.claimed = false }
    }
    PullToRefreshBox(refreshing, onRefresh, modifier, state = state, enabled = enabled, indicator = {
        PullToRefreshDefaults.Indicator(state, refreshing && enabled, Modifier.align(Alignment.TopCenter).padding(top = indicatorTop))
    }) {
        // The top bar's connection between the list and the pull, so it sees only the list's own scrolling.
        Box(Modifier.fillMaxSize().then(topBar?.let { Modifier.nestedScroll(it.connection) } ?: Modifier), content = content)
    }
}

/** The D-pad alternative to pulling: a refresh button for the top bar, shown only without a touchscreen. */
@Composable
fun RefreshButton(onRefresh: () -> Unit, enabled: Boolean = true) {
    if (!enabled || !rememberNoTouchscreen()) return
    IconButton(onClick = onRefresh) { Icon(Icons.Default.Refresh, contentDescription = "Refresh") }
}
