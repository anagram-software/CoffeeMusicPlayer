package xyz.udesh.coffeemusic.di

import xyz.udesh.coffeemusic.ui.compose.detail.AlbumDetailViewModel
import xyz.udesh.coffeemusic.ui.compose.detail.ArtistDetailViewModel
import xyz.udesh.coffeemusic.ui.compose.detail.GenreDetailViewModel
import xyz.udesh.coffeemusic.ui.compose.detail.PlaylistAddSongsViewModel
import xyz.udesh.coffeemusic.ui.compose.detail.PlaylistDetailViewModel
import xyz.udesh.coffeemusic.ui.compose.detail.PlaylistsViewModel
import xyz.udesh.coffeemusic.ui.compose.detail.SearchViewModel
import xyz.udesh.coffeemusic.ui.compose.editor.EditorScreenViewModel
import xyz.udesh.coffeemusic.ui.compose.home.HomeViewModel
import xyz.udesh.coffeemusic.ui.compose.home.ListeningStatsViewModel
import xyz.udesh.coffeemusic.ui.compose.library.LibraryViewModel
import xyz.udesh.coffeemusic.ui.compose.library.LibraryOverviewViewModel
import xyz.udesh.coffeemusic.ui.compose.library.ServerLibraryViewModel
import xyz.udesh.coffeemusic.ui.compose.player.LyricsViewModel
import xyz.udesh.coffeemusic.ui.compose.player.NowPlayingViewModel
import org.koin.android.ext.koin.androidApplication
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module
import xyz.udesh.coffeemusic.data.recs.RecCategory
import xyz.udesh.coffeemusic.ui.compose.discover.DiscoverCategoryViewModel
import xyz.udesh.coffeemusic.ui.compose.discover.DiscoverViewModel

/** ViewModels of the Compose UI. Parameterised ones take their IDs via parametersOf(...). */
val composeModule = module {
    viewModel { LibraryViewModel(get()) }
    viewModel { LibraryOverviewViewModel(get(), get(), get(), get()) }
    viewModel { HomeViewModel(get(), get(), get()) }
    viewModel { ListeningStatsViewModel(get(), get(), get(), get(), get(), get(), get()) }
    viewModel { PlaylistsViewModel(get(), get(), get(), get()) }
    viewModel { SearchViewModel(get(), get(), get()) }
    viewModel { (albumId: Long, remoteId: String?) -> AlbumDetailViewModel(albumId, remoteId, get(), get()) }
    viewModel { (artistId: Long, name: String, remoteId: String?) -> ArtistDetailViewModel(artistId, name, remoteId, get(), get()) }
    viewModel { (genreId: Long, name: String, remote: Boolean) -> GenreDetailViewModel(genreId, name, remote, get(), get()) }
    viewModel { (playlistId: Long, type: Int, remoteId: String?) -> PlaylistDetailViewModel(playlistId, type, remoteId, get(), get(), get(), get()) }
    viewModel { (playlistId: Long) -> PlaylistAddSongsViewModel(playlistId, get()) }
    viewModel { (songId: Long) -> EditorScreenViewModel(songId, androidApplication(), get(), get()) }
    viewModel { NowPlayingViewModel(get(), get(), get(), get()) }
    viewModel { LyricsViewModel(get(), get(), get()) }
    viewModel { ServerLibraryViewModel(get()) }
    viewModel { DiscoverViewModel(get()) }
    viewModel { (category: RecCategory) -> DiscoverCategoryViewModel(category, get()) }
}
