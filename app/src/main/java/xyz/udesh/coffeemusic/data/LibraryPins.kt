package xyz.udesh.coffeemusic.data

import android.content.Context
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import xyz.udesh.coffeemusic.data.source.MusicSourceStore
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.model.Playlist
import xyz.udesh.coffeemusic.utils.PlaylistPlays
import xyz.udesh.coffeemusic.utils.ProcessLifecycleScope

/**
 * An album or playlist pinned to the top of the Library page. A snapshot of what its card needs, so
 * pins show at once (and offline); the Library page swaps in the live playlist where it has one.
 * [key] matches [RecentItem.key].
 */
@Serializable
sealed interface Pin {
    val key: String

    @Serializable @SerialName("album")
    data class OfAlbum(val id: Long, val title: String, val artist: String, val year: Int = 0,
                       val remoteId: String? = null, val coverArt: String? = null) : Pin {
        override val key: String get() = "album:${remoteId ?: id}"
        fun toAlbum() = Album(id, title, artist, year, 0, remoteId, coverArt)
    }

    @Serializable @SerialName("playlist")
    data class OfPlaylist(@SerialName("playlistType") val type: Int, val id: Long, val title: String, val remoteId: String? = null,
                          val readonly: Boolean = false, val coverArt: String? = null) : Pin {
        override val key: String get() = "playlist:${PlaylistPlays.key(toPlaylist())}"
        fun toPlaylist() = Playlist(type, id, title, remoteId, readonly, coverArt)
    }

    companion object {
        fun of(album: Album): Pin = OfAlbum(album.id, album.title, album.artist, album.year, album.remoteId, album.coverArt)
        fun of(playlist: Playlist): Pin =
                OfPlaylist(playlist.type, playlist.id, playlist.title, playlist.remoteId, playlist.readonly, playlist.coverArt)
    }
}

/**
 * The pinned albums and playlists of the current music source, most recently pinned first. Kept in
 * the `library_pins` SharedPreferences file, one JSON list per source (server Favorites and Downloads
 * have no server ID to tell them from the device's smart playlists). Leaving a server drops its pins.
 */
class LibraryPins(context: Context, private val sourceStore: MusicSourceStore) {
    private val prefs by lazy { context.getSharedPreferences("library_pins", Context.MODE_PRIVATE) }
    private val json = Json { ignoreUnknownKeys = true }

    private val _pins = MutableStateFlow<List<Pin>?>(null)
    /** Null until [load]ed. */
    val pins: StateFlow<List<Pin>?> = _pins.asStateFlow()

    private val prefsKey get() = if (sourceStore.isServer) KEY_SERVER else KEY_DEVICE

    init {
        ProcessLifecycleScope.launch(Dispatchers.IO) { load() }
    }

    /** Reads the current source's pins (disk access: call off the main thread). */
    @Synchronized
    fun load() {
        if (_pins.value != null) return
        _pins.value = decode(prefs.getString(prefsKey, null))
    }

    fun isPinned(key: String): Boolean = _pins.value.orEmpty().any { it.key == key }

    fun pin(pin: Pin) = save { list -> listOf(pin) + list.filter { it.key != pin.key } }

    fun unpin(key: String) = save { list -> list.filter { it.key != key } }

    /** Keeps a pin's snapshot current (a renamed playlist, an album's new cover), if it's pinned. */
    fun update(pin: Pin) {
        val list = _pins.value ?: return
        if (list.none { it.key == pin.key && it != pin }) return
        save { all -> all.map { if (it.key == pin.key) pin else it } }
    }

    /** Drops the server's pins (when signing out: another server's IDs would mean other things). */
    fun clearServer() {
        if (sourceStore.isServer) _pins.value = emptyList()
        ProcessLifecycleScope.launch(Dispatchers.IO) { prefs.edit { remove(KEY_SERVER) } }
    }

    private fun save(change: (List<Pin>) -> List<Pin>) {
        val key = prefsKey
        load() // Normally done already (at start); never save over pins not read yet.
        val updated = _pins.updateAndGet { change(it.orEmpty()) }
        val encoded = json.encodeToString(updated)
        ProcessLifecycleScope.launch(Dispatchers.IO) { prefs.edit { putString(key, encoded) } }
    }

    private fun decode(stored: String?): List<Pin> = stored?.let {
        try {
            json.decodeFromString<List<Pin>>(it)
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Couldn't read pins", e)
            null
        }
    }.orEmpty()

    private companion object {
        const val TAG = "LibraryPins"
        const val KEY_DEVICE = "device"
        const val KEY_SERVER = "server"
    }
}

/**
 * [pins] as Library cards. With the source's [playlists] (null while unknown), user playlists show
 * as they are now (renamed, new cover) and are left out once deleted; everything else shows as pinned.
 */
fun resolvePins(pins: List<Pin>, playlists: List<Playlist>?): List<RecentItem> {
    val live = playlists?.associateBy { "playlist:${PlaylistPlays.key(it)}" }
    return pins.mapNotNull { pin ->
        when (pin) {
            is Pin.OfAlbum -> RecentItem.OfAlbum(pin.toAlbum(), 0)
            is Pin.OfPlaylist -> {
                val current = live?.get(pin.key)
                when {
                    current != null -> RecentItem.OfPlaylist(current, 0)
                    live != null && pin.type == Playlist.USER -> null
                    else -> RecentItem.OfPlaylist(pin.toPlaylist(), 0)
                }
            }
        }
    }
}
