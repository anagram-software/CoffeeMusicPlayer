package xyz.udesh.coffeemusic.ui.compose.player

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.material3.LocalRippleThemeConfiguration
import androidx.compose.material3.ripple
import androidx.compose.runtime.CompositionLocalProvider
import xyz.udesh.coffeemusic.ui.compose.components.NoFocusRing
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import xyz.udesh.coffeemusic.playback.PlayerConnection
import xyz.udesh.coffeemusic.ui.compose.components.SongArtwork
import xyz.udesh.coffeemusic.ui.compose.rememberPlayerState
import org.koin.compose.koinInject

/** Collapsed player shown above the navigation bar. Tap to expand; the caller adds the drag-up gesture ([playerSheetDraggable]). */
@Composable
fun MiniPlayer(onExpand: () -> Unit, modifier: Modifier = Modifier, containerColor: Color = MaterialTheme.colorScheme.surfaceContainer) {
    val state by rememberPlayerState()
    val song = state.song ?: return
    val player: PlayerConnection = koinInject()
    val position by remember(song.id, state.isPlaying) { player.progress(500) }.collectAsState(initial = player.currentPosition)

    // A flat colour, the same as the navigation bar below it.
    Surface(
            color = containerColor,
            modifier = modifier
                    .fillMaxWidth()
                    .clickable(onClick = onExpand)
                    .semantics { contentDescription = "Open player" }) {
        Column {
            LinearProgressIndicator(
                    progress = { if (state.duration > 0) (position.toFloat() / state.duration).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth())
            Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SongArtwork(song, Modifier.size(48.dp))
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(song.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(song.artistName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                IconButton(onClick = { if (state.isPlaying) player.pause() else player.play() }) {
                    Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (state.isPlaying) "Pause" else "Play")
                }
                IconButton(onClick = { player.next() }, enabled = state.hasNext) { Icon(Icons.Default.SkipNext, contentDescription = "Next") }
            }
        }
    }
}

/** Height of [RailMiniPlayer]: the rail keeps this space for it even while nothing plays. */
val RailMiniPlayerHeight = 136.dp // 12 + 56 artwork + 8 + 48 button + 12

/**
 * The mini player at the top of the navigation rail (wide windows, TV): the artwork opens the full
 * player, and play/pause sits inside a ring showing the song's progress. Nothing while nothing plays.
 * [focusRequester] goes on the artwork.
 */
@Composable
fun RailMiniPlayer(onExpand: () -> Unit, modifier: Modifier = Modifier, focusRequester: FocusRequester? = null) {
    val state by rememberPlayerState()
    val song = state.song ?: return
    val player: PlayerConnection = koinInject()
    val position by remember(song.id, state.isPlaying) { player.progress(500) }.collectAsState(initial = player.currentPosition)

    Column(modifier.padding(vertical = 12.dp), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // D-pad focus: a border in the artwork's rounded shape, in place of the ripple's rectangular ring.
        val interactions = remember { MutableInteractionSource() }
        val focused by interactions.collectIsFocusedAsState()
        val shape = MaterialTheme.shapes.medium
        CompositionLocalProvider(LocalRippleThemeConfiguration provides NoFocusRing) {
            SongArtwork(song, Modifier
                    .size(56.dp)
                    .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier)
                    .then(if (focused) Modifier.border(3.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
                    .clip(shape)
                    .clickable(interactionSource = interactions, indication = ripple(), onClick = onExpand)
                    .semantics { contentDescription = "Open player: ${song.title}, ${song.artistName}" },
                    shape)
        }
        Box(contentAlignment = Alignment.Center) {
            CircularProgressIndicator(
                    progress = { if (state.duration > 0) (position.toFloat() / state.duration).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.size(48.dp), strokeWidth = 3.dp,
                    trackColor = MaterialTheme.colorScheme.surfaceContainerHighest)
            IconButton(onClick = { if (state.isPlaying) player.pause() else player.play() }) {
                Icon(if (state.isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (state.isPlaying) "Pause" else "Play")
            }
        }
    }
}
