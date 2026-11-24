package xyz.udesh.coffeemusic.ui.compose.library

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import xyz.udesh.coffeemusic.data.MediaRepository
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.model.Artist
import xyz.udesh.coffeemusic.model.Genre
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.ui.compose.components.SortSettings
import xyz.udesh.coffeemusic.ui.compose.components.sortedAlbums
import xyz.udesh.coffeemusic.ui.compose.components.sortedArtists
import xyz.udesh.coffeemusic.ui.compose.components.sortedSongs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** Library tabs. Lists are null until first loaded (to tell "loading" from "empty"). */
class LibraryViewModel(mediaRepository: MediaRepository) : ViewModel() {

    private fun <T> Flow<T>.state(): StateFlow<T?> = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val songs: StateFlow<List<Song>?> =
            combine(mediaRepository.observeSongs(), SortSettings.songs.state) { s, sort -> s.sortedSongs(sort) }.state()

    val albums: StateFlow<List<Album>?> =
            combine(mediaRepository.observeAlbums(), SortSettings.albums.state) { a, sort -> a.sortedAlbums(sort) }.state()

    val artists: StateFlow<List<Artist>?> =
            combine(mediaRepository.observeArtists(), SortSettings.artists.state) { a, sort -> a.sortedArtists(sort) }.state()

    val genres: StateFlow<List<Genre>?> = mediaRepository.observeGenres().state()
}
