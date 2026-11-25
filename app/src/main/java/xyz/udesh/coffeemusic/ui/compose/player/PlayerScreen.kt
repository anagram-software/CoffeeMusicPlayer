package xyz.udesh.coffeemusic.ui.compose.player

import xyz.udesh.coffeemusic.ui.compose.components.rememberOptionsAnchor
import androidx.compose.foundation.layout.width
import xyz.udesh.coffeemusic.R
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.ClearAll
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import xyz.udesh.coffeemusic.ui.compose.components.rememberNoTouchscreen
import xyz.udesh.coffeemusic.ui.compose.components.isKeyboardNavigation
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.playback.PlayerConnection
import xyz.udesh.coffeemusic.playback.PlayerUiState
import xyz.udesh.coffeemusic.playback.RepeatModes
import xyz.udesh.coffeemusic.ui.compose.LocalAppActions
import xyz.udesh.coffeemusic.ui.compose.components.SongArtwork
import xyz.udesh.coffeemusic.ui.compose.components.formatDuration
import xyz.udesh.coffeemusic.ui.compose.rememberPlayerState
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/**
 * Full-screen player, shown in [PlayerSheetHost], which handles dragging down and back to collapse.
 * [onCollapse] returns to the mini player (close button, or when the queue empties).
 * [initialFocus] goes on the play/pause button, which takes D-pad focus when the player opens.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerScreen(onCollapse: () -> Unit, initialFocus: FocusRequester? = null, viewModel: NowPlayingViewModel = koinViewModel()) {
    val state by rememberPlayerState()
    val song = state.song
    var showQueue by remember { mutableStateOf(false) }
    // Back leaves the queue first; otherwise the sheet's predictive back collapses the player.
    BackHandler(enabled = showQueue) { showQueue = false }
    // D-pad: the button that opened the queue is gone; put focus back on play/pause when it closes.
    val keyboard = isKeyboardNavigation()
    var queueWasShown by remember { mutableStateOf(false) }
    LaunchedEffect(showQueue) {
        if (showQueue) queueWasShown = true
        else if (queueWasShown && keyboard) runCatching { initialFocus?.requestFocus() }
    }
    // Collapse only when the queue is really gone, not on transient null songs during track changes.
    LaunchedEffect(state.connected, state.queue.isEmpty()) { if (state.connected && state.queue.isEmpty()) onCollapse() }
    song ?: return

    // Lyrics come from the music server, with LRCLIB as a fallback: without it, device songs have none.
    val lyricsPreferred by viewModel.showLyrics.collectAsStateWithLifecycle()
    val lrclibEnabled by viewModel.lrclibEnabled.collectAsStateWithLifecycle()
    val lyricsAvailable = song.isRemote || lrclibEnabled
    val showLyrics = lyricsPreferred && lyricsAvailable
    val actions = LocalAppActions.current

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer).safeDrawingPadding()) {
        // One foreground colour for the bar's buttons and the "Up next" title; the logo uses the accent.
        val barContent = MaterialTheme.colorScheme.onSurface
        CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = barContent,
                        navigationIconContentColor = barContent, actionIconContentColor = barContent),
                navigationIcon = { IconButton(onClick = onCollapse) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Close player") } },
                title = {
                    if (showQueue) Text("Up next", style = MaterialTheme.typography.titleMedium)
                    else CoffeeLogo()
                },
                actions = {
                    if (showQueue) {
                        IconButton(onClick = { actions.addToPlaylist(state.queue) }) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "Save queue as playlist")
                        }
                        val player: PlayerConnection = koinInject()
                        IconButton(onClick = { player.clearQueue() }) { Icon(Icons.Default.ClearAll, contentDescription = "Clear queue") }
                    } else {
                        val anchor = rememberOptionsAnchor()
                        IconButton(onClick = anchor.open { actions.songOptions(song) }, modifier = anchor.modifier) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Song options")
                        }
                    }
                })
        if (showQueue) {
            QueueList(state, Modifier.weight(1f))
            TextButton(onClick = { showQueue = false }, modifier = Modifier.align(Alignment.CenterHorizontally).padding(8.dp)) { Text("Back to player") }
            return@Column
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            val wide = maxWidth > maxHeight
            if (wide) {
                Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    ArtOrLyrics(song, showLyrics, Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true))
                    Column(Modifier.weight(1f)) { Controls(state, song, viewModel, showLyrics, lyricsAvailable, initialFocus) { showQueue = true } }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                    ArtOrLyrics(song, showLyrics, Modifier.fillMaxWidth().weight(1f, fill = false).aspectRatio(1f))
                    Controls(state, song, viewModel, showLyrics, lyricsAvailable, initialFocus) { showQueue = true }
                }
            }
        }
    }
}

@Composable
private fun ArtOrLyrics(song: Song, showLyrics: Boolean, modifier: Modifier) {
    AnimatedContent(showLyrics, modifier = modifier, label = "artwork") { lyrics ->
        if (lyrics) LyricsPanel(Modifier.fillMaxSize())
        else SongArtwork(song, Modifier.fillMaxSize(), MaterialTheme.shapes.large)
    }
}

@Composable
private fun Controls(state: PlayerUiState, song: Song, viewModel: NowPlayingViewModel, showLyrics: Boolean, lyricsAvailable: Boolean,
        initialFocus: FocusRequester?, onQueue: () -> Unit) {
    val player: PlayerConnection = koinInject()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val position by remember(song.id, state.isPlaying) { player.progress(250) }.collectAsState(initial = player.currentPosition)
    var seeking by remember { mutableStateOf(false) }
    var seekValue by remember { mutableFloatStateOf(0f) }
    val duration = state.duration.coerceAtLeast(1)

    val showQuality by viewModel.showQuality.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxWidth()) {
        if (showQuality) {
            Spacer(Modifier.height(12.dp))
            TrackQuality(state.audioQuality?.label(), Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(16.dp))
        } else Spacer(Modifier.height(16.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(song.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${song.artistName} • ${song.albumName}", style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconToggleButton(checked = isFavorite, onCheckedChange = { viewModel.toggleFavorite() }, shapes = IconButtonDefaults.toggleableShapes()) {
                Icon(if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                        contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites")
            }
        }
        val slider = remember { SliderState() }
        slider.value = if (seeking) seekValue else (position.toFloat() / duration).coerceIn(0f, 1f)
        Slider(
                state = slider,
                onValueChange = { seeking = true; seekValue = it },
                // Only after a change: with a D-pad the slider can finish without one (focus moving onto it),
                // which would seek to a stale value.
                onValueChangeFinished = {
                    if (seeking) player.currentPosition = (seekValue * duration).toLong()
                    seeking = false
                })
        Row {
            Text(formatDuration(if (seeking) (seekValue * duration).toLong() else position), style = MaterialTheme.typography.labelMedium)
            Spacer(Modifier.weight(1f))
            Text(formatDuration(state.duration), style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            IconToggleButton(checked = state.shuffle, onCheckedChange = { player.shuffleEnabled = it }, shapes = IconButtonDefaults.toggleableShapes()) {
                Icon(Icons.Default.Shuffle, contentDescription = if (state.shuffle) "Shuffle on" else "Shuffle off",
                        tint = if (state.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = { player.previous() }, modifier = Modifier.size(56.dp), shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(36.dp))
            }
            // Expressive player: round while paused, a rounded square while playing; squeezes when pressed.
            FilledIconButton(onClick = { if (state.isPlaying) player.pause() else player.play() },
                    modifier = Modifier.size(72.dp).then(if (initialFocus != null) Modifier.focusRequester(initialFocus) else Modifier),
                    shapes = IconButtonDefaults.shapes(shape = if (state.isPlaying) RoundedCornerShape(24.dp) else CircleShape,
                            pressedShape = RoundedCornerShape(16.dp)),
                    colors = IconButtonDefaults.filledIconButtonColors()) {
                Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play", modifier = Modifier.size(40.dp))
            }
            IconButton(onClick = { player.next() }, modifier = Modifier.size(56.dp), shapes = IconButtonDefaults.shapes()) {
                Icon(Icons.Default.SkipNext, contentDescription = "Next", modifier = Modifier.size(36.dp))
            }
            val repeat = state.repeatMode
            IconButton(onClick = {
                player.repeatMode = when (repeat) {
                    RepeatModes.PREF_NONE -> RepeatModes.PREF_ALL
                    RepeatModes.PREF_ALL -> RepeatModes.PREF_ONE
                    else -> RepeatModes.PREF_NONE
                }
            }, shapes = IconButtonDefaults.shapes()) {
                Icon(if (repeat == RepeatModes.PREF_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat,
                        contentDescription = when (repeat) {
                            RepeatModes.PREF_ONE -> "Repeat one"
                            RepeatModes.PREF_ALL -> "Repeat all"
                            else -> "Repeat off"
                        },
                        tint = if (repeat == RepeatModes.PREF_NONE) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (lyricsAvailable) TextButton(onClick = { viewModel.toggleLyrics() }) {
                Icon(Icons.Default.Lyrics, contentDescription = null); Spacer(Modifier.size(8.dp))
                Text(if (showLyrics) "Artwork" else "Lyrics")
            }
            TextButton(onClick = onQueue) {
                Icon(xyz.udesh.coffeemusic.ui.compose.components.QueueIcon, contentDescription = null); Spacer(Modifier.size(8.dp))
                Text("Up next")
            }
        }
    }
}

/**
 * The playing track's format in a small pill. Keeps its height while the format is unknown (between
 * songs, before the stream is read) so the controls don't jump.
 */
@Composable
private fun TrackQuality(label: String?, modifier: Modifier = Modifier) {
    Box(modifier.height(24.dp), contentAlignment = Alignment.Center) {
        Crossfade(label, label = "quality") { text ->
            // Muted: secondary information, so no fill and a faded label.
            if (text != null) Text(text, style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The play queue: tap to play, drag to reorder, swipe to remove (a remove button instead without a touchscreen, as on TV). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QueueList(state: PlayerUiState, modifier: Modifier) {
    val player: PlayerConnection = koinInject()
    val actions = LocalAppActions.current
    // Local copy so drags are smooth; moves are sent to the player as they happen.
    val items = remember { mutableStateListOf<Pair<Int, Song>>() }
    LaunchedEffect(state.queue) {
        items.clear()
        items.addAll(state.queue.mapIndexed { i, s -> i to s })
    }
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = state.index.coerceAtLeast(0))
    val noTouch = rememberNoTouchscreen()
    // D-pad: start on the playing song (a lazy item: composed with the first layout, so wait a frame if needed).
    val currentFocus = remember { FocusRequester() }
    val keyboard = isKeyboardNavigation()
    LaunchedEffect(Unit) {
        if (!keyboard) return@LaunchedEffect
        if (runCatching { currentFocus.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
        withFrameNanos { }
        runCatching { currentFocus.requestFocus() }
    }
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        items.add(to.index, items.removeAt(from.index))
        player.moveInQueue(from.index, to.index)
    }
    Text("${state.index + 1} of ${state.queue.size}", style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
    LazyColumn(modifier.fillMaxWidth(), state = listState) {
        itemsIndexed(items, key = { _, item -> item.first }) { index, (key, song) ->
            ReorderableItem(reorder, key = key) { _ ->
                val dismiss = rememberSwipeToDismissBoxState()
                LaunchedEffect(dismiss.currentValue) {
                    if (dismiss.currentValue != androidx.compose.material3.SwipeToDismissBoxValue.Settled) {
                        if (state.queue.size > 1) player.removeFromQueue(index) else player.clearQueue()
                    }
                }
                // Drawn only while swiping, in the row's shape, so it doesn't show through the rounded corners.
                val rowShape = ListItemDefaults.shapes().shape
                SwipeToDismissBox(dismiss, backgroundContent = {
                    if (dismiss.dismissDirection != androidx.compose.material3.SwipeToDismissBoxValue.Settled) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer, rowShape))
                    }
                }) {
                    ListItem(
                            onClick = { player.playAt(index) },
                            modifier = if (index == state.index) Modifier.focusRequester(currentFocus) else Modifier,
                            colors = if (index == state.index) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                            // Opaque (the swipe-to-remove background is behind it), in the player's colour.
                            else ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
                            // The handle is on the left, away from the options button and the right-hand scrolling thumb.
                            leadingContent = {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (!noTouch) Icon(Icons.Default.DragHandle, contentDescription = "Reorder",
                                            modifier = Modifier.draggableHandle().padding(start = 4.dp, end = 12.dp, top = 12.dp, bottom = 12.dp))
                                    SongArtwork(song, Modifier.size(44.dp))
                                }
                            },
                            supportingContent = { Text(song.artistName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingContent = {
                                Row {
                                    if (noTouch) IconButton(onClick = { if (state.queue.size > 1) player.removeFromQueue(index) else player.clearQueue() }) {
                                        Icon(Icons.Default.Close, contentDescription = "Remove from queue")
                                    }
                                    val anchor = rememberOptionsAnchor()
                                    IconButton(onClick = anchor.open { actions.songOptions(song) }, modifier = anchor.modifier) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "Song options")
                                    }
                                }
                            }) { Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}

/** The app's logo: the music-play icon and "Coffee", in the primary accent (the play button's colour). */
@Composable
private fun CoffeeLogo() {
    val accent = MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Icon(painterResource(R.drawable.ic_music_play), contentDescription = null, tint = accent, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(6.dp))
        Text("Coffee", color = accent, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
    }
}
