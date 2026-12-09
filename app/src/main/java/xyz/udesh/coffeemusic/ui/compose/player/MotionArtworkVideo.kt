package xyz.udesh.coffeemusic.ui.compose.player

import androidx.annotation.OptIn
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import android.content.Context
import androidx.lifecycle.LifecycleEventObserver
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.compose.currentStateAsState
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.compose.PlayerSurface
import androidx.media3.ui.compose.SURFACE_TYPE_TEXTURE_VIEW
import org.koin.compose.koinInject
import xyz.udesh.coffeemusic.data.recs.CoffeeRecs
import xyz.udesh.coffeemusic.data.recs.MotionArtwork
import xyz.udesh.coffeemusic.data.recs.MotionClip
import xyz.udesh.coffeemusic.data.recs.MotionClips
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.ui.compose.theme.SongChangeFade

/**
 * [song]'s motion artwork (Coffee Recs) that can play now, following the settings. Known at once for
 * songs and albums already looked up this session ([MotionPrefetch] looks up the playing and next
 * songs'), else empty until it's found.
 */
@Composable
internal fun rememberMotionClips(song: Song): MotionClips {
    val motion: MotionArtwork = koinInject()
    val mode by motion.mode.collectAsStateWithLifecycle()
    val wifiOnly by motion.wifiOnly.collectAsStateWithLifecycle()
    val api by koinInject<CoffeeRecs>().api.collectAsStateWithLifecycle()
    var clips by remember(song.remoteId, song.albumRemoteId, mode, wifiOnly, api) { mutableStateOf(motion.peek(song)) }
    LaunchedEffect(song.remoteId, song.albumRemoteId, mode, wifiOnly, api) { clips = motion.clips(song) }
    return clips
}

/**
 * Looks up the playing song's motion artwork, so the full player opens already knowing it, and the
 * [next] song's, so it's there when the song changes. Only the lookups: no video loads.
 */
@Composable
internal fun MotionPrefetch(song: Song?, next: Song?) {
    val motion: MotionArtwork = koinInject()
    LaunchedEffect(song?.remoteId, next?.remoteId) {
        song?.let { motion.clips(it) }
        next?.let { motion.clips(it) }
    }
}

/**
 * A motion artwork video, looping and silent, centre-cropped to [modifier]'s bounds and clipped to
 * [shape]. Whatever is under it shows until its first frame is drawn, then it fades in; it
 * cross-fades out when [clip] changes or goes. It plays while the music plays and the app is resumed.
 * [onRendered] is called with a clip once its picture shows.
 */
@Composable
internal fun MotionArtworkVideo(clip: MotionClip?, playing: Boolean, modifier: Modifier = Modifier, shape: Shape = RectangleShape,
        onRendered: (MotionClip) -> Unit = {}) {
    Crossfade(clip, modifier, animationSpec = SongChangeFade.spec(), label = "motion artwork") { current ->
        if (current != null) ClipPlayer(current, playing, shape, onRendered)
    }
}

/**
 * Motion artwork players, kept while the full player is closed: closing it pauses the video, and
 * opening it again carries on from the same frame (a new player would start over, under a cover that
 * doesn't line up with the video). Held by [CoffeeApp][xyz.udesh.coffeemusic.ui.compose.CoffeeApp]
 * for the activity's life (provided as [LocalMotionPlayers]); main thread only. At most one unused
 * player is kept (the last one shown), and none once the app is in the background: a paused player
 * still holds a hardware video decoder and its buffers.
 */
@OptIn(UnstableApi::class)
class MotionPlayers(private val context: Context, private val motion: MotionArtwork) {

    class Entry(val player: ExoPlayer) {
        internal var users = 0
        /** The player has drawn a frame: it shows at once when the full player opens again. */
        var rendered by mutableStateOf(false)
            internal set
    }

    private val entries = LinkedHashMap<String, Entry>()

    private fun key(clip: MotionClip) = clip.mediaItem.localConfiguration?.customCacheKey ?: clip.mediaItem.mediaId

    /** [clip] has a player kept with a frame drawn, so it shows at once. */
    fun isRendered(clip: MotionClip) = entries[key(clip)]?.rendered == true

    fun acquire(clip: MotionClip): Entry {
        val key = key(clip)
        // Unused players of other videos go: the album changed while the full player was closed.
        releaseUnused(except = key)
        val entry = entries.getOrPut(key) {
            val player = ExoPlayer.Builder(context).setMediaSourceFactory(motion.mediaSourceFactory).build().apply {
                // No audio track, and no audio focus (never asked for): it mustn't touch the music.
                volume = 0f
                repeatMode = Player.REPEAT_MODE_ONE
                setMediaItem(clip.mediaItem)
                prepare()
            }
            Entry(player).also { entry ->
                player.addListener(object : Player.Listener {
                    override fun onRenderedFirstFrame() {
                        entry.rendered = true
                    }
                })
            }
        }
        entry.users++
        return entry
    }

    /** No longer shown: pauses it, and keeps it for the next time the full player opens. */
    fun release(clip: MotionClip) {
        val key = key(clip)
        val entry = entries[key] ?: return
        entry.users--
        if (entry.users > 0) return
        entry.player.playWhenReady = false
        // Only the last one shown is kept (the other was cross-fading out when the full player closed).
        releaseUnused(except = key)
    }

    fun releaseUnused(except: String? = null) {
        val unused = entries.filter { (key, entry) -> key != except && entry.users == 0 }
        unused.forEach { (key, entry) -> entry.player.release(); entries.remove(key) }
    }

    fun releaseAll() {
        entries.values.forEach { it.player.release() }
        entries.clear()
    }
}

val LocalMotionPlayers = staticCompositionLocalOf<MotionPlayers?> { null }

/** Provides [LocalMotionPlayers] to [content], releasing unused players when the app goes to the background and all of them at the end. */
@Composable
fun ProvideMotionPlayers(content: @Composable () -> Unit) {
    val context = LocalContext.current.applicationContext
    val motion: MotionArtwork = koinInject()
    val players = remember { MotionPlayers(context, motion) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) players.releaseUnused() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            players.releaseAll()
        }
    }
    CompositionLocalProvider(LocalMotionPlayers provides players, content = content)
}

@OptIn(UnstableApi::class)
@Composable
private fun ClipPlayer(clip: MotionClip, playing: Boolean, shape: Shape, onRendered: (MotionClip) -> Unit) {
    val players = LocalMotionPlayers.current ?: return
    val entry = remember(clip) { players.acquire(clip) }
    DisposableEffect(entry) { onDispose { players.release(clip) } }
    val player = entry.player
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    LaunchedEffect(player, playing, lifecycle) {
        val resumed = lifecycle.isAtLeast(Lifecycle.State.RESUMED)
        // The system can take a background app's decoder: start again after an error.
        if (resumed && player.playerError != null) player.prepare()
        player.playWhenReady = playing && resumed
    }
    val currentOnRendered by rememberUpdatedState(onRendered)
    LaunchedEffect(entry.rendered) { if (entry.rendered) currentOnRendered(clip) }
    // A player kept from before shows at once; a new one fades in after its first frame.
    val alpha by animateFloatAsState(if (entry.rendered) 1f else 0f, SongChangeFade.spec(), label = "motion fade")
    BoxWithConstraints(Modifier.fillMaxSize().alpha(alpha).clip(shape)) {
        // Centre crop: the video covers the bounds, overflowing them on one axis.
        val scale = if (clip.width > 0 && clip.height > 0) maxOf(maxWidth.value / clip.width, maxHeight.value / clip.height) else 0f
        val size = if (scale > 0f) Modifier.requiredSize((clip.width * scale).dp, (clip.height * scale).dp) else Modifier.fillMaxSize()
        PlayerSurface(player, size, surfaceType = SURFACE_TYPE_TEXTURE_VIEW)
    }
}
