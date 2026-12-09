package xyz.udesh.coffeemusic.ui.compose.player

import xyz.udesh.coffeemusic.ui.compose.components.rememberOptionsAnchor
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.clip
import xyz.udesh.coffeemusic.R
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.painterResource
import androidx.compose.material3.CenterAlignedTopAppBar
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
import androidx.compose.material.icons.filled.PlaylistRemove
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import xyz.udesh.coffeemusic.ui.compose.OptionsExtra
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
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.ui.draw.blur
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import xyz.udesh.coffeemusic.ui.compose.theme.SongChangeFade
import xyz.udesh.coffeemusic.ui.compose.components.ArtworkImage
import androidx.compose.material.icons.filled.MusicNote
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.coroutineScope
import coil3.SingletonImageLoader
import androidx.compose.animation.togetherWith
import androidx.compose.animation.fadeOut
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import android.content.Context
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import coil3.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import android.os.Build
import xyz.udesh.coffeemusic.utils.artworkData
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.unit.DpSize
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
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
import com.materialkolor.hct.Hct
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.draw.drawBehind
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.scaleIn
import androidx.compose.ui.draw.shadow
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
import xyz.udesh.coffeemusic.ui.compose.components.PlayPauseIcon
import xyz.udesh.coffeemusic.playback.PlayerUiState
import xyz.udesh.coffeemusic.playback.RepeatModes
import xyz.udesh.coffeemusic.ui.compose.LocalAppActions
import xyz.udesh.coffeemusic.ui.compose.components.SongArtwork
import xyz.udesh.coffeemusic.ui.compose.components.formatDuration
import xyz.udesh.coffeemusic.ui.compose.rememberPlayerState
import org.koin.compose.koinInject
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import xyz.udesh.coffeemusic.data.recs.MotionArtwork
import xyz.udesh.coffeemusic.data.recs.MotionClip
import xyz.udesh.coffeemusic.data.recs.MotionMode
import androidx.compose.ui.platform.LocalWindowInfo
import org.koin.compose.viewmodel.koinViewModel
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlinx.coroutines.delay
import kotlin.math.abs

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

    // TV: Back closes the player, and the song's options are reached from the artist/album links instead.
    val tv = rememberNoTouchscreen()
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) {
    // The artwork, blurred under a scrim, fills the background (a setting; off: the plain surface colour).
    val artworkBackground by viewModel.artworkBackground.collectAsStateWithLifecycle()
    // The artwork shown: the previous song's stays until the next one's has loaded, then both cross-fade.
    val artwork = rememberLoadedArtwork(song)
    // Motion artwork (Coffee Recs). "Tall": the portrait video fills the player in place of the cover
    // (phones and tablets held upright), over the cover stretched to fill the player until it plays (also
    // while the album is still being looked up, which MotionPrefetch has usually done already); albums
    // without one get the usual layout. Otherwise the cover moves ("Square").
    val motion = rememberMotionClips(song)
    val motionMode by koinInject<MotionArtwork>().mode.collectAsStateWithLifecycle()
    val window = LocalWindowInfo.current.containerSize
    val tallLayout = motionMode == MotionMode.TALL && !tv && window.height > window.width &&
            (motion == null || motion.clips?.tall != null)
    val tallClip = motion?.clips?.tall?.takeIf { tallLayout }
    val squareClip = if (tallLayout) null else motion?.clips?.let { it.square ?: it.tall }
    if (artworkBackground) ArtworkBackdrop(artwork, tv)
    AnimatedVisibility(tallLayout, Modifier.fillMaxSize(), enter = fadeIn(SongChangeFade.spec()), exit = fadeOut(SongChangeFade.spec())) {
        TallMotion(artwork, tallClip, state.isPlaying)
    }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        // One foreground colour for the bar's buttons and the "Up next" title; the logo uses the accent.
        val barContent = MaterialTheme.colorScheme.onSurface
        CenterAlignedTopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent, titleContentColor = barContent,
                        navigationIconContentColor = barContent, actionIconContentColor = barContent),
                navigationIcon = {
                    if (!tv) IconButton(onClick = onCollapse) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Close player") }
                },
                title = {
                    if (showQueue) Text("Up next", style = MaterialTheme.typography.titleMedium)
                    else CoffeeLogo()
                },
                actions = {
                    if (showQueue) {
                        // TV: shuffle and repeat live here, leaving the transport row centred.
                        if (tv) {
                            ShuffleButton(state)
                            RepeatButton(state)
                        }
                        IconButton(onClick = { actions.addToPlaylist(state.queue) }) {
                            Icon(Icons.AutoMirrored.Filled.PlaylistAdd, contentDescription = "Save queue as playlist")
                        }
                        val player: PlayerConnection = koinInject()
                        IconButton(onClick = { player.clearQueue() }) { Icon(Icons.Default.ClearAll, contentDescription = "Clear queue") }
                    } else if (!tv) {
                        val anchor = rememberOptionsAnchor()
                        IconButton(onClick = anchor.open {
                            actions.songOptions(song, extras = listOf(OptionsExtra(Icons.Default.Share, "Share as story") { actions.shareStory(song) }))
                        }, modifier = anchor.modifier) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Song options")
                        }
                    }
                })
        if (showQueue) {
            QueueList(state, artworkBackground, Modifier.weight(1f))
            TextButton(onClick = { showQueue = false }, modifier = Modifier.align(Alignment.CenterHorizontally).padding(8.dp)) { Text("Back to player") }
            return@Column
        }
        if (tv) {
            // TV: artwork (or lyrics) centred above the controls: the artwork is as large as the space left
            // over, the controls span the width.
            Column(Modifier.weight(1f).fillMaxWidth().padding(start = 24.dp, end = 24.dp, bottom = 16.dp), verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally) {
                BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                    // Lyrics use the whole area; the artwork stays square within it.
                    ArtOrLyrics(artwork, squareClip, tallLayout, state.isPlaying, showLyrics, if (showLyrics) Modifier.fillMaxSize()
                            else Modifier.aspectRatio(1f, matchHeightConstraintsFirst = maxWidth > maxHeight))
                }
                Controls(state, song, viewModel, showLyrics, lyricsAvailable, initialFocus) { showQueue = true }
            }
        } else BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            // Phones and tablets: side by side when wider than tall, else artwork above the controls.
            val wide = maxWidth > maxHeight
            if (wide) {
                Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(24.dp), verticalAlignment = Alignment.CenterVertically) {
                    ArtOrLyrics(artwork, squareClip, tallLayout, state.isPlaying, showLyrics, Modifier.fillMaxHeight().aspectRatio(1f, matchHeightConstraintsFirst = true))
                    Column(Modifier.weight(1f)) { Controls(state, song, viewModel, showLyrics, lyricsAvailable, initialFocus) { showQueue = true } }
                }
            } else {
                Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), verticalArrangement = Arrangement.SpaceEvenly) {
                    ArtOrLyrics(artwork, squareClip, tallLayout, state.isPlaying, showLyrics, Modifier.fillMaxWidth().weight(1f, fill = false).aspectRatio(1f))
                    Controls(state, song, viewModel, showLyrics, lyricsAvailable, initialFocus) { showQueue = true }
                }
            }
        }
    }
    }
}

/**
 * The song's artwork filling the screen, blurred, under a scrim; cross-fades between songs.
 * TV: blurred (API 31+) under a dark scrim. Phones and tablets: a tiny decode scaled up, so it's soft
 * on every API level (and smoothed by a blur on 31+), under a gradient of the theme's surface colour
 * (dark: 78% at the top to 92% at the bottom; light: 72% to 86%, over a saturated copy) so text and controls read in both themes,
 * then a light wash of the theme's primary colour (the artwork's), as the player had before.
 */
@Composable
private fun ArtworkBackdrop(artwork: Any?, tv: Boolean) {
    val context = LocalContext.current
    // Phones and tablets: strong enough that bright artwork can't wash out the text and controls,
    // strongest at the bottom where most of them are.
    // Light theme: a little less cover (dark text needs less), over a saturated copy of the artwork.
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val light = surface.luminance() > 0.5f
    val (top, middle, bottom) = if (light) Triple(0.72f, 0.78f, 0.86f) else Triple(0.78f, 0.84f, 0.92f)
    // The artwork-seeded accent over everything, so the player keeps the colour it had before the backdrop
    // (the surfaces alone are nearly neutral).
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = if (light) 0.12f else 0.1f)
    val scrim = if (tv) SolidColor(Color.Black.copy(alpha = 0.7f))
            else Brush.verticalGradient(0f to surface.copy(alpha = top), 0.5f to surface.copy(alpha = middle), 1f to surface.copy(alpha = bottom))
    Crossfade(artwork, Modifier.fillMaxSize(), animationSpec = SongChangeFade.spec(), label = "backdrop") { model ->
        Box(Modifier.fillMaxSize()) {
            if (tv) AsyncImage(model = model, contentDescription = null, contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().blur(40.dp))
            else AsyncImage(model = remember(model) { backdropRequest(context, model) },
                    contentDescription = null, contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low,
                    // Light theme: more saturated, so what shows through the light scrim is colour, not grey.
                    colorFilter = if (light) LightBackdropFilter else null,
                    modifier = Modifier.fillMaxSize().blur(24.dp))
            Box(Modifier.fillMaxSize().background(scrim))
            if (!tv) Box(Modifier.fillMaxSize().background(tint))
        }
    }
}

/**
 * Tall motion artwork: the whole video (3:4) across the player's width from below the status bar,
 * faded in behind the top bar (so its logo and buttons don't cover the titles and faces often at the
 * top) and out at its bottom into the backdrop behind the song details and controls (as tall as the
 * screen, it would be cropped to well under its width). The cover, cropped to the same box, shows
 * until the video plays.
 */
@Composable
private fun TallMotion(artwork: Any?, clip: MotionClip?, playing: Boolean) {
    val context = LocalContext.current
    val ratio = clip?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width.toFloat() / it.height } ?: (3f / 4f)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))
                .fillMaxWidth().aspectRatio(ratio)
                // Fades the top in behind the top bar and the bottom out (into whatever is behind), video included.
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(TallMotionMask, blendMode = BlendMode.DstIn)
                }) {
            Crossfade(artwork, Modifier.fillMaxSize(), animationSpec = SongChangeFade.spec(), label = "tall artwork") { model ->
                // The size rememberLoadedArtwork preloads, so it shows from the memory cache.
                AsyncImage(model = remember(model) { ImageRequest.Builder(context).data(model).size(ArtworkPreloadSize).build() },
                        contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            MotionArtworkVideo(clip, playing, Modifier.fillMaxSize())
        }
    }
}

/**
 * [TallMotion]'s alpha mask, top to bottom: eased in over the top 22% (about the top bar's height:
 * the bar's logo sits over the faint part), opaque, then eased out from 60%. Smoothstep stops, so
 * neither end shows a band.
 */
private val TallMotionMask: Brush = run {
    fun smooth(t: Float) = t * t * (3 - 2 * t)
    val steps = 8
    val fadeIn = (0..steps).map { i -> val t = i / steps.toFloat(); 0.22f * t to Color.Black.copy(alpha = smooth(t)) }
    val fadeOut = (0..steps).map { i -> val t = i / steps.toFloat(); (0.6f + 0.4f * t) to Color.Black.copy(alpha = 1 - smooth(t)) }
    Brush.verticalGradient(*(fadeIn + fadeOut).toTypedArray())
}

/**
 * The full player's artwork shadow (also under the lyrics card, and on the story image): a soft, near-black shadow with a hint
 * of the player's accent hue (the artwork's own colour) around the artwork's rounded square, a little lower than it, which
 * shows on light and dark backdrops alike (Material's elevation shadows, lit from above, all but
 * vanish on the player's dark surfaces). Below API 28, where a blur can't be drawn with hardware
 * acceleration, an elevation shadow in that shade instead.
 */
@Composable
internal fun Modifier.artworkShadow(): Modifier {
    val shape = MaterialTheme.shapes.large
    // Near black with a hint of the accent's hue (tone 6, chroma capped low, so no artwork makes it
    // garish); the same in light and dark themes, and following the accent between songs.
    val primary = MaterialTheme.colorScheme.primary
    val accent = remember(primary) {
        val hct = Hct.fromInt(primary.toArgb())
        Color(Hct.from(hct.hue, minOf(hct.chroma, 12.0), 6.0).toInt())
    }
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        return shadow(24.dp, shape, ambientColor = accent, spotColor = accent)
    }
    val corner = (shape as? CornerBasedShape)
    return drawBehind {
        val radius = corner?.topStart?.toPx(size, this) ?: 0f
        val blur = 24.dp.toPx()
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = accent.copy(alpha = 0.7f).toArgb()
            maskFilter = android.graphics.BlurMaskFilter(blur, android.graphics.BlurMaskFilter.Blur.NORMAL)
        }
        val dy = 8.dp.toPx()
        drawContext.canvas.nativeCanvas.drawRoundRect(0f, dy, size.width, size.height + dy, radius, radius, paint)
    }
}

/** Saturates the light-theme backdrop (dark artwork would otherwise turn grey under the light scrim). */
private val LightBackdropFilter = ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.8f) })

/** Pixels the phone/tablet backdrop is decoded at: small enough that scaling it up blurs it. */
private const val BackdropSize = 48

private fun backdropRequest(context: Context, model: Any?) = ImageRequest.Builder(context).data(model).size(BackdropSize).build()

@Composable
private fun ArtOrLyrics(artwork: Any?, motion: MotionClip?, hideArtwork: Boolean, playing: Boolean, showLyrics: Boolean, modifier: Modifier) {
    // The default transition, without clipping to the bounds (which would cut off the artwork's shadow).
    AnimatedContent(showLyrics, modifier = modifier, label = "artwork", transitionSpec = {
        (fadeIn(tween(220, delayMillis = 90)) + scaleIn(tween(220, delayMillis = 90), initialScale = 0.92f))
                .togetherWith(fadeOut(tween(90))).using(SizeTransform(clip = false))
    }) { lyrics ->
        // The lyrics card casts the artwork's shadow too, so switching between them keeps the same depth.
        if (lyrics) LyricsPanel(Modifier.fillMaxSize().artworkShadow())
        // A soft shadow under the artwork lifts it off the backdrop (it stays put while the artwork cross-fades).
        // Hidden while a tall motion video fills the player: the space stays, so the controls don't move.
        else Crossfade(hideArtwork, Modifier.fillMaxSize(), animationSpec = SongChangeFade.spec(), label = "artwork shown") { hidden ->
            if (!hidden) Box(Modifier.fillMaxSize().artworkShadow()) {
                Crossfade(artwork, Modifier.fillMaxSize(), animationSpec = SongChangeFade.spec(), label = "song artwork") { model ->
                    ArtworkImage(model, Icons.Default.MusicNote, Modifier.fillMaxSize(), MaterialTheme.shapes.large)
                }
                // The album's square motion artwork, over the cover once it plays.
                MotionArtworkVideo(motion, playing, Modifier.fillMaxSize(), MaterialTheme.shapes.large)
            }
        }
    }
}


/**
 * The artwork to show for [song]. When the song changes, the previous artwork stays until the next
 * one is loaded (the player's picture and the backdrop's, so neither shows a placeholder), at most
 * [ArtworkWaitMs]; then it changes, and the player cross-fades. The first artwork shows at once.
 */
@Composable
private fun rememberLoadedArtwork(song: Song): Any? {
    val context = LocalContext.current
    val target = song.artworkData()
    var shown by remember { mutableStateOf(target) }
    LaunchedEffect(target) {
        if (target == shown) return@LaunchedEffect
        if (target != null) {
            val loader = SingletonImageLoader.get(context)
            withTimeoutOrNull(ArtworkWaitMs) {
                coroutineScope {
                    launch { loader.execute(ImageRequest.Builder(context).data(target).size(ArtworkPreloadSize).build()) }
                    launch { loader.execute(backdropRequest(context, target)) }
                }
            }
        }
        shown = target
    }
    return shown
}

/** Longest the previous artwork stays while the next loads (a slow server shouldn't hold the old one). */
private const val ArtworkWaitMs = 1500L

/** Pixels the next artwork is loaded at: at least the player's artwork, so it shows from the memory cache. */
private const val ArtworkPreloadSize = 1024

@Composable
private fun Controls(state: PlayerUiState, song: Song, viewModel: NowPlayingViewModel, showLyrics: Boolean, lyricsAvailable: Boolean,
        initialFocus: FocusRequester?, onQueue: () -> Unit) {
    val player: PlayerConnection = koinInject()
    val isFavorite by viewModel.isFavorite.collectAsStateWithLifecycle()
    val position by remember(song.id, state.isPlaying) { player.progress(250) }.collectAsState(initial = player.currentPosition)
    var seeking by remember { mutableStateOf(false) }
    var seekValue by remember { mutableFloatStateOf(0f) }
    // After a drag, the seek target, shown until the polled position catches up (it would otherwise
    // jump back to the pre-seek position for up to one poll).
    var pendingSeek by remember(song.id) { mutableStateOf<Long?>(null) }
    LaunchedEffect(position, pendingSeek) {
        val target = pendingSeek ?: return@LaunchedEffect
        if (abs(position - target) < 1500) pendingSeek = null
        else { delay(1000); pendingSeek = null }
    }
    val duration = state.duration.coerceAtLeast(1)

    val showQuality by viewModel.showQuality.collectAsStateWithLifecycle()
    // TV: no format pill, and the song's details share the row with the transport, which is centred.
    // Phones and tablets keep the original layout.
    val tv = rememberNoTouchscreen()

    @Composable
    fun FavoriteButton() =
        IconToggleButton(checked = isFavorite, onCheckedChange = { viewModel.toggleFavorite() }, shapes = IconButtonDefaults.toggleableShapes()) {
            Icon(if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites")
        }

    @Composable
    fun SongInfo(modifier: Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        // The title and artist fade to the next song's.
        AnimatedContent(song, Modifier.weight(1f), contentKey = { it.id }, label = "song info",
                transitionSpec = { fadeIn(SongChangeFade.spec()) togetherWith fadeOut(SongChangeFade.spec()) }) { song ->
        Column {
            Text(song.title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            // Artist and album open their pages (offset so the text lines up with the title).
            val actions = LocalAppActions.current
            Row(Modifier.offset(x = (-6).dp), verticalAlignment = Alignment.CenterVertically) {
                SongLink(song.artistName, Modifier.weight(1f, fill = false),
                        onClick = { actions.openArtist(song) }.takeIf { !song.isRemote || song.artistRemoteId != null })
                Text("•", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SongLink(song.albumName, Modifier.weight(1f, fill = false),
                        onClick = { actions.openAlbum(song) }.takeIf { !song.isRemote || song.albumRemoteId != null })
            }
        }
        }
        if (!tv) FavoriteButton()
    }

    @Composable
    fun Transport() {
        IconButton(onClick = { player.previous() }, enabled = state.hasPrevious, modifier = Modifier.size(56.dp), shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.Default.SkipPrevious, contentDescription = "Previous", modifier = Modifier.size(36.dp))
        }
        // Expressive player: round while paused, a rounded square while playing (morphing with the icon,
        // on the same spring); squeezes when pressed.
        val corner by animateDpAsState(if (state.isPlaying) 24.dp else 36.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "play shape")
        FilledIconButton(onClick = { if (state.isPlaying) player.pause() else player.play() },
                modifier = Modifier.size(72.dp).then(if (initialFocus != null) Modifier.focusRequester(initialFocus) else Modifier),
                shapes = IconButtonDefaults.shapes(shape = RoundedCornerShape(corner), pressedShape = RoundedCornerShape(16.dp)),
                colors = IconButtonDefaults.filledIconButtonColors()) {
            PlayPauseIcon(state.isPlaying, size = 40.dp)
        }
        IconButton(onClick = { player.next() }, enabled = state.hasNext, modifier = Modifier.size(56.dp), shapes = IconButtonDefaults.shapes()) {
            Icon(Icons.Default.SkipNext, contentDescription = "Next", modifier = Modifier.size(36.dp))
        }
    }

    @Composable
    fun LyricsAndQueue() {
        if (lyricsAvailable) IconToggleButton(checked = showLyrics, onCheckedChange = { viewModel.toggleLyrics() },
                shapes = IconButtonDefaults.toggleableShapes()) {
            Icon(Icons.Default.Lyrics, contentDescription = if (showLyrics) "Hide lyrics" else "Show lyrics",
                    tint = if (showLyrics) MaterialTheme.colorScheme.primary else LocalContentColor.current)
        }
        IconButton(onClick = onQueue, shapes = IconButtonDefaults.shapes()) {
            Icon(xyz.udesh.coffeemusic.ui.compose.components.QueueIcon, contentDescription = "Up next")
        }
    }

    Column(Modifier.fillMaxWidth()) {
        if (showQuality && !tv) {
            Spacer(Modifier.height(12.dp))
            TrackQuality(state.audioQuality?.label(), Modifier.align(Alignment.CenterHorizontally))
            Spacer(Modifier.height(16.dp))
        } else Spacer(Modifier.height(16.dp))
        if (!tv) SongInfo(Modifier.fillMaxWidth())
        val slider = remember { SliderState() }
        val shownPosition = pendingSeek ?: position
        slider.value = if (seeking) seekValue else (shownPosition.toFloat() / duration).coerceIn(0f, 1f)
        val sliderInteractions = remember { MutableInteractionSource() }
        val sliderFocused by sliderInteractions.collectIsFocusedAsState()
        val elapsed = formatDuration(if (seeking) (seekValue * duration).toLong() else shownPosition)
        @Composable
        fun ProgressSlider(modifier: Modifier = Modifier) = Slider(
                state = slider,
                modifier = modifier,
                onValueChange = { seeking = true; seekValue = it },
                // Only after a change: with a D-pad the slider can finish without one (focus moving onto it),
                // which would seek to a stale value.
                onValueChangeFinished = {
                    if (seeking) {
                        val target = (seekValue * duration).toLong()
                        pendingSeek = target
                        player.currentPosition = target
                    }
                    seeking = false
                },
                interactionSource = sliderInteractions,
                // TV: a slim track with a short handle, which grows while the slider has focus.
                thumb = {
                    if (tv) SliderDefaults.Thumb(sliderInteractions, thumbSize = DpSize(4.dp, if (sliderFocused) 28.dp else 16.dp))
                    else SliderDefaults.Thumb(sliderInteractions)
                },
                track = { state ->
                    if (tv) SliderDefaults.Track(state, Modifier.height(if (sliderFocused) 8.dp else 4.dp),
                            drawStopIndicator = null, thumbTrackGapSize = 4.dp)
                    else SliderDefaults.Track(state)
                })
        // TV: the times either side of the bar; elsewhere under its ends.
        if (tv) Row(verticalAlignment = Alignment.CenterVertically) {
            Text(elapsed, style = MaterialTheme.typography.labelLarge)
            Spacer(Modifier.width(16.dp))
            ProgressSlider(Modifier.weight(1f))
            Spacer(Modifier.width(16.dp))
            Text(formatDuration(state.duration), style = MaterialTheme.typography.labelLarge)
        } else {
            ProgressSlider()
            Row {
                Text(elapsed, style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.weight(1f))
                Text(formatDuration(state.duration), style = MaterialTheme.typography.labelMedium)
            }
        }
        Spacer(Modifier.height(8.dp))
        if (tv) {
            // Song details | transport, centred | favourite, lyrics and queue: the sides take equal widths.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                SongInfo(Modifier.weight(1f))
                Spacer(Modifier.width(24.dp))
                Transport()
                Spacer(Modifier.width(24.dp))
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                    FavoriteButton()
                    LyricsAndQueue()
                }
            }
        } else {
            // Shuffle, the transport and repeat across the width; lyrics and the queue under them.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                ShuffleButton(state)
                Transport()
                RepeatButton(state)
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
}

/** The artist or album under the title: opens its page, or plain text when there's none to open. */
@Composable
private fun SongLink(text: String, modifier: Modifier, onClick: (() -> Unit)?) {
    Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = modifier
                    .clip(MaterialTheme.shapes.small)
                    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                    .padding(horizontal = 6.dp, vertical = 4.dp))
}

@Composable
private fun ShuffleButton(state: PlayerUiState) {
    val player: PlayerConnection = koinInject()
    IconToggleButton(checked = state.shuffle, onCheckedChange = { player.shuffleEnabled = it }, shapes = IconButtonDefaults.toggleableShapes()) {
        Icon(Icons.Default.Shuffle, contentDescription = if (state.shuffle) "Shuffle on" else "Shuffle off",
                tint = if (state.shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun RepeatButton(state: PlayerUiState) {
    val player: PlayerConnection = koinInject()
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
private fun QueueList(state: PlayerUiState, artworkBackground: Boolean, modifier: Modifier) {
    val player: PlayerConnection = koinInject()
    val actions = LocalAppActions.current
    // Local copy so drags are smooth; moves are sent to the player as they happen. Rows are keyed by song
    // (and which copy of it), not by position: after a removal the next song would otherwise take over the
    // removed row's key, and with it the row's dismissed swipe state.
    val items = remember { mutableStateListOf<Pair<String, Song>>() }
    LaunchedEffect(state.queue) {
        items.clear()
        items.addAll(queueKeys(state.queue).zip(state.queue))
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
                        // Gone from the list at once, not when the player reports the new queue.
                        items.removeAt(index)
                        if (state.queue.size > 1) player.removeFromQueue(index) else player.clearQueue()
                    }
                }
                // Drawn only while swiping, in the row's shape, so it doesn't show through the rounded corners.
                val rowShape = ListItemDefaults.shapes().shape
                SwipeToDismissBox(dismiss, backgroundContent = {
                    val direction = dismiss.dismissDirection
                    if (direction != androidx.compose.material3.SwipeToDismissBoxValue.Settled) {
                        // The icon sits on the side the row is uncovering.
                        val start = direction == androidx.compose.material3.SwipeToDismissBoxValue.StartToEnd
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer, rowShape).padding(horizontal = 24.dp),
                                contentAlignment = if (start) Alignment.CenterStart else Alignment.CenterEnd) {
                            Icon(Icons.Default.PlaylistRemove, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
                        }
                    }
                }) {
                    ListItem(
                            onClick = { player.playAt(index) },
                            modifier = if (index == state.index) Modifier.focusRequester(currentFocus) else Modifier,
                            colors = if (index == state.index) ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                            // Transparent over the artwork backdrop; otherwise, and while swiped (so the swipe-to-remove
                            // background behind it doesn't show through), opaque in the player's colour.
                            else ListItemDefaults.colors(containerColor =
                                    if (artworkBackground && dismiss.dismissDirection == androidx.compose.material3.SwipeToDismissBoxValue.Settled)
                                        Color.Transparent
                                    else MaterialTheme.colorScheme.surfaceContainer),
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
                                    IconButton(onClick = anchor.open {
                            actions.songOptions(song, extras = listOf(OptionsExtra(Icons.Default.Share, "Share as story") { actions.shareStory(song) }))
                        }, modifier = anchor.modifier) {
                                        Icon(Icons.Default.MoreVert, contentDescription = "Song options")
                                    }
                                }
                            }) { Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}

/** Stable list keys for [queue]: each song's ID, numbered when it's queued more than once. */
internal fun queueKeys(queue: List<Song>): List<String> {
    val seen = HashMap<Long, Int>()
    return queue.map { song ->
        val n = seen.merge(song.id, 1, Int::plus)!! - 1
        "${song.id}#$n"
    }
}

/** The app's logo: the music-play icon and "Coffee", in the primary accent (the play button's colour). */
@Composable
internal fun CoffeeLogo() {
    val accent = MaterialTheme.colorScheme.primary
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Icon(painterResource(R.drawable.ic_music_play), contentDescription = null, tint = accent, modifier = Modifier.size(32.dp))
        Spacer(Modifier.width(6.dp))
        Text("Coffee", color = accent, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Medium)
    }
}
