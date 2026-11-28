package xyz.udesh.coffeemusic.ui.compose.components

import android.content.Context
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.focusGroup
import kotlin.math.abs
import androidx.compose.ui.unit.Dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.RippleThemeConfiguration
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp

/**
 * A ring on whatever has D-pad or keyboard focus (Android TV, keyboards), drawn by every ripple:
 * Material components and `clickable`s. The default focus state is a faint overlay, too subtle to
 * follow from across a room. Touch never focuses clickables, so phones don't show it.
 */
val FocusRing = RippleThemeConfiguration(RippleThemeConfiguration.Focus.InsetRing(
        outerStrokeInset = 0.dp, outerStrokeWidth = 3.dp, innerStrokeInset = 3.dp, innerStrokeWidth = 1.dp))

/** Material's default focus state (an overlay), for elements that draw their own focus indication. */
val NoFocusRing = RippleThemeConfiguration(RippleThemeConfiguration.Focus.Opacity)

/**
 * The device has no touchscreen (a TV): touch-only gestures (swipe, drag to reorder) need buttons instead.
 * Also what tells TV-only layouts and behaviour apart from phones and tablets, which stay as they were.
 */
@Composable
fun rememberNoTouchscreen(): Boolean {
    val context = LocalContext.current
    return remember(context) { context.hasNoTouchscreen() }
}

/** [rememberNoTouchscreen] outside composition. */
fun Context.hasNoTouchscreen(): Boolean = !packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)

/** The user is navigating with a D-pad or keyboard (focus is shown and moves with keys), not touch. */
@Composable
fun isKeyboardNavigation(): Boolean = LocalInputModeManager.current.inputMode == InputMode.Keyboard

/**
 * D-pad between a Scaffold's top bar and its content. The content is laid out under the bar (it gets
 * the bar's height as padding), so by geometry nothing in it is "below" the bar's buttons and Down
 * would jump to the navigation rail. Put [topBar] on the top bar and [ScaffoldFocusContent] around
 * the content: Down from the bar then moves to the content's first item below the bar.
 */
@Stable
class ScaffoldFocus {
    private val content = FocusRequester()
    private val main = Handler(Looper.getMainLooper())
    private var redirectPending = false
    private var redirecting = false

    internal val contentModifier: Modifier = Modifier.focusRequester(content)

    /*
     * Redirecting inside onExit isn't enough: the search goes on to its other candidates (the rail)
     * once focus has left the bar. So every attempt to leave downwards is cancelled, and focus moves
     * into the content right after the key press.
     */
    val topBar: Modifier = Modifier
            .focusProperties {
                onExit = {
                    if (requestedFocusDirection == FocusDirection.Down && !redirecting) {
                        cancelFocusChange()
                        if (!redirectPending) {
                            redirectPending = true
                            main.post {
                                redirectPending = false
                                // Leaving the bar again: let this request through.
                                redirecting = true
                                try {
                                    runCatching { content.requestFocus(FocusDirection.Down) }
                                } finally {
                                    redirecting = false
                                }
                            }
                        }
                    }
                }
            }
            .focusGroup()
}

@Composable
fun rememberScaffoldFocus(): ScaffoldFocus = remember { ScaffoldFocus() }

/** The Scaffold content for [focus]: its focus area starts below the top bar ([padding]'s top). */
@Composable
fun ScaffoldFocusContent(focus: ScaffoldFocus, padding: PaddingValues, content: @Composable () -> Unit) {
    val top = with(LocalDensity.current) { padding.calculateTopPadding().toPx() }
    var size by remember { mutableStateOf(IntSize.Zero) }
    Box(Modifier
            .fillMaxSize()
            .onSizeChanged { size = it }
            .then(focus.contentModifier)
            .focusProperties { if (size != IntSize.Zero) focusRect = Rect(0f, top, size.width.toFloat(), size.height.toFloat()) }
            .focusGroup()) { content() }
}

/**
 * The control a page wants D-pad focus on when it opens (the detail pages' Play button), instead of
 * its first control. Provided by each NavHost page ([LocalPageFocus]); attach it with [initialFocus].
 */
@Stable
class PageFocus {
    val requester = FocusRequester()
    /** A control has [initialFocus] (it may still be loading or disabled). */
    var wanted = false
        internal set
}

val LocalPageFocus = staticCompositionLocalOf<PageFocus?> { null }

/** This control takes focus when its page opens with a D-pad. */
@Composable
fun Modifier.initialFocus(): Modifier {
    val page = LocalPageFocus.current ?: return this
    DisposableEffect(page) {
        page.wanted = true
        onDispose { page.wanted = false }
    }
    return focusRequester(page.requester)
}

/**
 * Scrolling for D-pad focus in a list laid out under a top bar ([top] px of it hidden): scrolls only
 * as far as needed to show the focused item below the bar, with [margin] px to spare. On TV, Compose's
 * default instead moves every focused item to a fixed point, about a third down the list; on detail
 * pages that pushes the header (artwork, title) under the bar as soon as Play takes focus. Only for
 * vertical lists: lists inside need the previous spec back ([LocalBringIntoViewSpec]).
 */
@OptIn(ExperimentalFoundationApi::class)
class BelowTopBarBringIntoViewSpec(private val top: Float, private val margin: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val leading = offset - (top + margin)
        val trailing = offset + size - (containerSize - margin)
        return when {
            leading >= 0 && trailing <= 0 -> 0f // Already in view.
            leading < 0 && trailing > 0 -> 0f // Bigger than the view and covering it.
            abs(leading) < abs(trailing) -> leading
            else -> trailing
        }
    }
}

/** The scrolling spec from outside [BelowTopBarScrolling], for horizontal lists inside it. */
@OptIn(ExperimentalFoundationApi::class)
private val LocalOuterBringIntoViewSpec = staticCompositionLocalOf<BringIntoViewSpec?> { null }

/** [content] scrolls to focused items below a top bar of height [top] (see [BelowTopBarBringIntoViewSpec]). */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BelowTopBarScrolling(top: Dp, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val spec = remember(top, density) { with(density) { BelowTopBarBringIntoViewSpec(top.toPx(), 16.dp.toPx()) } }
    CompositionLocalProvider(LocalOuterBringIntoViewSpec provides LocalBringIntoViewSpec.current,
            LocalBringIntoViewSpec provides spec, content = content)
}

/** For horizontal lists inside [BelowTopBarScrolling]: back to the scrolling from outside it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DefaultScrolling(content: @Composable () -> Unit) {
    val outer = LocalOuterBringIntoViewSpec.current ?: return content()
    CompositionLocalProvider(LocalBringIntoViewSpec provides outer, content = content)
}
