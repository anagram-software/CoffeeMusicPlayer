package xyz.udesh.coffeemusic.ui.compose.home

import xyz.udesh.coffeemusic.ui.compose.components.PageLoadingIndicator
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.LaunchedEffect
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.data.RecentItem
import xyz.udesh.coffeemusic.ui.compose.components.PlaylistCard
import xyz.udesh.coffeemusic.ui.compose.components.RecentCard
import xyz.udesh.coffeemusic.model.Playlist
import xyz.udesh.coffeemusic.ui.compose.AppActions
import xyz.udesh.coffeemusic.ui.compose.LocalAppActions
import xyz.udesh.coffeemusic.ui.compose.components.AlbumArtwork
import xyz.udesh.coffeemusic.ui.compose.components.EmptyState
import xyz.udesh.coffeemusic.ui.compose.components.MediaCard
import xyz.udesh.coffeemusic.ui.compose.components.SectionHeader
import xyz.udesh.coffeemusic.ui.compose.components.TopLevelScaffold
import xyz.udesh.coffeemusic.ui.compose.components.RefreshBox
import xyz.udesh.coffeemusic.ui.compose.components.RefreshButton
import xyz.udesh.coffeemusic.ui.compose.detail.ServerNotice
import xyz.udesh.coffeemusic.ui.compose.components.icon
import xyz.udesh.coffeemusic.utils.artworkData
import org.koin.compose.viewmodel.koinViewModel

private val CardWidth = 150.dp

/** Home: recently played, playlists, recently added and most played of the current music source, then the listening stats (ListenBrainz or Coffee Recs) if connected. */
@Composable
fun HomeScreen(viewModel: HomeViewModel = koinViewModel(), statsViewModel: ListeningStatsViewModel = koinViewModel()) {
    val content by viewModel.content.collectAsStateWithLifecycle()
    val listenStats by statsViewModel.state.collectAsStateWithLifecycle()
    // Fetch the listening stats each time Home is navigated to (not when the app just comes back to
    // the foreground); scrobbles in between update the listen count locally.
    LaunchedEffect(Unit) { statsViewModel.refresh() }
    val actions = LocalAppActions.current
    // On the device, the album rows come from the smart playlists, which "See all" opens.
    fun seeAll(type: Int): (() -> Unit)? = if (viewModel.isServer) null else ({ actions.openPlaylist(Playlist(type)) })

    // Pull to refresh fetches the server's sections and the listening stats (device music updates by itself).
    val homeRefreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val statsRefreshing by statsViewModel.refreshing.collectAsStateWithLifecycle()
    val canRefresh = viewModel.isServer || listenStats != ListeningStatsState.Hidden
    val refresh = {
        if (viewModel.isServer) viewModel.refresh()
        statsViewModel.pullRefresh()
    }

    TopLevelScaffold("Home", actions = { RefreshButton(refresh, canRefresh) }) { padding ->
        val c = content
        RefreshBox(homeRefreshing || statsRefreshing, refresh, Modifier.fillMaxSize(), enabled = canRefresh,
                indicatorTop = padding.calculateTopPadding()) {
            when {
                c == null -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
                // Offline (or the server is down): downloaded songs still play.
                c.error != null -> androidx.compose.foundation.layout.Column(Modifier.padding(padding)) {
                    ServerNotice("Couldn't load: ${c.error}", viewModel::retry)
                    val downloads = Playlist(Playlist.DOWNLOADS)
                    androidx.compose.material3.ListItem(
                            onClick = { actions.openPlaylist(downloads) },
                            leadingContent = { Icon(downloads.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
                            supportingContent = { Text("Play what's saved on this device") }) { Text("Downloaded songs") }
                }
                c.isEmpty -> EmptyState("Your recently added and played music shows up here", Modifier.padding(padding), Icons.Default.Home)
                else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 16.dp)) {
                    recentSection(c.recentlyPlayed, actions, seeAll(Playlist.RECENTLY_PLAYED))
                    playlistSection(c.playlists, actions)
                    albumSection("Recently added", c.recentlyAdded, actions, seeAll(Playlist.RECENTLY_ADDED))
                    albumSection("Most played", c.mostPlayed, actions, seeAll(Playlist.MOST_PLAYED))
                    listeningStatsSection(listenStats, onRetry = { statsViewModel.refresh() })
                }
            }
        }
    }
}

private fun LazyListScope.sectionHeader(title: String, onSeeAll: (() -> Unit)?) {
    item(key = "header:$title") {
        SectionHeader(title) { onSeeAll?.let { TextButton(onClick = it) { Text("See all") } } }
    }
}

private fun LazyListScope.albumSection(title: String, albums: List<Album>, actions: AppActions, onSeeAll: (() -> Unit)?) {
    if (albums.isEmpty()) return
    sectionHeader(title, onSeeAll)
    item(key = "row:$title") {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(albums, key = { it.id }) { album ->
                // Just the artist: song counts here would only count the recent / played songs.
                MediaCard(album.title, album.artist,
                        onClick = { actions.openAlbum(album) }, onLongClick = { actions.albumOptions(album) }, onPlay = { actions.playAlbum(album) },
                        artwork = { AlbumArtwork(album, it, MaterialTheme.shapes.extraSmall) }, modifier = Modifier.width(CardWidth),
                        tintKey = album.artworkData())
            }
        }
    }
}

/** Recently played albums and playlists, most recent first. */
private fun LazyListScope.recentSection(items: List<RecentItem>, actions: AppActions, onSeeAll: (() -> Unit)?) {
    if (items.isEmpty()) return
    sectionHeader("Recently played", onSeeAll)
    item(key = "row:recent") {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(items, key = { it.key }) { RecentCard(it, actions, Modifier.width(CardWidth)) }
        }
    }
}

private fun LazyListScope.playlistSection(playlists: List<Playlist>, actions: AppActions) {
    if (playlists.isEmpty()) return
    sectionHeader("Playlists", null)
    item(key = "row:playlists") {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(playlists, key = { "${it.id}:${it.remoteId}" }) { playlist ->
                PlaylistCard(playlist, onClick = { actions.openPlaylist(playlist) }, onLongClick = { actions.playlistOptions(playlist) },
                        onPlay = { actions.playPlaylist(playlist) }, modifier = Modifier.width(CardWidth))
            }
        }
    }
}
