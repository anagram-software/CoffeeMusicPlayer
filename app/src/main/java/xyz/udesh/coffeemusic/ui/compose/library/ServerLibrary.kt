package xyz.udesh.coffeemusic.ui.compose.library

import xyz.udesh.coffeemusic.ui.compose.components.PageLoadingIndicator
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import xyz.udesh.coffeemusic.ui.compose.components.rememberNoTouchscreen
import xyz.udesh.coffeemusic.ui.compose.components.listScrollerPadding
import xyz.udesh.coffeemusic.ui.compose.components.gridScrollerPadding
import xyz.udesh.coffeemusic.ui.compose.components.serverAlbumScrollLabel
import xyz.udesh.coffeemusic.ui.compose.components.showFastScroller
import xyz.udesh.coffeemusic.ui.compose.components.FastScroller
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import xyz.udesh.coffeemusic.data.subsonic.ServerAlbumSort
import xyz.udesh.coffeemusic.data.subsonic.SubsonicException
import xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.model.Artist
import xyz.udesh.coffeemusic.model.Genre
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.ui.compose.LocalAppActions
import xyz.udesh.coffeemusic.ui.compose.components.AlbumCard
import xyz.udesh.coffeemusic.ui.compose.components.ArtistCard
import xyz.udesh.coffeemusic.ui.compose.components.EmptyState
import xyz.udesh.coffeemusic.ui.compose.components.GridPadding
import xyz.udesh.coffeemusic.ui.compose.components.PageBottomPadding
import xyz.udesh.coffeemusic.ui.compose.components.ShuffleRow
import xyz.udesh.coffeemusic.ui.compose.components.SongRow
import xyz.udesh.coffeemusic.ui.compose.rememberCurrentSongId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import xyz.udesh.coffeemusic.ui.compose.components.Refresher
import xyz.udesh.coffeemusic.ui.compose.components.RefreshBox
import xyz.udesh.coffeemusic.ui.compose.components.RefreshButton
import xyz.udesh.coffeemusic.ui.compose.detail.PlaylistsViewModel
import org.koin.compose.viewmodel.koinViewModel
import xyz.udesh.coffeemusic.ui.compose.playlists.PlaylistsTab
import xyz.udesh.coffeemusic.ui.compose.components.SortSettings
import xyz.udesh.coffeemusic.ui.compose.components.SortGroup
import xyz.udesh.coffeemusic.ui.compose.components.SortMenu
import xyz.udesh.coffeemusic.ui.compose.components.SortOption
import xyz.udesh.coffeemusic.ui.compose.components.sortedArtists

/** A list loaded from the server a page at a time. */
data class PagedState<T>(
        val items: List<T> = emptyList(),
        val loading: Boolean = false,
        val endReached: Boolean = false,
        val error: String? = null
) {
    val isInitialLoad get() = items.isEmpty() && (loading || (!endReached && error == null))
}

/**
 * Loads pages on demand ([loadMore]) and keeps them in [state].
 *
 * Offset paging isn't stable: if the server's list shifts between pages (a new album under "newest", a play under
 * "recent"/"frequent"), an item comes back on the next page too. Items already loaded are dropped by [key], since
 * lazy lists key rows by ID and crash on duplicates; the offset counts what the server returned, not what was kept.
 */
class ServerPager<T>(
        private val scope: CoroutineScope,
        private val pageSize: Int,
        private val key: (T) -> Any,
        private val load: suspend (offset: Int) -> List<T>
) {
    private val _state = MutableStateFlow(PagedState<T>())
    val state: StateFlow<PagedState<T>> = _state.asStateFlow()
    private var job: Job? = null
    private var offset = 0

    fun loadMore() {
        val s = _state.value
        if (s.loading || s.endReached) return
        _state.value = s.copy(loading = true, error = null)
        job = scope.launch {
            try {
                val page = load(offset)
                offset += page.size
                _state.update { it.copy(items = appendNew(it.items, page, key), loading = false, endReached = page.size < pageSize) }
            } catch (e: SubsonicException) {
                _state.update { it.copy(loading = false, error = e.message) }
            }
        }
    }

    /** Loads the first page, unless already loading or loaded. */
    fun start() {
        if (_state.value == PagedState<T>()) loadMore()
    }

    fun reset() {
        job?.cancel()
        offset = 0
        _state.value = PagedState()
        loadMore()
    }

    /** Pull to refresh: loads the first page again, keeping the loaded items on screen until it arrives. */
    suspend fun refresh() {
        job?.cancelAndJoin()
        try {
            val page = load(0)
            offset = page.size
            _state.value = PagedState(items = appendNew(emptyList(), page, key), endReached = page.size < pageSize)
        } catch (e: SubsonicException) {
            _state.update { it.copy(loading = false, error = e.message) }
        }
    }
}

/** [items] followed by the items of [page] whose [key] isn't already there (nor earlier in [page]). */
internal fun <T> appendNew(items: List<T>, page: List<T>, key: (T) -> Any): List<T> {
    val seen = items.mapTo(HashSet()) { key(it) }
    return items + page.filter { seen.add(key(it)) }
}

/** A list loaded from the server in one go. */
data class LoadState<T>(val data: T? = null, val error: String? = null)

class ServerLibraryViewModel(private val subsonic: SubsonicRepository) : ViewModel() {

    val songs = ServerPager(viewModelScope, SubsonicRepository.PAGE_SIZE, key = { it.id }) { subsonic.songs(it) }

    private val _albumSort = MutableStateFlow(ServerAlbumSort.NEWEST)
    val albumSort: StateFlow<ServerAlbumSort> = _albumSort.asStateFlow()
    val albums = ServerPager(viewModelScope, SubsonicRepository.PAGE_SIZE, key = { it.id }) { subsonic.albums(_albumSort.value, it) }

    private val _artists = MutableStateFlow(LoadState<List<Artist>>())
    val artists: StateFlow<LoadState<List<Artist>>> = _artists.asStateFlow()

    private val _genres = MutableStateFlow(LoadState<List<Genre>>())
    val genres: StateFlow<LoadState<List<Genre>>> = _genres.asStateFlow()

    // Nothing loads up front: each Library category page asks for its own list (start / ensure...).
    private var artistsJob: Job? = null
    private var genresJob: Job? = null

    fun ensureArtists() {
        if (_artists.value.data == null && _artists.value.error == null && artistsJob?.isActive != true) artistsJob = loadArtists()
    }

    fun ensureGenres() {
        if (_genres.value.data == null && _genres.value.error == null && genresJob?.isActive != true) genresJob = loadGenres()
    }

    fun setAlbumSort(sort: ServerAlbumSort) {
        if (sort == _albumSort.value) return
        _albumSort.value = sort
        albums.reset()
    }

    fun loadArtists() = viewModelScope.launch {
        _artists.value = LoadState()
        _artists.value = try { LoadState(subsonic.artists()) } catch (e: SubsonicException) { LoadState(error = e.message) }
    }

    fun loadGenres() = viewModelScope.launch {
        _genres.value = LoadState()
        _genres.value = try { LoadState(subsonic.genres()) } catch (e: SubsonicException) { LoadState(error = e.message) }
    }

    private val refresher = Refresher(viewModelScope)
    /** A pull to refresh is running. */
    val refreshing: StateFlow<Boolean> = refresher.refreshing

    /** Fetches a category's list again (pull to refresh), keeping it on screen meanwhile. */
    fun refresh(category: LibraryCategory) = refresher.refreshWith {
        when (category) {
            LibraryCategory.SONGS -> songs.refresh()
            LibraryCategory.ALBUMS -> albums.refresh()
            LibraryCategory.ARTISTS -> {
                artistsJob?.cancelAndJoin()
                _artists.value = try { LoadState(subsonic.artists()) } catch (e: SubsonicException) { LoadState(error = e.message) }
            }
            LibraryCategory.GENRES -> {
                genresJob?.cancelAndJoin()
                _genres.value = try { LoadState(subsonic.genres()) } catch (e: SubsonicException) { LoadState(error = e.message) }
            }
            LibraryCategory.PLAYLISTS -> {} // PlaylistsViewModel's
        }
    }

    /** A random selection from the whole server library (shuffling only the loaded page would be lopsided). */
    suspend fun randomSongs(): List<Song> = try { subsonic.randomSongs() } catch (e: SubsonicException) { emptyList() }
}

/** A Library category page when the music source is the server: only its list loads. */
@Composable
fun ServerLibraryCategory(category: LibraryCategory, viewModel: ServerLibraryViewModel = koinViewModel()) {
    // Pull to refresh: the Playlists page's list belongs to its own ViewModel (the one PlaylistsTab gets).
    val playlistsViewModel: PlaylistsViewModel? = if (category == LibraryCategory.PLAYLISTS) koinViewModel() else null
    val refreshing by (playlistsViewModel?.refreshing ?: viewModel.refreshing).collectAsStateWithLifecycle()
    val refresh: () -> Unit = { if (playlistsViewModel != null) playlistsViewModel.refresh() else viewModel.refresh(category) }
    LibraryCategoryScaffold(category, actions = {
        RefreshButton(refresh)
        when (category) {
            LibraryCategory.ALBUMS -> ServerAlbumSortMenu(viewModel)
            LibraryCategory.ARTISTS -> ServerArtistSortMenu()
            LibraryCategory.PLAYLISTS -> PlaylistSortMenu()
            else -> {}
        }
    }) { padding ->
        RefreshBox(refreshing, refresh, Modifier.padding(padding).fillMaxSize()) {
            when (category) {
                LibraryCategory.PLAYLISTS -> PlaylistsTab()
                LibraryCategory.ALBUMS -> ServerAlbumsTab(viewModel)
                LibraryCategory.ARTISTS -> ServerArtistsTab(viewModel)
                LibraryCategory.SONGS -> ServerSongsTab(viewModel)
                LibraryCategory.GENRES -> ServerGenresTab(viewModel)
            }
        }
    }
}

/** Album order for the server's album list: the server sorts it, so there's no direction to choose. */
@Composable
private fun ServerAlbumSortMenu(viewModel: ServerLibraryViewModel) {
    val sort by viewModel.albumSort.collectAsStateWithLifecycle()
    SortMenu(SortGroup(ServerAlbumSort.entries.map { SortOption(it.ordinal, it.label) }, sort.ordinal, ascending = null,
            onSelect = { viewModel.setAlbumSort(ServerAlbumSort.entries[it]) }))
}

@Composable
fun ServerError(message: String?, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        EmptyState(message ?: "Couldn't load from the server", Modifier.weight(1f, fill = false), Icons.Default.CloudOff)
        Button(onClick = onRetry) { Text("Try again") }
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { PageLoadingIndicator() }

/** Asks for the next page when the list scrolls near its end. */
@Composable
private fun LoadMoreEffect(state: LazyListState, pager: ServerPager<*>) {
    LaunchedEffect(state, pager) {
        snapshotFlow { state.layoutInfo.let { it.totalItemsCount > 0 && (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 20 } }
                .distinctUntilChanged().filter { it }.collect { pager.loadMore() }
    }
}

@Composable
private fun LoadMoreEffect(state: LazyGridState, pager: ServerPager<*>) {
    LaunchedEffect(state, pager) {
        snapshotFlow { state.layoutInfo.let { it.totalItemsCount > 0 && (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 20 } }
                .distinctUntilChanged().filter { it }.collect { pager.loadMore() }
    }
}

@Composable
private fun ServerSongsTab(viewModel: ServerLibraryViewModel) {
    val state by viewModel.songs.state.collectAsStateWithLifecycle()
    val actions = LocalAppActions.current
    val currentId = rememberCurrentSongId()
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()
    LaunchedEffect(Unit) { viewModel.songs.start() }
    LoadMoreEffect(listState, viewModel.songs)
    when {
        state.isInitialLoad -> Loading()
        state.items.isEmpty() && state.error != null -> ServerError(state.error, viewModel.songs::reset)
        state.items.isEmpty() -> EmptyState("No songs on the server")
        else -> Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(bottom = PageBottomPadding)) {
                item { ShuffleRow(0, subtitle = "A random mix from the server") { scope.launch { actions.play(viewModel.randomSongs()) } } }
                items(state.items, key = { it.id }) { song ->
                    SongRow(song, onClick = { actions.play(state.items, state.items.indexOf(song)) }, onMore = { actions.songOptions(song) },
                            isCurrent = song.id == currentId)
                }
                pagerFooter(state, viewModel.songs::loadMore)
            }
            // The server's own order (no labels to show): just the marker, through the songs loaded so far.
            if (showFastScroller(state.items.size) && !rememberNoTouchscreen()) {
                FastScroller(listState, { null }, Modifier.align(Alignment.TopEnd).listScrollerPadding())
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.pagerFooter(state: PagedState<*>, retry: () -> Unit) {
    if (state.loading) item { Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } }
    state.error?.let { error ->
        item {
            ListItem(
                    trailingContent = { androidx.compose.material3.TextButton(onClick = retry) { Text("Retry") } }) { Text(error) }
        }
    }
}

@Composable
private fun ServerAlbumsTab(viewModel: ServerLibraryViewModel) {
    val state by viewModel.albums.state.collectAsStateWithLifecycle()
    val actions = LocalAppActions.current
    val gridState = rememberLazyGridState()
    LaunchedEffect(Unit) { viewModel.albums.start() }
    LoadMoreEffect(gridState, viewModel.albums)
    when {
        state.isInitialLoad -> Loading()
        state.items.isEmpty() && state.error != null -> ServerError(state.error, viewModel.albums::reset)
        state.items.isEmpty() -> EmptyState("No albums on the server")
        else -> Box(Modifier.fillMaxSize()) {
            val sort by viewModel.albumSort.collectAsStateWithLifecycle()
            ServerAlbumGrid(state, gridState, viewModel)
            if (showFastScroller(state.items.size) && !rememberNoTouchscreen()) {
                FastScroller(gridState, { i -> state.items.getOrNull(i)?.let { serverAlbumScrollLabel(it, sort) } },
                        Modifier.align(Alignment.TopEnd).gridScrollerPadding())
            }
        }
    }
}

@Composable
private fun ServerAlbumGrid(state: PagedState<Album>, gridState: LazyGridState, viewModel: ServerLibraryViewModel) {
    LazyVerticalGrid(GridCells.Adaptive(160.dp), Modifier.fillMaxSize(), state = gridState, contentPadding = GridPadding,
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        items(state.items, key = { it.id }) { album -> ServerAlbumCard(album) }
        if (state.loading) item(span = { GridItemSpan(maxLineSpan) }) {
            Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
        }
        state.error?.let { error ->
            item(span = { GridItemSpan(maxLineSpan) }) {
                ListItem(
                        trailingContent = { androidx.compose.material3.TextButton(onClick = viewModel.albums::loadMore) { Text("Retry") } }) { Text(error) }
            }
        }
    }
}

@Composable
private fun ServerAlbumCard(album: Album) {
    val actions = LocalAppActions.current
    AlbumCard(album, onClick = { actions.openAlbum(album) }, onLongClick = { actions.albumOptions(album) }, onPlay = { actions.playAlbum(album) })
}

@Composable
private fun ServerArtistsTab(viewModel: ServerLibraryViewModel) {
    val state by viewModel.artists.collectAsStateWithLifecycle()
    val sort by SortSettings.artists.state.collectAsStateWithLifecycle()
    val actions = LocalAppActions.current
    val artists = remember(state.data, sort) { state.data?.sortedArtists(sort) }
    LaunchedEffect(Unit) { viewModel.ensureArtists() }
    when {
        state.error != null -> ServerError(state.error, { viewModel.loadArtists() })
        artists == null -> Loading()
        artists.isEmpty() -> EmptyState("No artists on the server")
        else -> ArtistGrid(artists)
    }
}

@Composable
private fun ServerGenresTab(viewModel: ServerLibraryViewModel) {
    val state by viewModel.genres.collectAsStateWithLifecycle()
    val actions = LocalAppActions.current
    val genres = state.data
    LaunchedEffect(Unit) { viewModel.ensureGenres() }
    when {
        state.error != null -> ServerError(state.error, { viewModel.loadGenres() })
        genres == null -> Loading()
        genres.isEmpty() -> EmptyState("No genres on the server")
        else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = PageBottomPadding)) {
            items(genres, key = { it.id }) { genre ->
                ListItem(
                        onClick = { actions.openGenre(genre) },
                        supportingContent = { Text("${genre.no ?: 0} songs", color = MaterialTheme.colorScheme.onSurfaceVariant) }) { Text(genre.name) }
            }
        }
    }
}
