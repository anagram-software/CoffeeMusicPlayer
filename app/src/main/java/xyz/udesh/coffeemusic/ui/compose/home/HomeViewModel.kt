@file:OptIn(ExperimentalCoroutinesApi::class)

package xyz.udesh.coffeemusic.ui.compose.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import xyz.udesh.coffeemusic.data.MediaRepository
import xyz.udesh.coffeemusic.data.RecentItem
import xyz.udesh.coffeemusic.data.mergeRecent
import xyz.udesh.coffeemusic.data.observeRecentlyPlayed
import xyz.udesh.coffeemusic.utils.PlaylistPlays
import xyz.udesh.coffeemusic.ui.compose.components.SortSettings
import xyz.udesh.coffeemusic.ui.compose.components.sortedPlaylists
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import xyz.udesh.coffeemusic.ui.compose.components.Refresher
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import xyz.udesh.coffeemusic.data.media.songsToAlbums
import xyz.udesh.coffeemusic.data.source.MusicSourceStore
import xyz.udesh.coffeemusic.data.subsonic.ServerAlbumSort
import xyz.udesh.coffeemusic.data.subsonic.SubsonicException
import xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.model.Playlist
import xyz.udesh.coffeemusic.model.Song
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** The curated Home sections. Albums are newest / most recent / most played first; recently played mixes in playlists. */
data class HomeContent(
        val recentlyAdded: List<Album> = emptyList(),
        val recentlyPlayed: List<RecentItem> = emptyList(),
        val mostPlayed: List<Album> = emptyList(),
        val playlists: List<Playlist> = emptyList(),
        /** The server couldn't be reached (server source only). */
        val error: String? = null
) {
    val isEmpty: Boolean get() = recentlyAdded.isEmpty() && recentlyPlayed.isEmpty() && mostPlayed.isEmpty() && playlists.isEmpty()
}

/**
 * Home for the current music source. Device: built from MediaStore dates and the app's play stats
 * (albums of the recently added / played / most played songs). Server: getAlbumList2 (newest,
 * recent, frequent), which the server keeps from its own play counts. Recently played also has the
 * playlists played in this app ([PlaylistPlays]).
 */
class HomeViewModel(sourceStore: MusicSourceStore, mediaRepository: MediaRepository, private val subsonic: SubsonicRepository) : ViewModel() {

    val isServer = sourceStore.isServer

    private val reload = MutableStateFlow(0)

    fun retry() { reload.value++ }

    private val refresher = Refresher(viewModelScope)
    /** A pull to refresh is running. */
    val refreshing: StateFlow<Boolean> = refresher.refreshing

    /** Fetches the server's sections again (pull to refresh; the device's update by themselves). */
    fun refresh() = refresher.refresh { reload.value++ }

    init {
        viewModelScope.launch(Dispatchers.IO) { PlaylistPlays.load() }
    }

    /** Null while loading. */
    val content: StateFlow<HomeContent?> = combine(
            if (isServer) serverContent() else deviceContent(mediaRepository),
            SortSettings.playlists.state,
            PlaylistPlays.plays.filterNotNull()
    ) { content, sort, plays ->
        // The playlists row follows the Playlists page's order (recently played by default).
        content.copy(playlists = content.playlists.sortedPlaylists(sort) { plays[PlaylistPlays.key(it)] })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private fun deviceContent(mediaRepository: MediaRepository): Flow<HomeContent> {
        fun albumsOf(type: Int) = mediaRepository.observePlaylistSongs(0, type).map { albums(it) }
        return combine(
                albumsOf(Playlist.RECENTLY_ADDED),
                mediaRepository.observeRecentlyPlayed(SECTION_SIZE),
                albumsOf(Playlist.MOST_PLAYED),
                mediaRepository.observePlaylists().map { all -> all.filter { it.type == Playlist.USER } }
        ) { added, played, most, playlists -> HomeContent(added, played, most, playlists) }
    }

    /** What the server returns, before the playlists played in the app are merged into recently played. */
    private class ServerHome(val added: List<Album>, val played: List<RecentItem.OfAlbum>, val most: List<Album>, val playlists: List<Playlist>)

    // Reloads after playlist edits and after each play (recently / most played change); the old content stays until then.
    private fun serverContent(): Flow<HomeContent> = combine(reload, subsonic.playlistsVersion, subsonic.playsVersion) { a, b, c -> Triple(a, b, c) }.flatMapLatest {
        flow {
            val home = try {
                refresher.track { coroutineScope {
                    val added = async { subsonic.albums(ServerAlbumSort.NEWEST, offset = 0, count = SECTION_SIZE) }
                    val played = async { subsonic.recentAlbums(SECTION_SIZE) }
                    val most = async { subsonic.albums(ServerAlbumSort.FREQUENT, offset = 0, count = SECTION_SIZE) }
                    val playlists = async { subsonic.playlists() }
                    ServerHome(added.await(), played.await(), most.await(), playlists.await())
                } }
            } catch (e: SubsonicException) {
                emit(HomeContent(error = e.message ?: "Couldn't reach the server"))
                return@flow
            }
            // Favorites and Downloads can be played from too, though they aren't server playlists.
            val playable = listOf(Playlist(Playlist.FAVORITES), Playlist(Playlist.DOWNLOADS)) + home.playlists
            emitAll(PlaylistPlays.plays.filterNotNull().map { plays ->
                HomeContent(home.added, mergeRecent(home.played, playable, plays, SECTION_SIZE), home.most, home.playlists)
            })
        }
    }

    private fun albums(songs: List<Song>): List<Album> = songsToAlbums(songs).take(SECTION_SIZE)

    companion object {
        const val SECTION_SIZE = 20
    }
}
