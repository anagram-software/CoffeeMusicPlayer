package xyz.udesh.coffeemusic.widget

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.KeyEvent
import androidx.annotation.OptIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.glance.ColorFilter
import androidx.glance.GlanceId
import xyz.udesh.coffeemusic.playback.PlaybackService
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.action.actionParametersOf
import androidx.glance.action.ActionParameters
import androidx.glance.GlanceModifier
import androidx.glance.GlanceTheme
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionSendBroadcast
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.components.CircleIconButton
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.ContentScale
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.material3.ColorProviders
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaButtonReceiver
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamicColorScheme
import com.materialkolor.dynamiccolor.ColorSpec
import xyz.udesh.coffeemusic.R
import xyz.udesh.coffeemusic.ui.MainActivity
import xyz.udesh.coffeemusic.ui.compose.components.formatDuration

/** The home-screen widget's receiver (declared in the manifest). */
class NowPlayingWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget = NowPlayingWidget()
}

/**
 * The home-screen widget, in Jetpack Glance with Material 3: the playing song's artwork fills the
 * whole widget, under a scrim in the artwork's own dark surface colour, with the title, the progress
 * and the transport on top, all in colours generated from the artwork (as the full player's are).
 * One resizable widget with three layouts: a 2×2 square (artwork, play/pause), a 4×1 bar (title and
 * transport) and a 4×2 card or larger (title, artist, progress with times, transport). Data comes
 * from [WidgetData], which PlaybackService keeps up to date (the progress every couple of seconds
 * while playing and the screen is on). The buttons act on the running service ([TransportAction]);
 * without one, play starts it through Media3's MediaButtonReceiver, which restores the saved queue.
 */
class NowPlayingWidget : GlanceAppWidget() {

    override val sizeMode = SizeMode.Responsive(setOf(Small, Wide, Large))

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        WidgetData.ensureRestored(context)
        provideContent {
            val state by WidgetData.state.collectAsState()
            val seed = state.seed
            val colors = remember(seed) {
                ColorProviders(dynamicColorScheme(seed ?: DefaultSeed, isDark = true, style = PaletteStyle.TonalSpot,
                        specVersion = ColorSpec.SpecVersion.Default))
            }
            GlanceTheme(colors = colors) { WidgetContent(context, state) }
        }
    }

    override val previewSizeMode = SizeMode.Responsive(setOf(Small, Wide, Large))

    /** The widget picker's preview (Android 15+; see [WidgetPreviews]): the large layout with a sample song. */
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideContent {
            val colors = remember { ColorProviders(dynamicColorScheme(DefaultSeed, isDark = true, style = PaletteStyle.TonalSpot,
                    specVersion = ColorSpec.SpecVersion.Default)) }
            GlanceTheme(colors = colors) {
                WidgetContent(context, WidgetState(song = WidgetSong("Coffee Player", "Your music, on your home screen", null, 214_000),
                        isPlaying = true, positionMs = 80_000))
            }
        }
    }

    companion object {
        /** 2×2: the artwork with a play/pause button. */
        internal val Small = DpSize(110.dp, 110.dp)
        /** 4×1: a bar with the title and the transport. */
        internal val Wide = DpSize(250.dp, 56.dp)
        /** 4×2 and up: title, artist, progress and transport. */
        internal val Large = DpSize(250.dp, 150.dp)

        /** The app's accent, for the colours before the artwork loads or without artwork. */
        internal val DefaultSeed = Color(0xFFFF5252)
    }
}

@Composable
private fun WidgetContent(context: Context, state: WidgetState) {
    val size = LocalSize.current
    val openApp = actionStartActivity<MainActivity>()
    val wide = size.width >= NowPlayingWidget.Wide.width
    val large = wide && size.height >= NowPlayingWidget.Large.height
    Box(GlanceModifier.fillMaxSize().appWidgetBackground().widgetCorners()
            .background(GlanceTheme.colors.surface).clickable(openApp)) {
        // The artwork, filling the widget, under a scrim in the theme's surface colour so text reads on any cover.
        val artwork = state.artwork
        if (artwork != null) {
            Image(ImageProvider(artwork), contentDescription = null, contentScale = ContentScale.Crop, modifier = GlanceModifier.fillMaxSize())
        } else {
            // No artwork: the accent, with the app's icon where it doesn't meet the text (none in the bar).
            Box(GlanceModifier.fillMaxSize().background(GlanceTheme.colors.primaryContainer).padding(16.dp),
                    contentAlignment = if (large) Alignment.TopEnd else Alignment.Center) {
                if (large || !wide) Image(ImageProvider(R.drawable.ic_music_play), contentDescription = null,
                        colorFilter = ColorFilter.tint(GlanceTheme.colors.onPrimaryContainer), modifier = GlanceModifier.size(40.dp))
            }
        }
        Image(ImageProvider(if (wide && !large) R.drawable.widget_scrim_bar else R.drawable.widget_scrim), contentDescription = null,
                contentScale = ContentScale.FillBounds, colorFilter = ColorFilter.tint(GlanceTheme.colors.surface),
                modifier = GlanceModifier.fillMaxSize())
        when {
            large -> LargeLayout(context, state)
            wide -> BarLayout(context, state)
            else -> SmallLayout(context, state)
        }
    }
}

/** 4×2 and up: title and artist, the progress with times, and the transport, over the artwork. */
@Composable
private fun LargeLayout(context: Context, state: WidgetState) {
    Column(GlanceModifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.Bottom) {
        SongText(state, titleSize = 17)
        Spacer(GlanceModifier.height(10.dp))
        Progress(state)
        val song = state.song
        if (song != null) {
            Spacer(GlanceModifier.height(4.dp))
            Row(GlanceModifier.fillMaxWidth()) {
                Text(formatDuration(state.positionMs), style = smallText())
                Spacer(GlanceModifier.defaultWeight())
                Text(formatDuration(song.durationMs), style = smallText())
            }
        }
        Spacer(GlanceModifier.height(6.dp))
        Row(GlanceModifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalAlignment = Alignment.CenterVertically) {
            Transport(context, state, playSize = 56.dp)
        }
    }
}

/** 4×1: the title and artist beside the transport, a slim progress line along the bottom. */
@Composable
private fun BarLayout(context: Context, state: WidgetState) {
    Column(GlanceModifier.fillMaxSize()) {
        Row(GlanceModifier.fillMaxWidth().defaultWeight().padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) { SongText(state, titleSize = 15) }
            Spacer(GlanceModifier.width(8.dp))
            Transport(context, state, playSize = 44.dp)
        }
        if (state.song != null) Progress(state, thin = true)
    }
}

/** 2×2: the artwork with a play/pause button in the corner and a slim progress line. */
@Composable
private fun SmallLayout(context: Context, state: WidgetState) {
    Column(GlanceModifier.fillMaxSize()) {
        Box(GlanceModifier.fillMaxWidth().defaultWeight().padding(10.dp), contentAlignment = Alignment.BottomEnd) {
            PlayButton(context, state, 48.dp)
        }
        if (state.song != null) Progress(state, thin = true)
    }
}

@Composable
private fun SongText(state: WidgetState, titleSize: Int) {
    val song = state.song
    Text(song?.title ?: "Nothing playing", maxLines = 1,
            style = TextStyle(color = GlanceTheme.colors.onSurface, fontSize = titleSize.sp, fontWeight = FontWeight.Bold))
    Text(song?.artist ?: "Tap play to pick up where you left off", maxLines = 1,
            style = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = (titleSize - 3).sp))
}

/** The playback progress: a rounded bar, or a full-width line along the widget's bottom edge when [thin]. */
@Composable
private fun Progress(state: WidgetState, thin: Boolean = false) {
    LinearProgressIndicator(progress = state.progress,
            modifier = GlanceModifier.fillMaxWidth().height(if (thin) 3.dp else 5.dp).then(if (thin) GlanceModifier else GlanceModifier.cornerRadius(3.dp)),
            color = GlanceTheme.colors.primary, backgroundColor = ColorProvider(Color.White.copy(alpha = 0.25f)))
}

@Composable
private fun Transport(context: Context, state: WidgetState, playSize: androidx.compose.ui.unit.Dp) {
    CircleIconButton(ImageProvider(R.drawable.widget_ic_skip_previous), contentDescription = "Previous",
            onClick = transport(WidgetTransport.PREVIOUS), backgroundColor = null,
            contentColor = GlanceTheme.colors.onSurface)
    Spacer(GlanceModifier.width(4.dp))
    PlayButton(context, state, playSize)
    Spacer(GlanceModifier.width(4.dp))
    CircleIconButton(ImageProvider(R.drawable.widget_ic_skip_next), contentDescription = "Next",
            onClick = transport(WidgetTransport.NEXT), backgroundColor = null,
            contentColor = GlanceTheme.colors.onSurface)
}

@Composable
private fun PlayButton(context: Context, state: WidgetState, size: androidx.compose.ui.unit.Dp) {
    CircleIconButton(ImageProvider(if (state.isPlaying) R.drawable.widget_ic_pause else R.drawable.widget_ic_play),
            contentDescription = if (state.isPlaying) "Pause" else "Play",
            onClick = if (state.serviceRunning) transport(WidgetTransport.PLAY_PAUSE)
                    else actionSendBroadcast(mediaKeyIntent(context, KeyEvent.KEYCODE_MEDIA_PLAY)), modifier = GlanceModifier.size(size),
            backgroundColor = GlanceTheme.colors.primary, contentColor = GlanceTheme.colors.onPrimary)
}

@Composable
private fun smallText() = TextStyle(color = GlanceTheme.colors.onSurfaceVariant, fontSize = 11.sp)

/** The launcher's widget corner radius on Android 12+, else a fixed one. */
private fun GlanceModifier.widgetCorners(): GlanceModifier =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) cornerRadius(android.R.dimen.system_app_widget_background_radius) else cornerRadius(20.dp)

/** The widget's transport buttons, handled by the running PlaybackService. */
enum class WidgetTransport { PLAY_PAUSE, NEXT, PREVIOUS }

private val TransportKey = ActionParameters.Key<String>("transport")

/**
 * Media3's MediaButtonReceiver only passes on play (it would otherwise start the service without a
 * notification), so the buttons go straight to the running service; with no service, play goes
 * through the receiver, which starts it and resumes the saved queue.
 */
class TransportAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val action = parameters[TransportKey]?.let { runCatching { WidgetTransport.valueOf(it) }.getOrNull() } ?: return
        withContext(Dispatchers.Main) {
            val service = PlaybackService.running
            if (service != null) service.widgetTransport(action)
            else if (action == WidgetTransport.PLAY_PAUSE) context.sendBroadcast(mediaKeyIntent(context, KeyEvent.KEYCODE_MEDIA_PLAY))
        }
    }
}

private fun transport(action: WidgetTransport): Action =
        actionRunCallback<TransportAction>(actionParametersOf(TransportKey to action.name))

/** A media key for Media3's MediaButtonReceiver (explicit; the data URI keeps each key's PendingIntent distinct). */
@OptIn(UnstableApi::class)
private fun mediaKeyIntent(context: Context, keyCode: Int): Intent =
        Intent(Intent.ACTION_MEDIA_BUTTON)
                .setComponent(ComponentName(context, MediaButtonReceiver::class.java))
                .setData("coffee://widget/key/$keyCode".toUri())
                .putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(KeyEvent.ACTION_DOWN, keyCode))

/**
 * Publishes the widget's generated preview to the widget picker (Android 15+; older versions show the
 * `preview_now_playing_widget` drawable). The system limits how often previews can be set, so it's
 * done once per app version.
 */
object WidgetPreviews {
    suspend fun publish(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val prefs = context.getSharedPreferences("widget", Context.MODE_PRIVATE)
        val version = xyz.udesh.coffeemusic.BuildConfig.VERSION_CODE
        if (prefs.getInt("preview_version", -1) == version) return
        val result = runCatching { androidx.glance.appwidget.GlanceAppWidgetManager(context).setWidgetPreviews(NowPlayingWidgetReceiver::class) }
        if (result.getOrNull() == androidx.glance.appwidget.GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS) {
            prefs.edit { putInt("preview_version", version) }
        }
    }
}
