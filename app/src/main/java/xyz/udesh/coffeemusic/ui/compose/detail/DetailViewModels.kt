@file:OptIn(ExperimentalCoroutinesApi::class)

package xyz.udesh.coffeemusic.ui.compose.detail

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import xyz.udesh.coffeemusic.data.DataRepository
import xyz.udesh.coffeemusic.data.MediaRepository
import xyz.udesh.coffeemusic.data.download.DownloadRepository
import xyz.udesh.coffeemusic.data.media.songsToAlbums
import xyz.udesh.coffeemusic.data.media.songsToArtists
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.model.Artist
import xyz.udesh.coffeemusic.model.Playlist
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.ui.compose.components.SortSettings
import xyz.udesh.coffeemusic.ui.compose.components.Refresher
import xyz.udesh.coffeemusic.ui.compose.components.sortedAlbums
import xyz.udesh.coffeemusic.ui.compose.components.sortedSongs
import xyz.udesh.coffeemusic.ui.compose.components.sortedPlaylists
import xyz.udesh.coffeemusic.utils.PlaylistPlays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.filterNotNull
import xyz.udesh.coffeemusic.utils.deleteArtistArt
import xyz.udesh.coffeemusic.utils.saveArtistImage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import xyz.udesh.coffeemusic.data.source.MusicSource
import xyz.udesh.coffeemusic.data.source.MusicSourceStore
import kotlinx.coroutines.flow.transformLatest
import xyz.udesh.coffeemusic.data.subsonic.AlbumTracks
import xyz.udesh.coffeemusic.data.subsonic.ArtistReleases
import xyz.udesh.coffeemusic.data.subsonic.ServerAlbumDetails
import xyz.udesh.coffeemusic.data.subsonic.ServerArtistDetails
import xyz.udesh.coffeemusic.data.subsonic.SubsonicException
import xyz.udesh.coffeemusic.data.subsonic.groupReleases
import xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository

private fun <T> Flow<T>.stateIn(vm: ViewModel, initial: T): StateFlow<T> =
        stateIn(vm.viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

/**
 * Loads [load] from the music server, emitting null first (loading) unless [refresher] is refreshing,
 * which keeps the old content until the new arrives. Failures land in [error]; bumping [reload] tries again.
 */
private fun <T> serverFlow(reload: StateFlow<Int>, error: MutableStateFlow<String?>, refresher: Refresher, load: suspend () -> T): Flow<T?> =
        reload.flatMapLatest {
            flow {
                if (!refresher.isRefreshing) emit(null)
                error.value = null
                emit(try { refresher.track(load) } catch (e: SubsonicException) { error.value = e.message ?: "Couldn't reach the server"; null })
            }
        }

/** Shared by detail screens that can show music server content: an error message, a retry and pull to refresh. */
abstract class SourceAwareViewModel : ViewModel() {
    protected val reload = MutableStateFlow(0)
    protected val _error = MutableStateFlow<String?>(null)
    /** The music server request failed (shown with a retry button). */
    val error: StateFlow<String?> = _error.asStateFlow()
    fun retry() { reload.value++ }

    protected val refresher = Refresher(viewModelScope)
    /** A pull to refresh is running. */
    val refreshing: StateFlow<Boolean> = refresher.refreshing

    /** Fetches everything from the server again (pull to refresh), keeping the page as it is meanwhile. */
    open fun refresh() = refresher.refresh { reload.value++ }

    protected fun <T> server(load: suspend () -> T): Flow<T?> = serverFlow(reload, _error, refresher, load)
}

class AlbumDetailViewModel(albumId: Long, private val remoteId: String?, mediaRepository: MediaRepository, private val subsonic: SubsonicRepository) : SourceAwareViewModel() {
    // Shared: the flows below would otherwise each fetch the album.
    private val details: StateFlow<ServerAlbumDetails?> =
            (if (remoteId != null) server { subsonic.albumDetails(remoteId) }
            else mediaRepository.observeAlbumSongs(albumId).map { ServerAlbumDetails(AlbumTracks(it, emptyList()), genre = null, year = 0) })
                    .stateIn(this, null)

    private val tracks: Flow<AlbumTracks?> = details.map { it?.tracks }

    /** The server's current cover art ID for the album (null until loaded, and for device albums). */
    val coverArt: StateFlow<String?> = details.map { it?.coverArt }.stateIn(this, null)

    /** The server's genre for the album (header pill); null for device albums. */
    val genre: StateFlow<String?> = details.map { it?.genre }.stateIn(this, null)

    /** The album's library songs (all of a streaming-provider album's), sorted. */
    val songs: StateFlow<List<Song>?> =
            combine(tracks, SortSettings.albumSongs.state) { t, sort -> t?.playable?.sortedSongs(sort) }.stateIn(this, null)

    /** Tracks Octo-Fiesta adds from the streaming provider that the library copy lacks, in album order. */
    val providerSongs: StateFlow<List<Song>> =
            tracks.map { t -> t?.takeIf { it.library.isNotEmpty() }?.provider?.sortedBy { it.track }.orEmpty() }.stateIn(this, emptyList())

    /** The album is starred on the server (the header's heart; server albums only). */
    val starred: StateFlow<Boolean> = subsonic.starredAlbumIds.map { remoteId != null && remoteId in it }.stateIn(this, false)

    fun toggleStar() {
        val id = remoteId ?: return
        viewModelScope.launch { try { subsonic.setAlbumStarred(id, !starred.value) } catch (_: SubsonicException) {} }
    }

    /** Every streaming-provider track of the album (all of a provider album's): what "Add to library" downloads. */
    val missingSongs: StateFlow<List<Song>> = tracks.map { it?.provider.orEmpty() }.stateIn(this, emptyList())

    /** "Add to library" was requested for this album this session. */
    val addedToLibrary: StateFlow<Boolean> =
            subsonic.addedAlbums.map { remoteId != null && remoteId in it }.stateIn(this, false)
}

class ArtistDetailViewModel(
        private val artistId: Long,
        private val artistName: String,
        private val remoteId: String?,
        mediaRepository: MediaRepository,
        private val subsonic: SubsonicRepository
) : SourceAwareViewModel() {
    val isRemote = remoteId != null

    /**
     * Device artists: all their songs. Server artists: their top songs, as loading every album's
     * songs would cost a request per album (and, behind Octo-Fiesta, a provider search each).
     */
    private val songSource: Flow<List<Song>?> =
            if (remoteId != null) server {
                // Optional (servers without Last.fm have none): a failure here shouldn't fail the page.
                try { subsonic.topSongs(remoteId, artistName) } catch (_: SubsonicException) { emptyList() }
            } else mediaRepository.observeArtistSongs(artistId)

    val songs: StateFlow<List<Song>?> =
            (if (remoteId != null) songSource
            else combine(songSource, SortSettings.artistSongs.state) { s, sort -> s?.sortedSongs(sort) }).stateIn(this, null)

    /** Device artists' albums (server artists have [releases]). */
    val albums: StateFlow<List<Album>> =
            (if (remoteId != null) flowOf(emptyList())
            else combine(mediaRepository.observeArtistAlbums(artistName), SortSettings.artistAlbums.state) { a, sort -> a.sortedAlbums(sort) })
                    .stateIn(this, emptyList())

    /** The artist is starred on the server (the header's heart; server artists only). */
    val starred: StateFlow<Boolean> = subsonic.starredArtistIds.map { remoteId != null && remoteId in it }.stateIn(this, false)

    fun toggleStar() {
        val id = remoteId ?: return
        viewModelScope.launch { try { subsonic.setArtistStarred(id, !starred.value) } catch (_: SubsonicException) {} }
    }

    /** Server artists' releases: the library's by kind, then the streaming provider's. Null until loaded or for device artists. */
    private val serverDetails: StateFlow<ServerArtistDetails?> =
            (if (remoteId == null) flowOf(null) else server { subsonic.artistDetails(remoteId) }).stateIn(this, null)

    val releases: StateFlow<ArtistReleases?> =
            combine(serverDetails, SortSettings.artistAlbums.state) { d, sort ->
                d?.let { groupReleases(it.albums, artistName) { group -> group.sortedAlbums(sort) } }
            }.stateIn(this, null)

    /** The server's current cover art ID for the artist (null until loaded, and for device artists). */
    val coverArt: StateFlow<String?> = serverDetails.map { it?.coverArt }.stateIn(this, null)

    private val _similar = MutableStateFlow<List<Artist>>(emptyList())
    /** Similar artists in the server's library (from Last.fm through the server). */
    val similar: StateFlow<List<Artist>> = _similar.asStateFlow()

    private val _bio = MutableStateFlow<Pair<String, List<String>>?>(null)
    /** Bio (may contain links): from the server, for server artists. Null until loaded, when unavailable, and for device artists. */
    val bio: StateFlow<Pair<String, List<String>>?> = _bio.asStateFlow()

    /** Bumped when the artist image changes so the UI reloads it. */
    val imageVersion = MutableStateFlow(0)

    init {
        // Again on pull to refresh (the old bio and similar artists stay until then).
        if (remoteId != null) viewModelScope.launch {
            reload.collectLatest {
                val info = runCatching { refresher.track { subsonic.artistInfo(remoteId) } }.getOrNull()
                _similar.value = info?.similarArtists.orEmpty()
                _bio.value = info?.biography?.let { it to emptyList() }
            }
        }
    }

    fun setImage(context: Context, uri: Uri) = viewModelScope.launch {
        saveArtistImage(context, artistId, uri)
        imageVersion.value++
    }

    fun removeImage() {
        deleteArtistArt(artistId)
        imageVersion.value++
    }
}

class GenreDetailViewModel(genreId: Long, name: String, remote: Boolean, mediaRepository: MediaRepository, subsonic: SubsonicRepository) : SourceAwareViewModel() {
    private val songSource: Flow<List<Song>?> =
            if (remote) server { subsonic.genreSongs(name, count = 500) } else mediaRepository.observeGenreSongs(genreId)

    val songs: StateFlow<List<Song>?> =
            combine(songSource, SortSettings.genreSongs.state) { s, sort -> s?.sortedSongs(sort) }.stateIn(this, null)

    private val albumSource: Flow<List<Album>> =
            if (remote) server { subsonic.genreAlbums(name) }.map { it.orEmpty() } else mediaRepository.observeGenreAlbums(genreId)

    val albums: StateFlow<List<Album>> =
            combine(albumSource, SortSettings.genreAlbums.state) { a, sort -> a.sortedAlbums(sort) }.stateIn(this, emptyList())
}

class PlaylistDetailViewModel(
        val playlistId: Long,
        val type: Int,
        private val remoteId: String?,
        private val mediaRepository: MediaRepository,
        private val subsonic: SubsonicRepository,
        downloads: DownloadRepository,
        sourceStore: MusicSourceStore
) : SourceAwareViewModel() {

    /** Server playlists reload after edits. Their entries carry their position as [Song.playlistSongId]. */
    private val remoteSongs = MutableStateFlow<List<Song>?>(null)

    /**
     * Playlists keep their own order; Downloads (stored on the device, so it works offline) is newest
     * first; Favorites (the app's on the device, stars on a server) follows its sort setting.
     */
    val songs: StateFlow<List<Song>?> = when {
        type == Playlist.FAVORITES -> combine(favorites(sourceStore.isServer), SortSettings.favoriteSongs.state) { songs, sort -> songs.sortedSongs(sort) }
        type == Playlist.DOWNLOADS -> downloads.downloadedSongs
        remoteId != null -> remoteSongs
        else -> mediaRepository.observePlaylistSongs(playlistId, type)
    }.stateIn(this, null)

    private fun favorites(isServer: Boolean): Flow<List<Song>> = if (isServer) {
        // Reload when stars change elsewhere (e.g. from the player).
        combine(reload, subsonic.starredIds.map { it.size }.distinctUntilChanged()) { _, _ -> }.mapLatest {
            _error.value = null
            try { refresher.track { subsonic.loadStarred() } } catch (e: SubsonicException) { _error.value = e.message; emptyList() }
        }.distinctUntilChanged()
    } else mediaRepository.observeFavorites()

    init {
        if (remoteId != null) viewModelScope.launch {
            combine(subsonic.playlistsVersion, reload) { a, b -> a to b }.collectLatest {
                _error.value = null
                try {
                    remoteSongs.value = refresher.track { subsonic.playlistSongs(remoteId) }.onEachIndexed { i, song -> song.playlistSongId = i.toLong() }
                } catch (e: SubsonicException) {
                    _error.value = e.message
                }
            }
        }
    }

    fun move(from: Int, to: Int) = viewModelScope.launch {
        if (remoteId == null) {
            mediaRepository.movePlaylistItem(playlistId, from, to)
            return@launch
        }
        // Subsonic can only replace the whole list: reorder locally, then send it.
        val list = remoteSongs.value?.toMutableList() ?: return@launch
        list.add(to, list.removeAt(from))
        remoteSongs.value = list.onEachIndexed { i, song -> song.playlistSongId = i.toLong() }
        try {
            subsonic.setPlaylistSongs(remoteId, list.mapNotNull { it.remoteId })
        } catch (e: SubsonicException) {
            _error.value = e.message
            reload.value++
        }
    }
}

/** Add or remove library songs to/from a user playlist. */
class PlaylistAddSongsViewModel(private val playlistId: Long, private val mediaRepository: MediaRepository) : ViewModel() {
    val songs: StateFlow<List<Song>> = mediaRepository.observeSongs().stateIn(this, emptyList())

    private val _selected = MutableStateFlow<Set<Long>>(emptySet())
    val selected: StateFlow<Set<Long>> = _selected.asStateFlow()

    init {
        viewModelScope.launch { _selected.value = mediaRepository.getPlaylistSongIds(playlistId).toSet() }
    }

    fun toggle(song: Song) = viewModelScope.launch {
        if (song.id in _selected.value) {
            mediaRepository.removeSongFromPlaylist(playlistId, song.id)
            _selected.value = _selected.value - song.id
        } else {
            mediaRepository.addSongToPlaylist(playlistId, song.id)
            _selected.value = _selected.value + song.id
        }
    }
}

/**
 * Playlists of the current [MusicSource]: the app's own (including Favorites and the automatic ones
 * built from play stats) on the device; on a server, Favorites (starred songs), Downloads (offline
 * songs, shown even when the server can't be reached), then the server's. Null while loading.
 */
class PlaylistsViewModel(
        sourceStore: MusicSourceStore,
        mediaRepository: MediaRepository,
        private val subsonic: SubsonicRepository,
        downloads: DownloadRepository
) : SourceAwareViewModel() {
    val isServer = sourceStore.isServer

    private val serverPlaylists = combine(subsonic.playlistsVersion, reload) { a, b -> a to b }.flatMapLatest {
        flow {
            _error.value = null
            emit(try { refresher.track { subsonic.playlists() } } catch (e: SubsonicException) { _error.value = e.message; emptyList() })
        }
    }

    private val unsorted: Flow<List<Playlist>> = if (isServer) {
        combine(serverPlaylists, downloads.downloadedIds, subsonic.starredIds) { server, downloaded, starred ->
            listOf(Playlist(Playlist.FAVORITES).also { it.songCount = starred.size },
                    Playlist(Playlist.DOWNLOADS).also { it.songCount = downloaded.size }) + server
        }
    } else mediaRepository.observePlaylists()

    /** In the chosen order ("Recently played" uses [PlaylistPlays], loaded off the main thread first). */
    val playlists: StateFlow<List<Playlist>?> =
            combine(unsorted, SortSettings.playlists.state, PlaylistPlays.plays.filterNotNull()) { list, sort, plays ->
                list.sortedPlaylists(sort) { plays[PlaylistPlays.key(it)] }
            }.stateIn(this, null)

    init {
        viewModelScope.launch(Dispatchers.IO) { PlaylistPlays.load() }
        // The Favorites count comes from the server's stars.
        if (isServer) viewModelScope.launch { subsonic.ensureStarredLoaded() }
    }

    /** Also reloads the stars (the Favorites count). */
    override fun refresh() = refresher.refresh {
        reload.value++
        if (isServer) viewModelScope.launch { runCatching { refresher.track { subsonic.loadStarred() } } }
    }
}

data class SearchResults(
        val songs: List<Song> = emptyList(),
        val albums: List<Album> = emptyList(),
        val artists: List<Artist> = emptyList(),
        /** A server search is in flight. */
        val searching: Boolean = false,
        /** The server search failed. */
        val error: String? = null
) {
    val isEmpty: Boolean get() = songs.isEmpty() && albums.isEmpty() && artists.isEmpty()
}

/** Searches the current [MusicSource]: the device library in memory, or the server's search3. */
@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class SearchViewModel(sourceStore: MusicSourceStore, mediaRepository: MediaRepository, subsonic: SubsonicRepository) : ViewModel() {
    val query = MutableStateFlow("")
    val isServer = sourceStore.isServer

    private val reload = MutableStateFlow(0)
    private val refresher = Refresher(viewModelScope)
    /** A pull to refresh is running. */
    val refreshing: StateFlow<Boolean> = refresher.refreshing

    /** Searches the server again (pull to refresh), keeping the results on screen meanwhile. */
    fun refresh() = refresher.refresh { reload.value++ }

    private val device: Flow<SearchResults> = query.debounce(200).flatMapLatest { q ->
        if (q.isBlank()) flowOf(SearchResults())
        else mediaRepository.observeSongs().mapLatest { all ->
            SearchResults(
                    songs = all.filter { it.title.contains(q, true) },
                    albums = songsToAlbums(all).filter { it.title.contains(q, true) },
                    artists = songsToArtists(all).filter { it.name.contains(q, true) })
        }
    }

    private val server: Flow<SearchResults> = combine(query.debounce(400), reload) { q, _ -> q }.transformLatest { q ->
        if (q.isBlank()) {
            emit(SearchResults())
            return@transformLatest
        }
        if (!refresher.isRefreshing) emit(SearchResults(searching = true))
        emit(try {
            refresher.track { subsonic.search(q) }.let { SearchResults(it.songs, it.albums, it.artists) }
        } catch (e: SubsonicException) {
            SearchResults(error = e.message ?: "Couldn't reach the server")
        })
    }

    val results: StateFlow<SearchResults> = (if (isServer) server else device).stateIn(this, SearchResults())
}
