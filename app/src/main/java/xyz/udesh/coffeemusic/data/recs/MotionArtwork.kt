package xyz.udesh.coffeemusic.data.recs

import android.content.Context
import android.net.ConnectivityManager
import androidx.annotation.OptIn
import androidx.core.content.edit
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.DatabaseProvider
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import xyz.udesh.coffeemusic.model.Song
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** GET /albums/{album_id}/motion: an album's Apple Music motion artwork (its 3:4 `tall` video isn't used). */
@Serializable
data class AlbumMotion(
        @SerialName("album_id") val albumId: String,
        /** 1:1, in the cover's place. */
        val square: MotionVideo? = null,
)

/** GET /songs/{song_id}/motion: a song's own motion artwork, its Spotify Canvas. */
@Serializable
data class SongMotion(
        @SerialName("song_id") val songId: String,
        /** Portrait (about 9:16), to fill the player. */
        val tall: MotionVideo? = null,
)

/** A looping, silent video. */
@Serializable
data class MotionVideo(
        /** On the Coffee Recs server, with the sign-in parameters to add ([RecsApi] builds it from the configured address). */
        val url: String = "",
        val width: Int,
        val height: Int,
        val duration: Double = 0.0,
        val size: Long = 0,
        @SerialName("poster_url") val posterUrl: String? = null,
        @SerialName("bg_color") val bgColor: String? = null,
)

/** How the full player shows motion artwork. Stored by name in the `recs` prefs. */
enum class MotionMode(val label: String, val description: String) {
    NONE("None", "The album cover as a still image"),
    SQUARE("Square Only", "The album cover moves, without Canvas videos"),
    CANVAS("Canvas", "The song's own video fills the player, or the album cover moves if it has none");

    companion object {
        /** The mode saved as [name]; [CANVAS] when none is (or "TALL", which it replaced). */
        fun fromName(name: String?) = entries.find { it.name == name } ?: CANVAS
    }
}

/** A motion artwork video ready to play: [mediaItem] goes through [MotionArtwork.mediaSourceFactory]. */
data class MotionClip(val mediaItem: MediaItem, val width: Int, val height: Int)

/** A song's motion artwork that can play now: its own [canvas] and its album's [square] video (either may be missing). */
data class MotionClips(val canvas: MotionClip? = null, val square: MotionClip? = null)

/**
 * Motion artwork for the full player: Coffee Recs serves Spotify's Canvas loops for some library
 * songs, and Apple Music's looping square videos for some albums (server source only). Lookups are remembered for the session (misses too);
 * videos are cached on disk (LRU, [CACHE_BYTES]) under a token-free key, so a video
 * downloads once and plays from storage after that, also on mobile data with [wifiOnly].
 */
@OptIn(UnstableApi::class)
class MotionArtwork(private val context: Context, private val recs: CoffeeRecs, private val database: DatabaseProvider) {

    private val prefs = context.getSharedPreferences(CoffeeRecs.PREFS, Context.MODE_PRIVATE)
    private val _mode = MutableStateFlow(MotionMode.fromName(prefs.getString(KEY_MODE, null)))
    val mode: StateFlow<MotionMode> = _mode.asStateFlow()

    fun setMode(mode: MotionMode) {
        prefs.edit { putString(KEY_MODE, mode.name) }
        _mode.value = mode
    }

    private val _wifiOnly = MutableStateFlow(prefs.getBoolean(KEY_WIFI_ONLY, true))
    /** On a metered network, only videos already cached play. */
    val wifiOnly: StateFlow<Boolean> = _wifiOnly.asStateFlow()

    fun setWifiOnly(wifiOnly: Boolean) {
        prefs.edit { putBoolean(KEY_WIFI_ONLY, wifiOnly) }
        _wifiOnly.value = wifiOnly
    }

    /** Song or album (with the service's address and user) -> its video, or null for none. */
    private val lookups = ConcurrentHashMap<String, Lookup>()

    private class Lookup(val video: MotionVideo?)

    /** The last clip per lookup (and Wi-Fi setting), so a player opening on a known song shows it at once. */
    private val resolved = ConcurrentHashMap<String, Resolved>()

    private class Resolved(val clip: MotionClip?)

    /** One video to look up: [id] names it in the maps, [find] asks the service, [url] is its file, [cacheKey] its key in [cache]. */
    private class Source(val id: String, val find: suspend () -> MotionVideo?, val url: () -> HttpUrl, val cacheKey: (MotionVideo) -> String)

    private fun canvasSource(song: Song): Source? {
        val api = recs.api.value ?: return null
        val id = song.remoteId.takeIf { _mode.value == MotionMode.CANVAS }.inLibrary() ?: return null
        // The service may find another Canvas for the song later: the size keeps it from continuing the old file.
        return Source("${api.baseUrl}|${api.username}|song|$id", { api.songMotion(id)?.tall }, { api.canvasVideoUrl(id) }, { "canvas:$id:${it.size}" })
    }

    private fun squareSource(song: Song): Source? {
        val api = recs.api.value ?: return null
        val id = song.albumRemoteId.takeIf { _mode.value != MotionMode.NONE }.inLibrary() ?: return null
        return Source("${api.baseUrl}|${api.username}|album|$id", { api.motion(id)?.square }, { api.squareVideoUrl(id) }, { "motion:$id:square" })
    }

    /** Null for provider (Octo-Fiesta) songs and albums, which never have motion artwork. */
    private fun String?.inLibrary() = this?.takeUnless { it.startsWith("ext-") || it.startsWith("pl-") }

    private fun resolvedKey(source: Source) = "${source.id}|${_wifiOnly.value}"

    /**
     * What this session's lookups already know of [song]'s [clips], without waiting (a video not
     * looked up yet is null). Whether a video is cached may have changed since, which [clips] then corrects.
     */
    fun peek(song: Song): MotionClips {
        fun known(source: Source?) = source?.let { resolved[resolvedKey(it)]?.clip }
        return MotionClips(known(canvasSource(song)), known(squareSource(song)))
    }

    /** One instance per directory and process. */
    private val cache: Cache by lazy {
        SimpleCache(File(context.cacheDir, DIRECTORY), LeastRecentlyUsedCacheEvictor(CACHE_BYTES), database)
    }

    val mediaSourceFactory: MediaSource.Factory by lazy {
        DefaultMediaSourceFactory(CacheDataSource.Factory().setCache(cache)
                .setUpstreamDataSourceFactory(DefaultDataSource.Factory(context))
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR))
    }

    /**
     * [song]'s videos that can play now; none for [MotionMode.NONE], Coffee Recs not connected, a
     * device or provider song, or when it has none. With [wifiOnly] on a metered network, only cached
     * videos. Main-safe.
     */
    suspend fun clips(song: Song): MotionClips = coroutineScope {
        val canvas = async { canvasSource(song)?.let { clip(it) } }
        val square = async { squareSource(song)?.let { clip(it) } }
        MotionClips(canvas.await(), square.await())
    }

    private suspend fun clip(source: Source): MotionClip? {
        val key = resolvedKey(source)
        // A 404 (null) is remembered; errors are retried next time.
        val lookup = lookups[source.id] ?: try {
            Lookup(source.find()).also { lookups[source.id] = it }
        } catch (e: RecsException) {
            return null
        }
        val clip = lookup.video?.let { video ->
            val cacheKey = source.cacheKey(video)
            // Opens the cache (disk) here, off the main thread, before a player reads through it.
            val cached = withContext(Dispatchers.IO) { video.size > 0 && cache.isCached(cacheKey, 0, video.size) }
            if (!cached && _wifiOnly.value && isMetered()) null
            else MotionClip(MediaItem.Builder().setUri(source.url().toString()).setCustomCacheKey(cacheKey).build(), video.width, video.height)
        }
        resolved[key] = Resolved(clip)
        return clip
    }

    private fun isMetered(): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return true
        return cm.isActiveNetworkMetered
    }

    companion object {
        private const val KEY_MODE = "motion_artwork_style"
        private const val KEY_WIFI_ONLY = "motion_artwork_wifi_only"
        private const val DIRECTORY = "motion"
        private const val CACHE_BYTES = 300L * 1024 * 1024
    }
}
