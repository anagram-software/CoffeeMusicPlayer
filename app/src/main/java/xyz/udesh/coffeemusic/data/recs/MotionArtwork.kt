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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import xyz.udesh.coffeemusic.model.Song
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/** GET /albums/{album_id}/motion: an album's Apple Music motion artwork (looping, silent videos). */
@Serializable
data class AlbumMotion(
        @SerialName("album_id") val albumId: String,
        /** 1:1, in the cover's place. */
        val square: MotionVideo? = null,
        /** 3:4 portrait. */
        val tall: MotionVideo? = null,
)

@Serializable
data class MotionVideo(
        /** On the Coffee Recs server, with the sign-in parameters to add ([RecsApi.motionVideoUrl] builds it from the configured address). */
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
    SQUARE("Square", "The album cover moves"),
    TALL("Tall", "The video fills the player instead of the cover"),
}

/** A motion artwork video ready to play: [mediaItem] goes through [MotionArtwork.mediaSourceFactory]. */
data class MotionClip(val mediaItem: MediaItem, val width: Int, val height: Int)

/** An album's motion artwork videos that can play now (either may be missing). */
data class MotionClips(val square: MotionClip?, val tall: MotionClip?)

/**
 * Motion artwork for the full player: Coffee Recs serves Apple Music's looping album videos for
 * some library albums (server source only). Lookups are remembered for the session (misses too);
 * videos are cached on disk (LRU, [CACHE_BYTES]) under a token-free key, so an album's video
 * downloads once and plays from storage after that, also on mobile data with [wifiOnly].
 */
@OptIn(UnstableApi::class)
class MotionArtwork(private val context: Context, private val recs: CoffeeRecs, private val database: DatabaseProvider) {

    private val prefs = context.getSharedPreferences(CoffeeRecs.PREFS, Context.MODE_PRIVATE)
    private val _mode = MutableStateFlow(prefs.getString(KEY_MODE, null)?.let { runCatching { MotionMode.valueOf(it) }.getOrNull() } ?: MotionMode.SQUARE)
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

    /** Album ID (with the service's address and user) -> its motion artwork, or null for none. */
    private val lookups = ConcurrentHashMap<String, Lookup>()

    private class Lookup(val value: AlbumMotion?)

    /** The last [clips] result per album (and Wi-Fi setting), so a player opening on a known album lays out at once. */
    private val resolved = ConcurrentHashMap<String, Resolved>()

    /** A finished [clips] result; [clips] null for none. */
    class Resolved(val clips: MotionClips?)

    private fun resolvedKey(song: Song): String? {
        val api = recs.api.value ?: return null
        return "${api.baseUrl}|${api.username}|${song.albumRemoteId}|${_wifiOnly.value}"
    }

    /**
     * [song]'s last [clips] result if it has been looked up this session (null if not yet), without
     * waiting: whether a video is cached may have changed since, which [clips] then corrects.
     */
    fun peek(song: Song): Resolved? {
        if (_mode.value == MotionMode.NONE || motionAlbumId(song) == null) return Resolved(null)
        return resolvedKey(song)?.let { resolved[it] } ?: Resolved(null).takeIf { recs.api.value == null }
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
     * [song]'s album videos that can play now, or null: [MotionMode.NONE], Coffee Recs not
     * connected, a device or provider song, or no video. With [wifiOnly] on a metered network, only
     * cached videos. Main-safe.
     */
    suspend fun clips(song: Song): MotionClips? {
        if (_mode.value == MotionMode.NONE) return null
        val result = lookUp(song)
        resolvedKey(song)?.let { resolved[it] = Resolved(result) }
        return result
    }

    private suspend fun lookUp(song: Song): MotionClips? {
        val albumId = motionAlbumId(song) ?: return null
        val api = recs.api.value ?: return null
        val key = "${api.baseUrl}|${api.username}|$albumId"
        // A 404 (null) is remembered; errors are retried next time.
        val motion = if (lookups.containsKey(key)) lookups[key]?.value else try {
            api.motion(albumId).also { lookups[key] = Lookup(it) }
        } catch (e: RecsException) {
            return null
        }
        motion ?: return null
        val metered = _wifiOnly.value && isMetered()
        // Opens the cache (disk) here, off the main thread, before a player reads through it.
        suspend fun clip(variant: String, video: MotionVideo?): MotionClip? {
            video ?: return null
            val cacheKey = "motion:${motion.albumId}:$variant"
            if (metered && !withContext(Dispatchers.IO) { video.size > 0 && cache.isCached(cacheKey, 0, video.size) }) return null
            val item = MediaItem.Builder().setUri(api.motionVideoUrl(motion.albumId, variant).toString()).setCustomCacheKey(cacheKey).build()
            return MotionClip(item, video.width, video.height)
        }
        withContext(Dispatchers.IO) { cache }
        return MotionClips(clip("square", motion.square), clip("tall", motion.tall)).takeIf { it.square != null || it.tall != null }
    }

    /** The server album to ask about; null for device songs and provider (Octo-Fiesta) albums, which never have one. */
    private fun motionAlbumId(song: Song) = song.albumRemoteId?.takeUnless { it.startsWith("ext-") || it.startsWith("pl-") }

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
