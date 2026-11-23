package com.udeshcoffee.android.playback

import android.os.Bundle
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaConstants
import com.udeshcoffee.android.data.MediaRepository
import com.udeshcoffee.android.data.source.MusicSourceStore
import com.udeshcoffee.android.data.subsonic.ServerAlbumSort
import com.udeshcoffee.android.data.subsonic.SubsonicException
import com.udeshcoffee.android.data.subsonic.SubsonicRepository
import com.udeshcoffee.android.data.media.songsToAlbums
import com.udeshcoffee.android.data.media.songsToArtists
import com.udeshcoffee.android.model.Album
import com.udeshcoffee.android.model.Artist
import com.udeshcoffee.android.model.Playlist
import com.udeshcoffee.android.model.Song
import kotlinx.coroutines.flow.first
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * Browse tree for media browsers such as Android Auto, for the current music source:
 * - device: root → Songs | Albums | Artists | Playlists → songs
 * - server: root → Random mix | Albums | Artists | Playlists → songs
 * Albums is a grid: the newest few under "Recently added", then all albums A–Z.
 * Search finds albums, artists and songs. Server failures give empty lists rather than errors.
 *
 * Songs in a list have a queue media ID ([QueueIds]) naming the list too, so picking one in the car
 * plays the whole list from that song ([queue]) rather than the song alone.
 */
@OptIn(UnstableApi::class)
class LibraryBrowser(
        private val mediaRepository: MediaRepository,
        private val subsonic: SubsonicRepository,
        private val sourceStore: MusicSourceStore
) {

    val root: MediaItem = browsable(ROOT, "Coffee Player", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)

    /** Default list styles for media browsers, sent with the root. (Media3 adds search support itself.) */
    val rootExtras: Bundle = Bundle().apply {
        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
        putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_PLAYABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_LIST_ITEM)
    }

    /** False until the user picks a source in the app (or while the server is signed out). */
    val isConfigured: Boolean get() = sourceStore.isConfigured

    /** The last few song lists, so a queue starts from the list the user saw (a random mix differs on each load). */
    private val recentLists = lru<List<MediaItem>>(8)

    /** Album and artist lists, kept a few minutes: on a server they're many requests, and the car reloads on back. */
    private val folders = lru<Pair<Long, List<MediaItem>>>(4)

    suspend fun children(parentId: String): List<MediaItem> {
        songsOf(parentId)?.let { songs ->
            recentLists[cacheKey(parentId)] = songs
            return songs.map { it.inQueue(parentId) }
        }
        if (parentId == ROOT) return rootFolders()
        folders[cacheKey(parentId)]?.let { (at, items) -> if (System.currentTimeMillis() - at < FOLDER_TTL_MS) return items }
        val items = if (sourceStore.isServer) server { serverFolders(parentId) }.orEmpty() else deviceFolders(parentId)
        if (items.isNotEmpty()) folders[cacheKey(parentId)] = System.currentTimeMillis() to items
        return items
    }

    /**
     * The queue for a song picked from a list ([QueueIds]): the whole list, starting at that song.
     * Null for other media IDs.
     */
    suspend fun queue(mediaId: String): Pair<List<MediaItem>, Int>? {
        val (parentId, songId) = QueueIds.decode(mediaId) ?: return null
        val list = recentLists[cacheKey(parentId)] ?: songsOf(parentId).orEmpty()
        val index = list.indexOfFirst { it.mediaId == songId }
        if (index >= 0) return list to index
        return song(songId)?.let { listOf(it) to 0 }
    }

    /** The songs of a song list (an album, artist, playlist or "all songs"), or null if [parentId] isn't one. */
    private suspend fun songsOf(parentId: String): List<MediaItem>? =
            if (sourceStore.isServer) serverSongsOf(parentId)?.let { load -> server { load() }.orEmpty() }
            else deviceSongsOf(parentId)?.let { load -> load() }

    private fun rootFolders(): List<MediaItem> = listOf(
            browsable(SONGS, if (sourceStore.isServer) "Random mix" else "Songs", MediaMetadata.MEDIA_TYPE_FOLDER_MIXED),
            browsable(ALBUMS, "Albums", MediaMetadata.MEDIA_TYPE_FOLDER_ALBUMS) { gridChildren() },
            browsable(ARTISTS, "Artists", MediaMetadata.MEDIA_TYPE_FOLDER_ARTISTS),
            browsable(PLAYLISTS, "Playlists", MediaMetadata.MEDIA_TYPE_FOLDER_PLAYLISTS))

    private suspend fun deviceFolders(parentId: String): List<MediaItem> = when (parentId) {
        ALBUMS -> {
            val songs = mediaRepository.loadSongs()
            val albums = songsToAlbums(songs)
            val addedAt = songs.groupBy { it.albumId }.mapValues { (_, list) -> list.maxOf { it.dateAdded } }
            val newest = albums.sortedByDescending { addedAt[it.id] ?: 0 }.take(RECENT_ALBUMS)
            newest.map { deviceAlbum(it, GROUP_RECENT, RECENT_SUFFIX) } +
                    albums.sortedBy { it.title.lowercase() }.map { deviceAlbum(it, GROUP_ALL) }
        }
        ARTISTS -> mediaRepository.loadArtists().sortedBy { it.name.lowercase() }.map { deviceArtist(it) }
        PLAYLISTS -> mediaRepository.observePlaylists().first().map { playlist ->
            browsable("$PLAYLIST_PREFIX${playlist.type}:${playlist.id}", playlist.title, MediaMetadata.MEDIA_TYPE_PLAYLIST)
        }
        else -> emptyList()
    }

    private fun deviceSongsOf(parentId: String): (suspend () -> List<MediaItem>)? = when {
        parentId == SONGS -> { -> mediaRepository.loadSongs().map { it.toMediaItem() } }
        parentId.startsWith(ALBUM_PREFIX) -> { ->
            mediaRepository.loadAlbumSongs(idOf(parentId, ALBUM_PREFIX).toLong()).map { it.toMediaItem() }
        }
        parentId.startsWith(ARTIST_PREFIX) -> { ->
            mediaRepository.loadArtistSongs(idOf(parentId, ARTIST_PREFIX).toLong()).map { it.toMediaItem() }
        }
        parentId.startsWith(PLAYLIST_PREFIX) -> { ->
            val (type, id) = parentId.removePrefix(PLAYLIST_PREFIX).split(":").map { it.toLong() }
            mediaRepository.loadPlaylistSongs(id, type.toInt()).map { it.toMediaItem() }
        }
        else -> null
    }

    // Server IDs are Subsonic IDs (strings), so they get their own prefixes.
    private suspend fun serverFolders(parentId: String): List<MediaItem> = when (parentId) {
        ALBUMS -> {
            val newest = subsonic.albums(ServerAlbumSort.NEWEST, offset = 0, count = RECENT_ALBUMS)
            newest.map { serverAlbum(it, GROUP_RECENT, RECENT_SUFFIX) } + allServerAlbums().map { serverAlbum(it, GROUP_ALL) }
        }
        ARTISTS -> subsonic.artists().map { serverArtist(it) }
        // Favorites (the server's starred songs) first, as in the app's Playlists.
        PLAYLISTS -> listOf(browsable(SERVER_FAVORITES, Playlist(Playlist.FAVORITES).title, MediaMetadata.MEDIA_TYPE_PLAYLIST)) + subsonic.playlists().map { playlist ->
            browsable("$SERVER_PLAYLIST_PREFIX${playlist.remoteId}", playlist.title, MediaMetadata.MEDIA_TYPE_PLAYLIST) {
                setArtworkUri(ArtworkProvider.coverUri(playlist.coverArt))
            }
        }
        else -> emptyList()
    }

    /** Every album on the server, A–Z (getAlbumList2 pages of 500, up to [MAX_SERVER_ALBUMS]). */
    private suspend fun allServerAlbums(): List<Album> {
        val all = mutableListOf<Album>()
        while (all.size < MAX_SERVER_ALBUMS) {
            val page = subsonic.albums(ServerAlbumSort.NAME, offset = all.size, count = SERVER_ALBUM_PAGE)
            all += page
            if (page.size < SERVER_ALBUM_PAGE) break
        }
        return all.distinctBy { it.remoteId }
    }

    private fun serverSongsOf(parentId: String): (suspend () -> List<MediaItem>)? = when {
        parentId == SONGS -> { -> subsonic.randomSongs(100).map { it.toMediaItem() } }
        parentId == SERVER_FAVORITES -> { -> subsonic.loadStarred().map { it.toMediaItem() } }
        parentId.startsWith(SERVER_ALBUM_PREFIX) -> { ->
            subsonic.albumSongs(idOf(parentId, SERVER_ALBUM_PREFIX)).map { it.toMediaItem() }
        }
        parentId.startsWith(SERVER_ARTIST_PREFIX) -> { ->
            subsonic.artistSongs(idOf(parentId, SERVER_ARTIST_PREFIX)).map { it.toMediaItem() }
        }
        parentId.startsWith(SERVER_PLAYLIST_PREFIX) -> { ->
            subsonic.playlistSongs(parentId.removePrefix(SERVER_PLAYLIST_PREFIX)).map { it.toMediaItem() }
        }
        else -> null
    }

    private fun deviceAlbum(album: Album, group: String?, suffix: String = ""): MediaItem =
            browsable("$ALBUM_PREFIX${album.id}$suffix", album.title, MediaMetadata.MEDIA_TYPE_ALBUM, album.artist) {
                setArtworkUri(ArtworkProvider.albumUri(album.id))
                group?.let { groupTitle(it) }
            }

    private fun deviceArtist(artist: Artist, group: String? = null): MediaItem =
            browsable("$ARTIST_PREFIX${artist.id}", artist.name, MediaMetadata.MEDIA_TYPE_ARTIST) { group?.let { groupTitle(it) } }

    private fun serverAlbum(album: Album, group: String?, suffix: String = ""): MediaItem =
            browsable("$SERVER_ALBUM_PREFIX${album.remoteId}$suffix", album.title, MediaMetadata.MEDIA_TYPE_ALBUM, album.artist) {
                setArtworkUri(ArtworkProvider.coverUri(album.coverArt ?: album.remoteId))
                group?.let { groupTitle(it) }
            }

    private fun serverArtist(artist: Artist, group: String? = null): MediaItem =
            browsable("$SERVER_ARTIST_PREFIX${artist.remoteId}", artist.name, MediaMetadata.MEDIA_TYPE_ARTIST) {
                setArtworkUri(ArtworkProvider.coverUri(artist.coverArt))
                group?.let { groupTitle(it) }
            }

    /** This song as listed in [parentId]: same item, with a queue media ID. */
    private fun MediaItem.inQueue(parentId: String, group: String? = null): MediaItem {
        val item = buildUpon().setMediaId(QueueIds.encode(parentId, mediaId))
        if (group != null) {
            val extras = Bundle(mediaMetadata.extras ?: Bundle.EMPTY).apply { putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, group) }
            item.setMediaMetadata(mediaMetadata.buildUpon().setExtras(extras).build())
        }
        return item.build()
    }

    /** Shows a folder's children (albums) as a grid. */
    private fun MediaMetadata.Builder.gridChildren() {
        setExtras(Bundle().apply {
            putInt(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_BROWSABLE, MediaConstants.EXTRAS_VALUE_CONTENT_STYLE_GRID_ITEM)
        })
    }

    /** Puts an item under a heading; consecutive items with the same title form a group. */
    private fun MediaMetadata.Builder.groupTitle(title: String) {
        setExtras(Bundle().apply { putString(MediaConstants.EXTRAS_KEY_CONTENT_STYLE_GROUP_TITLE, title) })
    }

    /**
     * In-car search results: albums, artists, then songs, under headings. Picking a song plays the
     * found songs from there. The songs are kept with the recent lists, so the browser's two calls
     * (count, then results) search once.
     */
    suspend fun searchResults(query: String): List<MediaItem> {
        val q = query.trim()
        val parentId = SEARCH_PREFIX + q
        val found = searches[cacheKey(parentId)] ?: find(q).also { searches[cacheKey(parentId)] = it }
        recentLists[cacheKey(parentId)] = found.songs
        val albums = found.albums.map { if (it.isRemote) serverAlbum(it, GROUP_ALBUMS) else deviceAlbum(it, GROUP_ALBUMS) }
        val artists = found.artists.map { if (it.isRemote) serverArtist(it, GROUP_ARTISTS) else deviceArtist(it, GROUP_ARTISTS) }
        return albums + artists + found.songs.map { it.inQueue(parentId, GROUP_SONGS) }
    }

    /** Cache keys include the source: this service can outlive a switch between device and server. */
    private fun cacheKey(parentId: String) = "${sourceStore.current}/$parentId"

    private class Found(val songs: List<MediaItem>, val albums: List<Album>, val artists: List<Artist>)

    private val searches = lru<Found>(2)

    private suspend fun find(q: String): Found {
        if (q.isEmpty()) return Found(search(q), emptyList(), emptyList())
        if (sourceStore.isServer) {
            val r = server { subsonic.search(q) } ?: return Found(emptyList(), emptyList(), emptyList())
            return Found(r.songs.map { it.toMediaItem() }, r.albums.take(SEARCH_COLLECTIONS), r.artists.take(SEARCH_COLLECTIONS))
        }
        val songs = mediaRepository.loadSongs()
        val albums = songsToAlbums(songs).filter { it.title.contains(q, true) || it.artist.contains(q, true) }
        val artists = songsToArtists(songs).filter { it.name.contains(q, true) }
        return Found(matchingSongs(songs, q).map { it.toMediaItem() }, albums.take(SEARCH_COLLECTIONS), artists.take(SEARCH_COLLECTIONS))
    }

    /**
     * Songs matching a voice/search query ("play X"), title matches first, then artist and album.
     * An empty query means "play something": the whole library shuffled (a random mix on a server).
     */
    suspend fun search(query: String): List<MediaItem> {
        val q = query.trim()
        if (sourceStore.isServer) {
            val songs = server { if (q.isEmpty()) subsonic.randomSongs() else subsonic.search(q).songs }.orEmpty()
            return songs.map { it.toMediaItem() }
        }
        val songs = mediaRepository.loadSongs()
        if (q.isEmpty()) return songs.shuffled().map { it.toMediaItem() }
        return matchingSongs(songs, q).map { it.toMediaItem() }
    }

    private fun matchingSongs(songs: List<Song>, q: String): List<Song> {
        val byTitle = songs.filter { it.title.contains(q, ignoreCase = true) }
        val byArtist = songs.filter { it.artistName.contains(q, ignoreCase = true) && it !in byTitle }
        val byAlbum = songs.filter { it.albumName.contains(q, ignoreCase = true) && it !in byTitle && it !in byArtist }
        return byTitle + byArtist + byAlbum
    }

    /** A playable item by media ID (a MediaStore song ID, a server song's media ID, or a queue ID), or null. */
    suspend fun song(mediaId: String): MediaItem? {
        QueueIds.decode(mediaId)?.let { (_, songId) -> return song(songId) }
        if (mediaId.startsWith(SUBSONIC_MEDIA_PREFIX)) {
            if (!sourceStore.isServer) return null
            return subsonic.song(mediaId.removePrefix(SUBSONIC_MEDIA_PREFIX))?.toMediaItem()
        }
        if (sourceStore.isServer) return null
        val id = mediaId.toLongOrNull() ?: return null
        return mediaRepository.loadSongs().firstOrNull { it.id == id }?.toMediaItem()
    }

    private suspend fun <T> server(block: suspend () -> T): T? = try {
        block()
    } catch (e: SubsonicException) {
        Log.w(TAG, "Music server request failed", e)
        null
    }

    private fun browsable(id: String, title: String, type: Int, subtitle: String? = null,
                          extra: MediaMetadata.Builder.() -> Unit = {}): MediaItem =
            MediaItem.Builder()
                    .setMediaId(id)
                    .setMediaMetadata(MediaMetadata.Builder()
                            .setTitle(title)
                            .setSubtitle(subtitle)
                            .setIsBrowsable(true)
                            .setIsPlayable(false)
                            .setMediaType(type)
                            .apply(extra)
                            .build())
                    .build()

    companion object {
        const val ROOT = "root"
        private const val TAG = "LibraryBrowser"
        private const val SONGS = "songs"
        private const val ALBUMS = "albums"
        private const val ARTISTS = "artists"
        private const val PLAYLISTS = "playlists"
        private const val ALBUM_PREFIX = "album:"
        private const val ARTIST_PREFIX = "artist:"
        private const val PLAYLIST_PREFIX = "playlist:"
        private const val SERVER_ALBUM_PREFIX = "server-album:"
        private const val SERVER_ARTIST_PREFIX = "server-artist:"
        private const val SERVER_PLAYLIST_PREFIX = "server-playlist:"
        private const val SERVER_FAVORITES = "server-favorites"
        private const val SEARCH_PREFIX = "search:"

        /** Marks the "Recently added" copy of an album, so it has its own media ID; ignored when opened. */
        private const val RECENT_SUFFIX = "#new"
        private const val GROUP_RECENT = "Recently added"
        private const val GROUP_ALL = "All albums"
        private const val GROUP_ALBUMS = "Albums"
        private const val GROUP_ARTISTS = "Artists"
        private const val GROUP_SONGS = "Songs"
        private const val RECENT_ALBUMS = 12
        private const val SEARCH_COLLECTIONS = 10
        private const val SERVER_ALBUM_PAGE = 500
        private const val MAX_SERVER_ALBUMS = 5000
        private const val FOLDER_TTL_MS = 5 * 60_000L

        /** The ID in an album/artist media ID, without its prefix or [RECENT_SUFFIX]. */
        private fun idOf(mediaId: String, prefix: String) = mediaId.removePrefix(prefix).removeSuffix(RECENT_SUFFIX)

        private fun <V> lru(max: Int) = object : LinkedHashMap<String, V>(max, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, V>?) = size > max
        }
    }
}

/**
 * Media IDs of songs listed in a browse folder: `queue/<parent ID>/<song media ID>`, both URL-encoded.
 * The song's own media ID is what goes in the queue.
 */
object QueueIds {
    private const val PREFIX = "queue/"

    fun encode(parentId: String, songMediaId: String): String = PREFIX + enc(parentId) + "/" + enc(songMediaId)

    /** The parent ID and song media ID, or null if [mediaId] isn't a queue ID. */
    fun decode(mediaId: String): Pair<String, String>? {
        if (!mediaId.startsWith(PREFIX)) return null
        val parts = mediaId.removePrefix(PREFIX).split("/")
        if (parts.size != 2) return null
        return dec(parts[0]) to dec(parts[1])
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
    private fun dec(s: String) = URLDecoder.decode(s, "UTF-8")
}
