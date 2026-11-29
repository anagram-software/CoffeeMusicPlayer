package xyz.udesh.coffeemusic.ui.compose.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import xyz.udesh.coffeemusic.data.subsonic.ServerAlbumSort
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.utils.SortManager
import java.text.Normalizer
import kotlin.math.roundToInt

// ---- Labels (pure, unit tested) ----

/**
 * The letter an item named [name] is filed under: its first letter or digit, without accents
 * ("Émilie" under E), A–Z uppercase; digits and names without letters under "#"; other scripts
 * under their own first letter.
 */
fun letterOf(name: String?): String {
    val first = Normalizer.normalize(name.orEmpty(), Normalizer.Form.NFD).firstOrNull { it.isLetterOrDigit() } ?: return "#"
    return if (first.isDigit()) "#" else first.uppercaseChar().toString()
}

/** A year for the bubble, or a dash for unknown ones. */
private fun yearLabel(year: Int): String = if (year > 0) year.toString() else "–"

/** The bubble label of [song] in a list sorted by [order] ([SortManager.SongSort]), or null where a label means nothing. */
fun songScrollLabel(song: Song, order: Int): String? = when (order) {
    SortManager.SongSort.DEFAULT, SortManager.SongSort.NAME -> letterOf(song.title)
    SortManager.SongSort.ARTIST_NAME -> letterOf(song.artistName)
    SortManager.SongSort.ALBUM_NAME -> letterOf(song.albumName)
    SortManager.SongSort.YEAR -> yearLabel(song.year)
    SortManager.SongSort.DURATION -> "${song.duration / 60_000} min"
    else -> null
}

/** The bubble label of [album] in a grid sorted by [order] ([SortManager.AlbumSort]). */
fun albumScrollLabel(album: Album, order: Int): String? = when (order) {
    SortManager.AlbumSort.DEFAULT, SortManager.AlbumSort.NAME -> letterOf(album.title)
    SortManager.AlbumSort.ARTIST_NAME -> letterOf(album.artist)
    SortManager.AlbumSort.YEAR -> yearLabel(album.year)
    else -> null
}

/** The bubble label of a server [album] in a grid in the server's [order] (null for orders without one). */
fun serverAlbumScrollLabel(album: Album, order: ServerAlbumSort): String? = when (order) {
    ServerAlbumSort.NAME -> letterOf(album.title)
    ServerAlbumSort.ARTIST -> letterOf(album.artist)
    ServerAlbumSort.YEAR -> yearLabel(album.year)
    else -> null
}

/** Whether a list of [count] items gets a scroller: only long ones need it. */
fun showFastScroller(count: Int): Boolean = count >= MinItemsForScroller

private const val MinItemsForScroller = 20

// ---- The scroller ----

/** How far a lazy list or grid is scrolled, in pixels, assuming equal-sized rows (cards, song rows). */
private class ScrollMetrics(val total: Int, val columns: Int, val rowPx: Float, val scrolledPx: Float, val scrollablePx: Float)

private fun gridMetrics(state: LazyGridState): ScrollMetrics? {
    val info = state.layoutInfo
    val first = info.visibleItemsInfo.firstOrNull() ?: return null
    val columns = info.visibleItemsInfo.count { it.row == first.row }.coerceAtLeast(1)
    // The first item may be a full-width header; measure a regular row.
    val sample = info.visibleItemsInfo.firstOrNull { it.row == first.row + 1 } ?: first
    val rowPx = (sample.size.height + info.mainAxisItemSpacing).toFloat().coerceAtLeast(1f)
    val rows = (info.totalItemsCount + columns - 1) / columns
    val contentPx = rows * rowPx - info.mainAxisItemSpacing + info.beforeContentPadding + info.afterContentPadding
    val viewportPx = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
    val scrolledPx = (state.firstVisibleItemIndex / columns) * rowPx + state.firstVisibleItemScrollOffset
    return ScrollMetrics(info.totalItemsCount, columns, rowPx, scrolledPx, (contentPx - viewportPx).coerceAtLeast(1f))
}

private fun listMetrics(state: LazyListState): ScrollMetrics? {
    val info = state.layoutInfo
    val visible = info.visibleItemsInfo
    if (visible.isEmpty()) return null
    // The typical row: the most common height on screen (headers and footers are the odd ones out).
    val rowHeight = visible.groupingBy { it.size }.eachCount().maxBy { it.value }.key
    val rowPx = (rowHeight + info.mainAxisItemSpacing).toFloat().coerceAtLeast(1f)
    val contentPx = info.totalItemsCount * rowPx - info.mainAxisItemSpacing + info.beforeContentPadding + info.afterContentPadding
    val viewportPx = (info.viewportEndOffset - info.viewportStartOffset).toFloat()
    val scrolledPx = state.firstVisibleItemIndex * rowPx + state.firstVisibleItemScrollOffset
    return ScrollMetrics(info.totalItemsCount, 1, rowPx, scrolledPx, (contentPx - viewportPx).coerceAtLeast(1f))
}

/** A [FastScroller] for a grid; [labelAt] gives the bubble's label for a grid item index (null: no bubble). */
@Composable
fun FastScroller(state: LazyGridState, labelAt: (Int) -> String?, modifier: Modifier = Modifier) =
        FastScrollerImpl({ gridMetrics(state) }, { index, offset -> state.scrollToItem(index, offset) },
                state.isScrollInProgress, labelAt, modifier)

/** A [FastScroller] for a list; [labelAt] gives the bubble's label for a list item index (null: no bubble). */
@Composable
fun FastScroller(state: LazyListState, labelAt: (Int) -> String?, modifier: Modifier = Modifier) =
        FastScrollerImpl({ listMetrics(state) }, { index, offset -> state.scrollToItem(index, offset) },
                state.isScrollInProgress, labelAt, modifier)

/**
 * Fast scrolling for a long list or grid: a slim scroll marker at the end of it, shown while the
 * list scrolls (it fades out after a moment), which can be grabbed and dragged through the whole
 * list, with a large bubble beside it showing the label of the items under it (the letter, year...
 * of the current sort; none for orders without one) and a haptic tick at each new label. Sits in the
 * list's end padding, so the list keeps its width. Paged lists move through what's loaded (dragging
 * to the end loads more). Touch only (TV users scroll with the D-pad), so callers leave it out
 * without a touchscreen.
 */
@Composable
private fun FastScrollerImpl(
        metrics: () -> ScrollMetrics?,
        scrollToItem: suspend (index: Int, offset: Int) -> Unit,
        isScrolling: Boolean,
        labelAt: (Int) -> String?,
        modifier: Modifier
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val currentLabelAt by rememberUpdatedState(labelAt)
    var dragging by remember { mutableStateOf(false) }
    var dragY by remember { mutableFloatStateOf(0f) }
    var label by remember { mutableStateOf<String?>(null) }

    // Shown while the list moves or the marker is held, then fades out.
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(isScrolling, dragging) {
        if (isScrolling || dragging) visible = true
        else { delay(HideDelayMs); visible = false }
    }
    val alpha by animateFloatAsState(if (visible) 1f else 0f, label = "scroller")

    // Wide enough for the bubble as a pill (years, "12 min"); the empty space takes no touches.
    BoxWithConstraints(modifier.fillMaxHeight().width(TouchWidth + BubbleMaxWidth + 8.dp)) {
        val trackPx = with(density) { maxHeight.toPx() }
        val thumbPx = with(density) { ThumbHeight.toPx() }
        val travel = (trackPx - thumbPx).coerceAtLeast(1f)

        // Where the list is, from 0 (top) to 1 (end), in pixels: whole rows plus the offset into the
        // first one, over a fixed rows-per-screen (counting visible items would make it jump and jitter).
        val progress by remember { derivedStateOf { metrics()?.let { m -> (m.scrolledPx / m.scrollablePx).coerceIn(0f, 1f) } ?: 0f } }
        val thumbY = if (dragging) dragY else progress * travel

        fun scrollTo(y: Float) {
            dragY = y.coerceIn(0f, travel)
            val m = metrics() ?: return
            val targetPx = dragY / travel * m.scrollablePx
            val row = (targetPx / m.rowPx).toInt()
            val index = (row * m.columns).coerceIn(0, (m.total - 1).coerceAtLeast(0))
            // The label of the item in the middle of the screen's first row.
            val now = currentLabelAt(index)
            if (now != label) {
                label = now
                if (now != null) haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
            }
            scope.launch { scrollToItem(index, (targetPx - row * m.rowPx).roundToInt()) }
        }

        // The marker: a slim pill, wider and in the accent while held. Its touch area is wider than it looks.
        Box(Modifier.align(Alignment.TopEnd).offset { IntOffset(0, thumbY.roundToInt()) }
                .size(TouchWidth, ThumbHeight).graphicsLayer { this.alpha = if (dragging) 1f else alpha }
                .semantics { contentDescription = "Fast scroll" }
                .pointerInput(travel) {
                    detectVerticalDragGestures(
                            onDragStart = { dragging = true; dragY = progress * travel; label = null; scrollTo(dragY) },
                            onDragEnd = { dragging = false; label = null },
                            onDragCancel = { dragging = false; label = null },
                            onVerticalDrag = { change, delta -> change.consume(); scrollTo(dragY + delta) })
                },
                contentAlignment = Alignment.CenterEnd) {
            Box(Modifier.padding(end = 2.dp).fillMaxHeight().width(if (dragging) 8.dp else 5.dp).clip(CircleShape)
                    .background(if (dragging) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)))
        }

        // The label under the marker, large, beside it while dragging (a pill for longer labels such as years).
        val bubblePx = with(density) { BubbleMinSize.toPx() }
        AnimatedVisibility(dragging && label != null, enter = fadeIn() + scaleIn(initialScale = 0.6f), exit = fadeOut() + scaleOut(targetScale = 0.6f),
                modifier = Modifier.align(Alignment.TopEnd).padding(end = TouchWidth + 8.dp)
                        .offset { IntOffset(0, (thumbY + thumbPx / 2 - bubblePx / 2).coerceIn(0f, (trackPx - bubblePx).coerceAtLeast(0f)).roundToInt()) }) {
            val text = label.orEmpty()
            Box(Modifier.defaultMinSize(BubbleMinSize, BubbleMinSize).height(BubbleMinSize).clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary).padding(horizontal = if (text.length > 2) 16.dp else 0.dp),
                    contentAlignment = Alignment.Center) {
                Text(text, style = if (text.length > 2) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1,
                        color = MaterialTheme.colorScheme.onPrimary)
            }
        }
    }
}

private val BubbleMinSize = 64.dp
private val BubbleMaxWidth = 160.dp
private val ThumbHeight = 48.dp
private val TouchWidth = 24.dp
private const val HideDelayMs = 1500L

/** Keeps the marker within a grid's visible area (clear of [GridPadding]'s top and bottom). */
fun Modifier.gridScrollerPadding(): Modifier = padding(top = 12.dp, bottom = 12.dp + PageBottomPadding)

/** Keeps the marker clear of a list's bottom padding ([PageBottomPadding]). */
fun Modifier.listScrollerPadding(): Modifier = padding(top = 4.dp, bottom = PageBottomPadding)
