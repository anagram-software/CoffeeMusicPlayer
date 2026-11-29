package xyz.udesh.coffeemusic.widget

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.updateAll
import androidx.palette.graphics.Palette
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import xyz.udesh.coffeemusic.utils.loadBitmap

/** What the widget shows: the current song (null: nothing queued) and where playback is. */
data class WidgetSong(
        val title: String,
        val artist: String,
        /** The song's artwork as a content URI from ArtworkProvider (null: none). */
        val artworkUri: Uri?,
        val durationMs: Long
)

data class WidgetState(
        val song: WidgetSong? = null,
        val isPlaying: Boolean = false,
        /** The playback service is running: the buttons act on it directly (else play starts it). */
        val serviceRunning: Boolean = false,
        val positionMs: Long = 0,
        /** The artwork, decoded for the widget, and its seed colour (both null while loading or without artwork). */
        val artwork: Bitmap? = null,
        val seed: Color? = null
) {
    val progress: Float get() = song?.durationMs?.takeIf { it > 0 }?.let { (positionMs.toFloat() / it).coerceIn(0f, 1f) } ?: 0f
}

/**
 * The widget's data, pushed by PlaybackService and read by [NowPlayingWidget]. The song is kept in
 * the `widget` SharedPreferences file too, so a widget redrawn after the process died still shows it
 * (paused). Updates redraw every widget instance; artwork is decoded once per song, off the main thread.
 */
object WidgetData {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(WidgetState())
    val state: StateFlow<WidgetState> = _state.asStateFlow()

    @Volatile private var restored = false
    private var artworkJob: Job? = null

    /** Called by PlaybackService on every song, play state or position change worth showing. */
    fun update(context: Context, song: WidgetSong?, isPlaying: Boolean, positionMs: Long) {
        val app = context.applicationContext
        restored = true
        val previous = _state.value
        val artworkChanged = song?.artworkUri != previous.song?.artworkUri
        _state.update {
            it.copy(song = song, isPlaying = isPlaying, positionMs = positionMs, serviceRunning = true,
                    artwork = if (artworkChanged) null else it.artwork, seed = if (artworkChanged) null else it.seed)
        }
        scope.launch {
            if (song != previous.song) save(app, song)
            // The paused position, for a widget redrawn after the process died.
            if (!isPlaying) prefs(app).edit { putLong("position", positionMs) }
            if (artworkChanged) loadArtwork(app, song?.artworkUri) else redraw(app)
        }
    }

    /** Called when the playback service stops: the song stays, paused, and play has to start the service again. */
    fun stopped(context: Context, positionMs: Long) {
        val app = context.applicationContext
        _state.update { it.copy(isPlaying = false, serviceRunning = false, positionMs = positionMs) }
        scope.launch {
            prefs(app).edit { putLong("position", positionMs) }
            redraw(app)
        }
    }

    /** For a widget drawn without the service running: the last song, from storage, with its artwork. */
    internal suspend fun ensureRestored(context: Context) {
        if (restored) return
        restored = true
        val song = withContext(Dispatchers.IO) { read(context) } ?: return
        val position = withContext(Dispatchers.IO) { prefs(context).getLong("position", 0) }
        _state.update { it.copy(song = song, isPlaying = false, positionMs = position) }
        decode(context, song.artworkUri)
    }

    private fun loadArtwork(context: Context, uri: Uri?) {
        artworkJob?.cancel()
        artworkJob = scope.launch {
            redraw(context)
            if (uri != null) {
                decode(context, uri)
                redraw(context)
            }
        }
    }

    private suspend fun decode(context: Context, uri: Uri?) {
        uri ?: return
        val bitmap = loadBitmap(context, uri, size = ArtworkSizePx) ?: return
        val seed = withContext(Dispatchers.Default) {
            val palette = Palette.from(bitmap).generate()
            (palette.vibrantSwatch ?: palette.dominantSwatch)?.rgb?.let { Color(it) }
        }
        // Only if it's still the current song's artwork.
        _state.update { if (it.song?.artworkUri == uri) it.copy(artwork = bitmap, seed = seed) else it }
    }

    /** Redraws the widgets, if there are any (a no-op otherwise). */
    private suspend fun redraw(context: Context) {
        if (GlanceAppWidgetManager(context).getGlanceIds(NowPlayingWidget::class.java).isEmpty()) return
        NowPlayingWidget().updateAll(context)
    }

    private fun prefs(context: Context) = context.getSharedPreferences("widget", Context.MODE_PRIVATE)

    private fun save(context: Context, song: WidgetSong?) = prefs(context).edit {
        if (song == null) clear()
        else {
            putString("title", song.title)
            putString("artist", song.artist)
            putString("artwork", song.artworkUri?.toString())
            putLong("duration", song.durationMs)
        }
    }

    private fun read(context: Context): WidgetSong? {
        val p = prefs(context)
        val title = p.getString("title", null) ?: return null
        return WidgetSong(title, p.getString("artist", "").orEmpty(), p.getString("artwork", null)?.toUri(), p.getLong("duration", 0))
    }

    /**
     * Large enough to fill a big widget without looking soft, small enough for RemoteViews' bitmap
     * memory limit (several widgets may share it).
     */
    private const val ArtworkSizePx = 720
}
