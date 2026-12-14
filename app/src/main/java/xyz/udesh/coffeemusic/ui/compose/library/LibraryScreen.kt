package xyz.udesh.coffeemusic.ui.compose.library

import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Color
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.runtime.key
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconButton
import androidx.compose.ui.text.style.TextOverflow
import xyz.udesh.coffeemusic.ui.compose.components.PlaylistAccent
import xyz.udesh.coffeemusic.ui.compose.components.PlaylistArtwork
import xyz.udesh.coffeemusic.ui.compose.components.icon
import xyz.udesh.coffeemusic.data.LibraryPins
import xyz.udesh.coffeemusic.data.resolvePins
import xyz.udesh.coffeemusic.ui.compose.components.Refresher
import xyz.udesh.coffeemusic.ui.compose.components.RefreshBox
import xyz.udesh.coffeemusic.ui.compose.components.RefreshButton
import xyz.udesh.coffeemusic.ui.compose.components.rememberOptionsAnchor
import xyz.udesh.coffeemusic.ui.compose.components.PageLoadingIndicator
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import xyz.udesh.coffeemusic.data.MediaRepository
import xyz.udesh.coffeemusic.data.RecentItem
import xyz.udesh.coffeemusic.data.mergeRecent
import xyz.udesh.coffeemusic.data.observeRecentlyPlayed
import xyz.udesh.coffeemusic.ui.compose.components.RecentCard
import xyz.udesh.coffeemusic.utils.PlaylistPlays
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.filterNotNull
import xyz.udesh.coffeemusic.data.subsonic.SubsonicException
import xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.model.Playlist
import xyz.udesh.coffeemusic.ui.compose.components.TopLevelScaffold
import xyz.udesh.coffeemusic.ui.compose.detail.ServerNotice
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.foundation.lazy.rememberLazyListState
import xyz.udesh.coffeemusic.ui.compose.components.listScrollerPadding
import xyz.udesh.coffeemusic.ui.compose.components.gridScrollerPadding
import xyz.udesh.coffeemusic.ui.compose.components.albumScrollLabel
import xyz.udesh.coffeemusic.ui.compose.components.songScrollLabel
import xyz.udesh.coffeemusic.ui.compose.components.letterOf
import xyz.udesh.coffeemusic.ui.compose.components.showFastScroller
import xyz.udesh.coffeemusic.ui.compose.components.FastScroller
import xyz.udesh.coffeemusic.ui.compose.components.rememberNoTouchscreen
import xyz.udesh.coffeemusic.model.Artist
import xyz.udesh.coffeemusic.utils.SortManager
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import xyz.udesh.coffeemusic.model.Genre
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.ui.compose.LocalAppActions
import xyz.udesh.coffeemusic.ui.compose.components.AlbumArtwork
import xyz.udesh.coffeemusic.ui.compose.components.AlbumCard
import xyz.udesh.coffeemusic.ui.compose.components.AlbumSortOptions
import xyz.udesh.coffeemusic.ui.compose.components.ArtistCard
import xyz.udesh.coffeemusic.ui.compose.components.DeviceArtistSortOptions
import xyz.udesh.coffeemusic.ui.compose.components.ServerArtistSortOptions
import xyz.udesh.coffeemusic.ui.compose.components.artistNaturalAscending
import xyz.udesh.coffeemusic.ui.compose.components.playlistNaturalAscending
import xyz.udesh.coffeemusic.ui.compose.components.EmptyState
import xyz.udesh.coffeemusic.ui.compose.components.GridPadding
import xyz.udesh.coffeemusic.ui.compose.components.PageBottomPadding
import xyz.udesh.coffeemusic.ui.compose.components.ShuffleRow
import xyz.udesh.coffeemusic.ui.compose.components.SongRow
import xyz.udesh.coffeemusic.ui.compose.components.SongSortOptions
import xyz.udesh.coffeemusic.ui.compose.components.SortMenu
import xyz.udesh.coffeemusic.ui.compose.components.PlaylistSortOptions
import xyz.udesh.coffeemusic.ui.compose.components.SortSettings
import xyz.udesh.coffeemusic.ui.compose.components.songCount
import xyz.udesh.coffeemusic.ui.compose.rememberCurrentSongId
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import xyz.udesh.coffeemusic.data.source.MusicSourceStore
import xyz.udesh.coffeemusic.ui.compose.playlists.PlaylistsTab

/** The Library's categories: listed on the Library page, each opening its own page ([LibraryCategoryRoute]). */
enum class LibraryCategory(val label: String, val icon: ImageVector) {
    PLAYLISTS("Playlists", Icons.AutoMirrored.Filled.QueueMusic),
    ALBUMS("Albums", Icons.Default.Album),
    ARTISTS("Artists", Icons.Default.Person),
    SONGS("Songs", Icons.Default.MusicNote),
    GENRES("Genres", Icons.Default.Category),
}

private const val RECENT_COUNT = 12

/**
 * The Library page for the current music source: the categories as a grouped list, then recently
 * played albums and playlists. Nothing else loads until a category is opened (on a server, each list is network calls).
 */
class LibraryOverviewViewModel(sourceStore: MusicSourceStore, mediaRepository: MediaRepository, subsonic: SubsonicRepository,
        private val pins: LibraryPins) : ViewModel() {
    val isServer = sourceStore.isServer
    private val reload = MutableStateFlow(0)
    fun retry() { reload.value++ }

    private val refresher = Refresher(viewModelScope)
    /** A pull to refresh is running. */
    val refreshing: StateFlow<Boolean> = refresher.refreshing

    /** Fetches recently played again (pull to refresh; server only, the device's updates by itself). */
    fun refresh() = refresher.refresh { reload.value++ }

    init {
        viewModelScope.launch(Dispatchers.IO) { PlaylistPlays.load() }
    }

    /**
     * Albums (device: of the recently played songs, from the app's play stats; server: getAlbumList2
     * recent) and the playlists played in this app, most recent first.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val recentlyPlayed: StateFlow<LoadState<List<RecentItem>>> = (
            if (isServer) reload.flatMapLatest {
                flow {
                    // The spinner only on the first load and retries; reloads after plays and playlist edits swap in quietly.
                    if (!refresher.isRefreshing) emit(LoadState())
                    emitAll(combine(subsonic.playlistsVersion, subsonic.playsVersion) { a, b -> a to b }.flatMapLatest { serverRecent(subsonic) })
                }
            } else mediaRepository.observeRecentlyPlayed(RECENT_COUNT).map { LoadState(it) }
    ).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LoadState())

    /**
     * The pinned albums and playlists, most recently pinned first. User playlists are checked against
     * the source's playlists (device: Room; server: getPlaylists, refetched after playlist edits), so
     * renamed ones show their new name and deleted ones drop out; until then (or offline) the pinned snapshot shows.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val pinned: StateFlow<List<RecentItem>> = combine(
            pins.pins.filterNotNull(),
            if (isServer) reload.flatMapLatest {
                subsonic.playlistsVersion.flatMapLatest {
                    flow<List<Playlist>?> { emit(try { subsonic.playlists() } catch (e: SubsonicException) { null }) }
                }
            } else mediaRepository.observePlaylists()
    ) { pinned, playlists -> resolvePins(pinned, playlists) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun serverRecent(subsonic: SubsonicRepository): Flow<LoadState<List<RecentItem>>> = flow {
        val (albums, playlists) = try {
            refresher.track {
                coroutineScope {
                    val albums = async { subsonic.recentAlbums(RECENT_COUNT) }
                    val playlists = async { subsonic.playlists() }
                    albums.await() to playlists.await()
                }
            }
        } catch (e: SubsonicException) {
            emit(LoadState(error = e.message ?: "Couldn't reach the server"))
            return@flow
        }
        // Favorites and Downloads can be played from too, though they aren't server playlists.
        val playable = listOf(Playlist(Playlist.FAVORITES), Playlist(Playlist.DOWNLOADS)) + playlists
        emitAll(PlaylistPlays.plays.filterNotNull().map { LoadState(mergeRecent(albums, playable, it, RECENT_COUNT)) })
    }
}

/** The Library tab: categories of this device's music or the server's, then recently played albums and playlists. */
@Composable
fun LibraryScreen(viewModel: LibraryOverviewViewModel = koinViewModel()) {
    val recent by viewModel.recentlyPlayed.collectAsStateWithLifecycle()
    val pinned by viewModel.pinned.collectAsStateWithLifecycle()
    val actions = LocalAppActions.current
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    TopLevelScaffold("Library", actions = { RefreshButton(viewModel::refresh, viewModel.isServer) }) { padding ->
        RefreshBox(refreshing, viewModel::refresh, Modifier.fillMaxSize(), enabled = viewModel.isServer,
                indicatorTop = padding.calculateTopPadding()) {
            LazyVerticalGrid(GridCells.Adaptive(150.dp), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp, bottom = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // One item with the categories: a separate one above them would appear out of view on the first pin
                // (the grid keeps its first visible item in place).
                item(key = "categories", span = { GridItemSpan(maxLineSpan) }) {
                    // As far from the categories as "Recently played" is below them.
                    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        if (pinned.isNotEmpty()) PinnedList(pinned)
                        CategoryList { actions.openLibraryCategory(it) }
                    }
                }
                item(key = "recent-header", span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Recently played", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                        // On the device the row comes from the smart playlist, which "See all" opens.
                        if (!viewModel.isServer && !recent.data.isNullOrEmpty()) {
                            TextButton(onClick = { actions.openPlaylist(Playlist(Playlist.RECENTLY_PLAYED)) }) { Text("See all") }
                        }
                    }
                }
                val played = recent.data
                when {
                    recent.error != null -> item(key = "recent-error", span = { GridItemSpan(maxLineSpan) }) {
                        ServerNotice("Couldn't load: ${recent.error}", viewModel::retry)
                    }
                    played == null -> item(key = "recent-loading", span = { GridItemSpan(maxLineSpan) }) {
                        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
                    }
                    played.isEmpty() -> item(key = "recent-empty", span = { GridItemSpan(maxLineSpan) }) {
                        Text("Albums and playlists you play show up here", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    else -> items(played, key = { it.key }) { RecentCard(it, actions) }
                }
            }
        }
    }
}

/** Pinned albums and playlists, above the categories: a segmented list of their own, in the same style. */
@Composable
private fun PinnedList(items: List<RecentItem>) {
    val actions = LocalAppActions.current
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        items.forEachIndexed { index, item ->
            key(item.key) {
                val rowAnchor = rememberOptionsAnchor()
                val (onOpen, onOptions, onPlay) = when (item) {
                    is RecentItem.OfAlbum -> Triple({ actions.openAlbum(item.album) }, { actions.albumOptions(item.album) },
                            { actions.playAlbum(item.album); Unit })
                    is RecentItem.OfPlaylist -> Triple({ actions.openPlaylist(item.playlist) }, { actions.playlistOptions(item.playlist) },
                            { actions.playPlaylist(item.playlist); Unit })
                }
                SegmentedListItem(
                        onClick = onOpen,
                        onLongClick = rowAnchor.openAtTouch(onOptions),
                        modifier = rowAnchor.modifier,
                        shapes = ListItemDefaults.segmentedShapes(index, items.size),
                        colors = ListItemDefaults.segmentedColors(containerColor = libraryListContainer()),
                        leadingContent = { PinnedArtwork(item) },
                        supportingContent = {
                            // Just the artist for albums, as on the cards.
                            Text(when (item) {
                                is RecentItem.OfAlbum -> item.album.artist
                                is RecentItem.OfPlaylist -> item.playlist.songCount?.let { songCount(it) } ?: "Playlist"
                            }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        },
                        trailingContent = {
                            // The cards' round play button: white with a dark icon (dark with a light one on light
                            // surfaces, where white wouldn't show). The options are a long press away (D-pad: hold the centre button).
                            val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
                            FilledTonalIconButton(onClick = onPlay, shapes = IconButtonDefaults.shapes(),
                                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                                            containerColor = if (dark) Color.White else MaterialTheme.colorScheme.inverseSurface,
                                            contentColor = if (dark) Color.Black else MaterialTheme.colorScheme.inverseOnSurface)) {
                                Icon(Icons.Default.PlayArrow, contentDescription = "Play")
                            }
                        }) {
                    Text(when (item) {
                        is RecentItem.OfAlbum -> item.album.title
                        is RecentItem.OfPlaylist -> item.playlist.title
                    }, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun PinnedArtwork(item: RecentItem) {
    val modifier = Modifier.size(40.dp)
    when (item) {
        is RecentItem.OfAlbum -> AlbumArtwork(item.album, modifier)
        // Device playlists have no picture: their icon, in a circle like the categories'.
        is RecentItem.OfPlaylist -> PlaylistAccent(item.playlist) {
            PlaylistArtwork(item.playlist, modifier) { m ->
                Box(m.clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
                    Icon(item.playlist.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
}

/** The Library page's lists: the surface with a hint of the section's accent. */
@Composable
private fun libraryListContainer() =
        MaterialTheme.colorScheme.primary.copy(alpha = 0.10f).compositeOver(MaterialTheme.colorScheme.surfaceContainer)

/** The categories as a Material 3 Expressive segmented list, with a hint of the section's accent. */
@Composable
private fun CategoryList(onOpen: (LibraryCategory) -> Unit) {
    val categories = LibraryCategory.entries
    val container = libraryListContainer()
    Column(verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        categories.forEachIndexed { index, category ->
            SegmentedListItem(
                    onClick = { onOpen(category) },
                    shapes = ListItemDefaults.segmentedShapes(index, categories.size),
                    colors = ListItemDefaults.segmentedColors(containerColor = container),
                    leadingContent = {
                        Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center) {
                            Icon(category.icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        }
                    },
                    trailingContent = { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null) }) {
                Text(category.label, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

/** Top bar for a category page: back, the LIBRARY pill and the category's name. */
@Composable
internal fun LibraryCategoryScaffold(category: LibraryCategory, actions: @Composable () -> Unit, content: @Composable (PaddingValues) -> Unit) {
    val appActions = LocalAppActions.current
    TopLevelScaffold("Library", pageTitle = category.label, actions = actions, onBack = { appActions.back() }, showSettings = false, content = content)
}

/** A Library category's page (albums, songs...): only this list loads. */
@Composable
fun LibraryCategoryScreen(category: LibraryCategory) {
    if (koinInject<MusicSourceStore>().isServer) ServerLibraryCategory(category) else DeviceLibraryCategory(category)
}

@Composable
private fun DeviceLibraryCategory(category: LibraryCategory, viewModel: LibraryViewModel = koinViewModel()) {
    LibraryCategoryScaffold(category, actions = { LibrarySortMenu(category) }) { padding ->
        Box(Modifier.padding(padding)) {
            when (category) {
                LibraryCategory.PLAYLISTS -> PlaylistsTab()
                LibraryCategory.ALBUMS -> AlbumsTab(viewModel)
                LibraryCategory.ARTISTS -> ArtistsTab(viewModel)
                LibraryCategory.SONGS -> SongsTab(viewModel)
                LibraryCategory.GENRES -> GenresTab(viewModel)
            }
        }
    }
}

@Composable
private fun LibrarySortMenu(category: LibraryCategory) {
    when (category) {
        LibraryCategory.ALBUMS -> { val s by SortSettings.albums.state.collectAsStateWithLifecycle(); SortMenu(SortSettings.albums.group(AlbumSortOptions, s)) }
        LibraryCategory.ARTISTS -> { val s by SortSettings.artists.state.collectAsStateWithLifecycle(); SortMenu(SortSettings.artists.group(DeviceArtistSortOptions, s, ::artistNaturalAscending)) }
        LibraryCategory.SONGS -> { val s by SortSettings.songs.state.collectAsStateWithLifecycle(); SortMenu(SortSettings.songs.group(SongSortOptions, s)) }
        LibraryCategory.PLAYLISTS -> PlaylistSortMenu()
        else -> {}
    }
}

/** Playlists (both sources): recently played (default), name, song count or recently added. */
@Composable
internal fun PlaylistSortMenu() {
    val s by SortSettings.playlists.state.collectAsStateWithLifecycle()
    SortMenu(SortSettings.playlists.group(PlaylistSortOptions, s, ::playlistNaturalAscending))
}

/** Server artists: alphabetical (default) or most albums. */
@Composable
internal fun ServerArtistSortMenu() {
    val s by SortSettings.artists.state.collectAsStateWithLifecycle()
    SortMenu(SortSettings.artists.group(ServerArtistSortOptions, s, ::artistNaturalAscending))
}

@Composable
private fun Loading() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { PageLoadingIndicator() }

@Composable
fun SongList(songs: List<Song>, modifier: Modifier = Modifier, header: (@Composable () -> Unit)? = null, showShuffle: Boolean = true,
             scrollLabel: ((Song) -> String?)? = null) {
    val actions = LocalAppActions.current
    val currentId = rememberCurrentSongId()
    val listState = rememberLazyListState()
    // With [scrollLabel], long lists get a fast scroller (touchscreens only).
    val scroller = scrollLabel != null && showFastScroller(songs.size) && !rememberNoTouchscreen()
    val before = (if (header != null) 1 else 0) + (if (showShuffle && songs.size > 1) 1 else 0)
    Box(modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = PageBottomPadding)) {
            header?.let { item { it() } }
            if (showShuffle && songs.size > 1) item { ShuffleRow(songs.size) { actions.shuffle(songs) } }
            items(songs, key = { it.id }) { song ->
                SongRow(song, onClick = { actions.play(songs, songs.indexOf(song)) }, onMore = { actions.songOptions(song) },
                        isCurrent = song.id == currentId)
            }
        }
        if (scroller) FastScroller(listState, { i -> songs.getOrNull(i - before)?.let { scrollLabel(it) } },
                Modifier.align(Alignment.TopEnd).listScrollerPadding())
    }
}

@Composable
private fun SongsTab(viewModel: LibraryViewModel) {
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    when {
        songs == null -> Loading()
        songs!!.isEmpty() -> EmptyState("No songs found")
        else -> {
            val sort by SortSettings.songs.state.collectAsStateWithLifecycle()
            SongList(songs!!, scrollLabel = { songScrollLabel(it, sort.order) })
        }
    }
}

@Composable
private fun AlbumsTab(viewModel: LibraryViewModel) {
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val actions = LocalAppActions.current
    when {
        albums == null -> Loading()
        albums!!.isEmpty() -> EmptyState("No albums found")
        else -> {
            val list = albums!!
            val sort by SortSettings.albums.state.collectAsStateWithLifecycle()
            val gridState = rememberLazyGridState()
            val scroller = showFastScroller(list.size) && !rememberNoTouchscreen()
            Box(Modifier.fillMaxSize()) {
                LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), state = gridState, contentPadding = GridPadding,
                        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                    items(list, key = { it.id }) { album ->
                        AlbumCard(album, onClick = { actions.openAlbum(album) }, onLongClick = { actions.albumOptions(album) },
                                onPlay = { actions.playAlbum(album) })
                    }
                }
                if (scroller) FastScroller(gridState, { i -> list.getOrNull(i)?.let { albumScrollLabel(it, sort.order) } },
                        Modifier.align(Alignment.TopEnd).gridScrollerPadding())
            }
        }
    }
}

@Composable
private fun ArtistsTab(viewModel: LibraryViewModel) {
    val artists by viewModel.artists.collectAsStateWithLifecycle()
    val actions = LocalAppActions.current
    when {
        artists == null -> Loading()
        artists!!.isEmpty() -> EmptyState("No artists found")
        else -> ArtistGrid(artists!!)
    }
}

/**
 * Artist cards in a grid, with a [FastScroller] for long lists (its bubble shows the letter when sorted
 * by name; touchscreens only). Shared by the device and server libraries.
 */
@Composable
internal fun ArtistGrid(artists: List<Artist>) {
    val actions = LocalAppActions.current
    val sort by SortSettings.artists.state.collectAsStateWithLifecycle()
    val scroller = showFastScroller(artists.size) && !rememberNoTouchscreen()
    val byName = sort.order == SortManager.ArtistSort.NAME
    val gridState = rememberLazyGridState()
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), state = gridState, contentPadding = GridPadding,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
            items(artists, key = { it.id }) { artist ->
                ArtistCard(artist, onClick = { actions.openArtist(artist) }, onLongClick = { actions.artistOptions(artist) },
                        onPlay = { actions.playArtist(artist) })
            }
        }
        if (scroller) FastScroller(gridState, { i -> if (byName) artists.getOrNull(i)?.let { letterOf(it.name) } else null },
                Modifier.align(Alignment.TopEnd).gridScrollerPadding())
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GenresTab(viewModel: LibraryViewModel) {
    val genres by viewModel.genres.collectAsStateWithLifecycle()
    val actions = LocalAppActions.current
    when {
        genres == null -> Loading()
        genres!!.isEmpty() -> EmptyState("No genres found")
        else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = PageBottomPadding)) {
            items(genres!!, key = { it.id }) { genre -> GenreRow(genre, { actions.openGenre(genre) }, { actions.genreOptions(genre) }) }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun GenreRow(genre: Genre, onClick: () -> Unit, onLongClick: () -> Unit) {
    val anchor = rememberOptionsAnchor()
    ListItem(
            onClick = onClick,
            onLongClick = anchor.openAtTouch(onLongClick),
            modifier = anchor.modifier,
            supportingContent = { Text(songCount(genre.no ?: 0)) },
            trailingContent = {
                // Up to three album covers from the genre.
                Row {
                    genre.arts.orEmpty().take(3).forEach { albumId -> AlbumArtwork(albumId, Modifier.padding(start = 4.dp).size(40.dp)) }
                }
            }) { Text(genre.name) }
}
