package xyz.udesh.coffeemusic.ui.compose.detail

import xyz.udesh.coffeemusic.data.LibraryPins
import xyz.udesh.coffeemusic.data.Pin
import xyz.udesh.coffeemusic.ui.compose.components.fadingTopAppBarColors
import xyz.udesh.coffeemusic.ui.compose.components.TopBarScroll
import xyz.udesh.coffeemusic.ui.compose.components.LocalTopBarScroll
import androidx.compose.runtime.CompositionLocalProvider
import xyz.udesh.coffeemusic.ui.compose.components.RefreshBox
import xyz.udesh.coffeemusic.ui.compose.components.RefreshButton
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import xyz.udesh.coffeemusic.ui.compose.components.DefaultScrolling
import xyz.udesh.coffeemusic.ui.compose.components.BelowTopBarScrolling
import xyz.udesh.coffeemusic.ui.compose.components.initialFocus
import xyz.udesh.coffeemusic.ui.compose.components.rememberNoTouchscreen
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import xyz.udesh.coffeemusic.ui.compose.components.rememberScaffoldFocus
import xyz.udesh.coffeemusic.ui.compose.components.ScaffoldFocusContent
import xyz.udesh.coffeemusic.ui.compose.OptionsExtra
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.HideImage
import xyz.udesh.coffeemusic.ui.compose.components.rememberOptionsAnchor
import xyz.udesh.coffeemusic.ui.compose.components.PageLoadingIndicator
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import xyz.udesh.coffeemusic.ui.compose.theme.Section
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.LibraryAddCheck
import androidx.compose.runtime.mutableIntStateOf
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import org.koin.compose.koinInject
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.fromHtml
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.model.Artist
import xyz.udesh.coffeemusic.model.Playlist
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.ui.compose.LocalAppActions
import xyz.udesh.coffeemusic.ui.compose.components.AlbumArtwork
import xyz.udesh.coffeemusic.ui.compose.components.AlbumCard
import xyz.udesh.coffeemusic.ui.compose.components.ArtistCard
import xyz.udesh.coffeemusic.ui.compose.components.albumCount
import xyz.udesh.coffeemusic.data.subsonic.ArtistReleases
import xyz.udesh.coffeemusic.data.subsonic.externalProvider
import xyz.udesh.coffeemusic.data.subsonic.isExternal
import xyz.udesh.coffeemusic.ui.compose.components.AlbumSortOptions
import xyz.udesh.coffeemusic.ui.compose.components.ArtistArtwork
import xyz.udesh.coffeemusic.ui.compose.components.EmptyState
import xyz.udesh.coffeemusic.ui.compose.components.SectionHeader
import xyz.udesh.coffeemusic.ui.compose.components.SongRow
import xyz.udesh.coffeemusic.ui.compose.components.SongArtwork
import xyz.udesh.coffeemusic.ui.compose.components.SongSortOptions
import xyz.udesh.coffeemusic.ui.compose.components.SortMenu
import xyz.udesh.coffeemusic.ui.compose.components.SortSettings
import xyz.udesh.coffeemusic.ui.compose.components.formatDuration
import xyz.udesh.coffeemusic.ui.compose.components.songCount
import xyz.udesh.coffeemusic.ui.compose.rememberCurrentSongId
import xyz.udesh.coffeemusic.ui.compose.components.TopLevelScaffold
import xyz.udesh.coffeemusic.ui.compose.components.withPageBottom
import org.koin.compose.viewmodel.koinViewModel
import xyz.udesh.coffeemusic.ui.compose.components.ArtworkImage
import xyz.udesh.coffeemusic.ui.compose.components.DownloadButton
import xyz.udesh.coffeemusic.ui.compose.theme.SharePageColors
import xyz.udesh.coffeemusic.data.download.DownloadRepository
import xyz.udesh.coffeemusic.utils.CoverArt
import xyz.udesh.coffeemusic.utils.PlaylistPlays
import xyz.udesh.coffeemusic.utils.artworkData
import xyz.udesh.coffeemusic.ui.compose.components.icon
import xyz.udesh.coffeemusic.utils.AlbumArt
import xyz.udesh.coffeemusic.utils.artistImageFile
import xyz.udesh.coffeemusic.ui.compose.theme.ArtworkTint
import xyz.udesh.coffeemusic.ui.compose.theme.SectionTheme
import xyz.udesh.coffeemusic.ui.compose.theme.rememberArtworkSeed
import androidx.compose.runtime.produceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.core.parameter.parametersOf
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** Collapsing top bar with back navigation; [content] gets the inner padding. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScaffold(title: String, actions: @Composable () -> Unit = {}, content: @Composable (PaddingValues) -> Unit) {
    val appActions = LocalAppActions.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val focus = rememberScaffoldFocus()
    Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            topBar = {
                LargeTopAppBar(
                        modifier = focus.topBar,
                        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        navigationIcon = {
                            IconButton(onClick = { appActions.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                        },
                        actions = { actions() },
                        scrollBehavior = scrollBehavior)
            },
            content = { padding -> ScaffoldFocusContent(focus, padding) { content(padding.withPageBottom()) } })
}

/**
 * Scaffold with a plain (non-collapsing) top bar. With a [listState] (pages with a [DetailHeader]:
 * album, artist, playlist) the title fades in once the header has scrolled away, as the header
 * shows it until then; without one it always shows.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HeaderScaffold(title: String, listState: LazyListState?, actions: @Composable () -> Unit = {},
                           refreshing: Boolean = false, onRefresh: (() -> Unit)? = null, content: @Composable (PaddingValues) -> Unit) {
    val appActions = LocalAppActions.current
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val showTitle by remember(listState) { derivedStateOf { listState == null || listState.firstVisibleItemIndex > 0 } }
    val topBarScroll = remember(scrollBehavior) { TopBarScroll(scrollBehavior.nestedScrollConnection) }
    val focus = rememberScaffoldFocus()
    Scaffold(
            modifier = topBarScroll.scaffoldModifier,
            topBar = {
                TopAppBar(
                        modifier = focus.topBar,
                        title = {
                            AnimatedVisibility(showTitle, enter = fadeIn(), exit = fadeOut()) {
                                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        },
                        navigationIcon = {
                            IconButton(onClick = { appActions.back() }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") }
                        },
                        actions = { onRefresh?.let { RefreshButton(it) }; actions() },
                        // Transparent at rest: the header artwork's shadow reaches up under the bar.
                        colors = fadingTopAppBarColors(scrollBehavior, transparentAtRest = true),
                        scrollBehavior = scrollBehavior)
            },
            content = { padding ->
                ScaffoldFocusContent(focus, padding) {
                    // Focus moves (Play on opening, songs) scroll only to keep the item clear of the top bar.
                    BelowTopBarScrolling(padding.calculateTopPadding()) {
                        // Pull to refresh: server pages only (device music updates by itself).
                        CompositionLocalProvider(LocalTopBarScroll provides topBarScroll) { RefreshBox(refreshing, onRefresh ?: {}, Modifier.fillMaxSize(), enabled = onRefresh != null,
                                indicatorTop = padding.calculateTopPadding()) { content(padding.withPageBottom()) } }
                    }
                }
            })
}

private val HeaderArtShape = RoundedCornerShape(12.dp)

/** From this width the header (on TV) puts the artwork beside the details instead of above them. */
private val WideHeaderMinWidth = 600.dp

/**
 * Album / artist header, as in the web player on mobile: the artwork on a rounded square, then the
 * [kind] label, the title, a [subtitle] (tappable with [onSubtitleClick]), [pills] (year, genre...),
 * a [details] line (song count, length) and the [buttons] row. Centred under the artwork; on a wide
 * TV screen the details sit beside the artwork, aligned to its start, so the songs start higher up.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailHeader(
        artwork: @Composable (Modifier, androidx.compose.ui.graphics.Shape) -> Unit,
        kind: String,
        title: String,
        subtitle: String? = null,
        onSubtitleClick: (() -> Unit)? = null,
        pills: List<String> = emptyList(),
        details: String? = null,
        buttons: @Composable RowScope.() -> Unit,
) {
    // With a D-pad, focusing a header control (Play, the artist link) shows the whole header, artwork included.
    val bringIntoView = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val tv = rememberNoTouchscreen()
    BoxWithConstraints(Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView)
            .onFocusChanged { if (it.hasFocus) scope.launch { bringIntoView.bringIntoView() } }) {
        // TV only: phones and tablets keep the centred header at any width.
        val wide = tv && maxWidth >= WideHeaderMinWidth
        val details: @Composable (Alignment.Horizontal, TextAlign) -> Unit = { align, textAlign ->
            HeaderDetails(kind, title, subtitle, onSubtitleClick, pills, details, align, textAlign, buttons)
        }
        if (wide) {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                artwork(Modifier.size(200.dp).shadow(16.dp, HeaderArtShape), HeaderArtShape)
                Spacer(Modifier.width(28.dp))
                Box(Modifier.weight(1f)) { details(Alignment.Start, TextAlign.Start) }
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                artwork(Modifier.size(200.dp).shadow(16.dp, HeaderArtShape), HeaderArtShape)
                Spacer(Modifier.height(20.dp))
                details(Alignment.CenterHorizontally, TextAlign.Center)
            }
        }
    }
}

/** The header's text, pills and buttons, in a column aligned to [align]. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeaderDetails(
        kind: String,
        title: String,
        subtitle: String?,
        onSubtitleClick: (() -> Unit)?,
        pills: List<String>,
        details: String?,
        align: Alignment.Horizontal,
        textAlign: TextAlign,
        buttons: @Composable RowScope.() -> Unit,
) {
    Column(horizontalAlignment = align) {
        Text(kind.uppercase(), style = MaterialTheme.typography.labelMedium, letterSpacing = 1.5.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        Text(title, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Light, textAlign = textAlign,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        subtitle?.let {
            Spacer(Modifier.height(4.dp))
            Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = textAlign,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                    // Padded for its tap target; pulled back on wide headers so the text lines up with the title.
                    modifier = if (onSubtitleClick != null) Modifier
                            .then(if (align == Alignment.Start) Modifier.offset(x = (-4).dp) else Modifier)
                            .clip(MaterialTheme.shapes.small).clickable(onClick = onSubtitleClick).padding(horizontal = 4.dp)
                    else Modifier)
        }
        if (pills.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp, align),
                    verticalArrangement = Arrangement.spacedBy(6.dp)) {
                pills.forEach { pill ->
                    Text(pill.uppercase(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.background(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(4.dp))
                                    .padding(horizontal = 6.dp, vertical = 2.dp))
                }
            }
        }
        details?.let {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp, align), verticalAlignment = Alignment.CenterVertically,
                content = buttons)
    }
}

/** The header's Play and Shuffle buttons (pill-shaped, as in the web player). */
@Composable
private fun RowScope.HeaderPlayButtons(enabled: Boolean, onPlay: () -> Unit, onShuffle: () -> Unit) {
    // Takes D-pad focus when the page opens.
    Button(onClick = onPlay, enabled = enabled, shapes = ButtonDefaults.shapes(), modifier = Modifier.initialFocus()) {
        Icon(Icons.Default.PlayArrow, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("PLAY", letterSpacing = 1.sp)
    }
    OutlinedButton(onClick = onShuffle, enabled = enabled, shapes = ButtonDefaults.shapes()) {
        Icon(Icons.Default.Shuffle, contentDescription = null); Spacer(Modifier.width(6.dp)); Text("SHUFFLE", letterSpacing = 1.sp)
    }
}

/** Heart for a starred album / artist, in the Favorites pink when on. */
@Composable
private fun HeaderHeart(starred: Boolean, onToggle: () -> Unit) {
    val pink = if (isSystemInDarkTheme()) Section.FAVORITES.accent else Section.FAVORITES.lightInk
    IconButton(onClick = onToggle) {
        if (starred) Icon(Icons.Default.Favorite, contentDescription = "Remove from favorites", tint = pink)
        else Icon(Icons.Default.FavoriteBorder, contentDescription = "Add to favorites", tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun Loading() = Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() }

/** Songs, or a spinner while loading, or the music server error with a retry button. */
private fun LazyListScope.songsOrState(songs: List<Song>?, error: String?, onRetry: () -> Unit, content: LazyListScope.(List<Song>) -> Unit) {
    when {
        songs != null -> content(songs)
        error != null -> item {
            Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.Button(onClick = onRetry) { Text("Try again") }
            }
        }
        else -> item { Loading() }
    }
}

/** Play / Shuffle buttons for a song collection. */
@Composable
private fun PlayButtons(songs: List<Song>) {
    val actions = LocalAppActions.current
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Button(onClick = { actions.play(songs) }, enabled = songs.isNotEmpty(), modifier = Modifier.weight(1f)) {
            Icon(Icons.Default.PlayArrow, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Play")
        }
        OutlinedButton(onClick = { actions.shuffle(songs) }, enabled = songs.size > 1, modifier = Modifier.weight(1f)) {
            Icon(Icons.Default.Shuffle, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("Shuffle")
        }
    }
}

/** Overflow button opening the collection options menu (play next, queue, add to playlist...). */
@Composable
private fun CollectionMenuButton(title: String, songs: List<Song>, albumId: String? = null, pin: Pin? = null) {
    val actions = LocalAppActions.current
    val anchor = rememberOptionsAnchor()
    IconButton(onClick = anchor.open { actions.collectionOptions(title, songs, albumId = albumId, pin = pin) }, enabled = songs.isNotEmpty(), modifier = anchor.modifier) {
        Icon(Icons.Default.MoreVert, contentDescription = "More options")
    }
}

/** [onPlayed] runs when a song is started from the list (playlists record it for their "Recently played" sort). */
private fun LazyListScope.songItems(songs: List<Song>, currentId: Long?, playlist: Playlist? = null, showArtwork: Boolean = true,
                                    onPlayed: () -> Unit = {}) {
    items(songs, key = { if (playlist != null) "${it.playlistSongId}" else "${it.id}" }) { song ->
        val actions = LocalAppActions.current
        SongRow(song, onClick = { actions.play(songs, songs.indexOf(song)); onPlayed() }, onMore = { actions.songOptions(song, playlist) },
                isCurrent = song.id == currentId, showArtwork = showArtwork)
    }
}

@Composable
private fun AlbumsRow(albums: List<Album>) {
    val actions = LocalAppActions.current
    DefaultScrolling {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(albums, key = { it.id }) { album ->
                AlbumCard(album, onClick = { actions.openAlbum(album) }, onLongClick = { actions.albumOptions(album) },
                        onPlay = { actions.playAlbum(album) }, modifier = Modifier.width(150.dp))
            }
        }
    }
}

// ---------------- Album ----------------

@Composable
fun AlbumDetailScreen(albumId: Long, title: String, remoteId: String? = null, coverArt: String? = null) {
    val viewModel: AlbumDetailViewModel = koinViewModel(key = "album:$albumId") { parametersOf(albumId, remoteId) }
    // Server art: the cover art ID from the server's response (or the list it was opened from), which
    // changes when the artwork does; the album ID itself would keep showing a cached old image.
    val serverCoverArt by viewModel.coverArt.collectAsStateWithLifecycle()
    val artwork = remember(albumId, remoteId, serverCoverArt, coverArt) {
        if (remoteId != null) CoverArt(serverCoverArt ?: coverArt ?: remoteId) else AlbumArt(albumId)
    }
    ArtworkTint(rememberArtworkSeed(artwork)) { AlbumDetailContent(viewModel, artwork, albumId, title, remoteId) }
}

@Composable
private fun AlbumDetailContent(viewModel: AlbumDetailViewModel, artwork: Any, albumId: Long, title: String, remoteId: String?) {
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val providerSongs by viewModel.providerSongs.collectAsStateWithLifecycle()
    val missingSongs by viewModel.missingSongs.collectAsStateWithLifecycle()
    val addedToLibrary by viewModel.addedToLibrary.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val genre by viewModel.genre.collectAsStateWithLifecycle()
    val starred by viewModel.starred.collectAsStateWithLifecycle()
    val sort by SortSettings.albumSongs.state.collectAsStateWithLifecycle()
    val currentId = rememberCurrentSongId()
    val actions = LocalAppActions.current
    val listState = rememberLazyListState()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val pins = koinInject<LibraryPins>()
    HeaderScaffold(title, listState, actions = {
        if (remoteId != null) DownloadButton(songs.orEmpty())
        SortMenu(SortSettings.albumSongs.group(SongSortOptions, sort))
        // Pinning keeps the album's current details (the server's cover art ID changes with the artwork).
        val pin = songs?.firstOrNull()?.let { first ->
            Pin.of(Album(albumId, title, first.artistName, songs.orEmpty().firstNotNullOfOrNull { it.year.takeIf { y -> y > 0 } } ?: 0, 0,
                    remoteId, (artwork as? CoverArt)?.id))
        }
        LaunchedEffect(pin) { pin?.let(pins::update) }
        CollectionMenuButton(title, songs.orEmpty(), albumId = remoteId, pin = pin)
    }, refreshing = refreshing, onRefresh = if (remoteId != null) viewModel::refresh else null) { padding ->
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = padding) {
            item(key = "header") {
                val list = songs.orEmpty()
                val first = list.firstOrNull()
                val year = list.firstNotNullOfOrNull { it.year.takeIf { y -> y > 0 } }
                DetailHeader(
                        artwork = { modifier, shape ->
                            if (remoteId != null) ArtworkImage(artwork, Icons.Default.Album, modifier, shape)
                            else AlbumArtwork(albumId, modifier, shape)
                        },
                        kind = "Album",
                        title = title,
                        subtitle = first?.artistName,
                        onSubtitleClick = first?.let { { actions.openArtist(it) } },
                        pills = listOfNotNull(year?.toString(), genre),
                        details = songs?.let { "${songCount(it.size)} • ${formatDuration(it.sumOf { s -> s.duration })}" }) {
                    HeaderPlayButtons(list.isNotEmpty(), onPlay = { actions.play(list, openPlayer = true) },
                            onShuffle = { actions.shuffle(list, openPlayer = true) })
                    if (remoteId != null && missingSongs.isNotEmpty()) AddToLibraryButton(remoteId, title, missingSongs, addedToLibrary)
                    if (remoteId != null) HeaderHeart(starred, viewModel::toggleStar)
                }
            }
            songsOrState(songs, error, viewModel::retry) { songItems(it, currentId, showArtwork = false) }
            if (providerSongs.isNotEmpty()) providerSongItems(providerSongs, currentId, showArtwork = false)
        }
    }
}

/**
 * "Add to library" for an album with streaming-provider tracks (Octo-Fiesta): has the server
 * download them. Shows a check once requested (the server reports no progress).
 */
@Composable
private fun AddToLibraryButton(albumId: String, title: String, missing: List<Song>, added: Boolean) {
    val actions = LocalAppActions.current
    IconButton(onClick = { actions.addAlbumToLibrary(albumId, title, missing) }, enabled = !added) {
        if (added) Icon(Icons.Default.LibraryAddCheck, contentDescription = "Added to library")
        else Icon(Icons.Default.LibraryAdd, contentDescription = "Add to library")
    }
}

/**
 * Streaming-provider songs (Octo-Fiesta) next to library ones. Tapping one plays only it: playing
 * makes the server download the song, so queueing its neighbours would download them too.
 */
private fun LazyListScope.providerSongItems(songs: List<Song>, currentId: Long?, showArtwork: Boolean = true) {
    val provider = externalProvider(songs.first().remoteId) ?: "the streaming service"
    item(key = "provider-header") {
        SectionHeader("Not in your library")
        Text("From $provider. Playing a song adds it to your server.", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp))
    }
    items(songs, key = { "provider-${it.id}" }) { song ->
        val actions = LocalAppActions.current
        SongRow(song, onClick = { actions.play(listOf(song)) }, onMore = { actions.songOptions(song) },
                isCurrent = song.id == currentId, showArtwork = showArtwork)
    }
}

// ---------------- Artist ----------------

@Composable
fun ArtistDetailScreen(artistId: Long, name: String, remoteId: String? = null, coverArt: String? = null) {
    val viewModel: ArtistDetailViewModel = koinViewModel(key = "artist:$artistId") { parametersOf(artistId, name, remoteId) }
    // As for albums: the server's current cover art ID, not the artist ID (a stale cached image).
    val serverCoverArt by viewModel.coverArt.collectAsStateWithLifecycle()
    val currentCoverArt = serverCoverArt ?: coverArt
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val imageVersion by viewModel.imageVersion.collectAsStateWithLifecycle()
    // The artist's image: the server's, or the stored one (checked off the main thread), else their first album's art.
    val artwork by produceState<Any?>(null, remoteId, currentCoverArt, imageVersion, albums.firstOrNull()?.id) {
        value = remoteId?.let { CoverArt(currentCoverArt ?: it) }
                ?: withContext(Dispatchers.IO) { artistImageFile(artistId).takeIf { it.exists() } }
                ?: albums.firstOrNull()?.let { AlbumArt(it.id) }
    }
    // imageVersion: a replaced image file is the same File.
    ArtworkTint(rememberArtworkSeed(artwork, key = imageVersion)) { ArtistDetailContent(viewModel, artistId, name, remoteId, currentCoverArt) }
}

@Composable
private fun ArtistDetailContent(viewModel: ArtistDetailViewModel, artistId: Long, name: String, remoteId: String?, coverArt: String?) {
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val releases by viewModel.releases.collectAsStateWithLifecycle()
    val similar by viewModel.similar.collectAsStateWithLifecycle()
    val bio by viewModel.bio.collectAsStateWithLifecycle()
    val imageVersion by viewModel.imageVersion.collectAsStateWithLifecycle()
    val songSort by SortSettings.artistSongs.state.collectAsStateWithLifecycle()
    val albumSort by SortSettings.artistAlbums.state.collectAsStateWithLifecycle()
    val currentId = rememberCurrentSongId()
    val context = LocalContext.current
    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let { viewModel.setImage(context, it) }
    }
    val starred by viewModel.starred.collectAsStateWithLifecycle()
    val actions = LocalAppActions.current
    val artist = Artist(artistId, name, remoteId, coverArt)
    val listState = rememberLazyListState()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()

    HeaderScaffold(name, listState, refreshing = refreshing, onRefresh = if (viewModel.isRemote) viewModel::refresh else null, actions = {
        // Server artists' songs are their top songs, in rank order.
        if (viewModel.isRemote) SortMenu(SortSettings.artistAlbums.group(AlbumSortOptions, albumSort))
        else SortMenu(SortSettings.artistAlbums.group(AlbumSortOptions, albumSort),
                SortSettings.artistSongs.group(SongSortOptions, songSort))
        val anchor = rememberOptionsAnchor()
        IconButton(modifier = anchor.modifier, onClick = anchor.open {
            if (viewModel.isRemote) actions.artistOptions(artist)
            // Device artists also get their image actions (server artists use the server's image).
            else actions.collectionOptions(name, songs.orEmpty(), extras = listOf(
                    OptionsExtra(Icons.Default.Image, "Choose image") {
                        pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    OptionsExtra(Icons.Default.HideImage, "Remove image") { viewModel.removeImage() }))
        }) { Icon(Icons.Default.MoreVert, contentDescription = "More options") }
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = padding) {
            item(key = "header") {
                val details = if (viewModel.isRemote) releases?.let { albumCount(it.libraryCount) }
                else songs?.let { "${songCount(it.size)} • ${albumCount(albums.size)}" }
                DetailHeader(
                        artwork = { modifier, shape ->
                            androidx.compose.runtime.key(imageVersion) { ArtistArtwork(artist, modifier, shape) }
                        },
                        kind = "Artist",
                        title = name,
                        pills = bio?.second.orEmpty().take(3),
                        details = details) {
                    // Server artists: their library songs, loaded when pressed (a request per album).
                    if (viewModel.isRemote) {
                        HeaderPlayButtons(releases != null, onPlay = { actions.playArtist(artist) }, onShuffle = { actions.shuffleArtist(artist) })
                        HeaderHeart(starred, viewModel::toggleStar)
                    } else {
                        val list = songs.orEmpty()
                        HeaderPlayButtons(list.isNotEmpty(), onPlay = { actions.play(list, openPlayer = true) },
                                onShuffle = { actions.shuffle(list, openPlayer = true) })
                    }
                }
                bio?.first?.let { BioText(it) }
            }
            if (viewModel.isRemote) serverArtistItems(releases, songs, similar, error, viewModel::retry, currentId)
            else {
                if (albums.isNotEmpty()) {
                    item { SectionHeader("Albums") }
                    item { AlbumsRow(albums) }
                }
                item { SectionHeader("Songs") }
                songsOrState(songs, error, viewModel::retry) { songItems(it, currentId) }
            }
        }
    }
}

/**
 * A server artist, as in the web player: top songs, the library's releases by kind, then the
 * streaming provider's (Octo-Fiesta), then similar artists.
 */
private fun LazyListScope.serverArtistItems(
        releases: ArtistReleases?, topSongs: List<Song>?, similar: List<Artist>, error: String?, onRetry: () -> Unit, currentId: Long?
) {
    if (releases == null) {
        songsOrState(null, error, onRetry) {}
        return
    }
    val (library, provider) = topSongs.orEmpty().partition { !it.isExternal }
    if (library.isNotEmpty()) {
        item(key = "top-header") { SectionHeader("Top songs") }
        songItems(library, currentId)
    }
    listOf("Albums" to releases.albums, "Singles & EPs" to releases.singles, "Appears on" to releases.appearsOn).forEach { (title, list) ->
        if (list.isNotEmpty()) {
            item(key = "header-$title") { SectionHeader(title) }
            item(key = "row-$title") { AlbumsRow(list) }
        }
    }
    if (releases.provider.isNotEmpty()) {
        item(key = "provider-albums-header") {
            SectionHeader("On ${releases.providerName ?: "streaming"}")
            val hidden = if (releases.hiddenCovers > 0) " Covers and karaoke versions are hidden." else ""
            Text("Not in your library. Playing adds songs to your server.$hidden", style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp).padding(bottom = 4.dp))
        }
        item(key = "provider-albums") { AlbumsRow(releases.provider) }
    }
    if (provider.isNotEmpty()) providerSongItems(provider, currentId)
    if (similar.isNotEmpty()) {
        item(key = "similar-header") { SectionHeader("Similar artists") }
        item(key = "similar") { ArtistsRow(similar) }
    }
    if (releases.libraryCount == 0 && releases.provider.isEmpty() && topSongs.isNullOrEmpty()) {
        item {
            Text("No albums on the server", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp))
        }
    }
}

@Composable
private fun ArtistsRow(artists: List<Artist>) {
    val actions = LocalAppActions.current
    DefaultScrolling {
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(artists, key = { it.id }) { artist ->
                ArtistCard(artist, onClick = { actions.openArtist(artist) }, onLongClick = { actions.artistOptions(artist) },
                        onPlay = { actions.playArtist(artist) }, modifier = Modifier.width(150.dp))
            }
        }
    }
}

/** Artist bio (HTML with a "read more" link), collapsed to a few lines until tapped. */
@Composable
private fun BioText(html: String) {
    var expanded by remember { mutableStateOf(false) }
    val text = remember(html) { AnnotatedString.fromHtml(html.replace("\n", "<br>")) }
    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp).animateContentSize().clickable { expanded = !expanded }) {
        Text("About", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(4.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, maxLines = if (expanded) Int.MAX_VALUE else 4,
                overflow = TextOverflow.Ellipsis, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---------------- Genre ----------------

@Composable
fun GenreDetailScreen(genreId: Long, name: String, remote: Boolean = false) {
    val viewModel: GenreDetailViewModel = koinViewModel(key = "genre:$genreId") { parametersOf(genreId, name, remote) }
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val albums by viewModel.albums.collectAsStateWithLifecycle()
    val songSort by SortSettings.genreSongs.state.collectAsStateWithLifecycle()
    val albumSort by SortSettings.genreAlbums.state.collectAsStateWithLifecycle()
    val currentId = rememberCurrentSongId()
    val actions = LocalAppActions.current
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    HeaderScaffold(name, listState = null, refreshing = refreshing, onRefresh = if (remote) viewModel::refresh else null, actions = {
        SortMenu(SortSettings.genreAlbums.group(AlbumSortOptions, albumSort),
                SortSettings.genreSongs.group(SongSortOptions, songSort))
        CollectionMenuButton(name, songs.orEmpty())
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            item {
                val list = songs.orEmpty()
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) {
                    HeaderPlayButtons(list.isNotEmpty(), onPlay = { actions.play(list) }, onShuffle = { actions.shuffle(list) })
                }
            }
            if (albums.isNotEmpty()) {
                item { SectionHeader("Albums") }
                item { AlbumsRow(albums) }
            }
            item { SectionHeader("Songs") }
            songsOrState(songs, error, viewModel::retry) { songItems(it, currentId) }
        }
    }
}

// ---------------- Playlist ----------------

@Composable
fun PlaylistDetailScreen(playlistId: Long, type: Int, title: String, remoteId: String? = null, readonly: Boolean = false, coverArt: String? = null) {
    val viewModel: PlaylistDetailViewModel = koinViewModel(key = "playlist:$type:$playlistId") { parametersOf(playlistId, type, remoteId) }
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    // Header art: the server playlist's cover (by its cover art ID, which changes with the artwork), else its first song's artwork.
    // Favorites keeps the Favorites pink (and its heart) instead of taking its first song's colours.
    if (type == Playlist.FAVORITES) {
        SectionTheme(Section.FAVORITES) { SharePageColors(); PlaylistDetailContent(viewModel, null, playlistId, type, title, remoteId, readonly) }
        return
    }
    val artwork = remoteId?.let { CoverArt(coverArt ?: it) } ?: songs?.firstOrNull()?.artworkData()
    ArtworkTint(rememberArtworkSeed(artwork)) { PlaylistDetailContent(viewModel, artwork, playlistId, type, title, remoteId, readonly) }
}

@Composable
private fun PlaylistDetailContent(viewModel: PlaylistDetailViewModel, artwork: Any?, playlistId: Long, type: Int, title: String, remoteId: String?, readonly: Boolean) {
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val error by viewModel.error.collectAsStateWithLifecycle()
    val actions = LocalAppActions.current
    val currentId = rememberCurrentSongId()
    val playlist = remember(playlistId, type, title) { Playlist(type, playlistId, title, remoteId, readonly) }
    // Editable: device user playlists, and server playlists the server lets us change.
    val isUser = type == Playlist.USER && !readonly
    val listState = rememberLazyListState()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    // Server playlists and the server's Favorites (stars); Downloads and device playlists are on the device.
    val fromServer = remoteId != null || (type == Playlist.FAVORITES && actions.isServer)

    HeaderScaffold(title, listState, refreshing = refreshing, onRefresh = if (fromServer) viewModel::refresh else null, actions = {
        // Picking from the device library only fits device playlists; server playlists get songs via "Add to playlist".
        if (isUser && remoteId == null) IconButton(onClick = { actions.openPlaylistAddSongs(playlist) }) { Icon(Icons.Default.Add, contentDescription = "Add songs") }
        // Server playlists download for offline listening; the Downloads list offers removing them all.
        if (type == Playlist.FAVORITES) {
            val sort by SortSettings.favoriteSongs.state.collectAsStateWithLifecycle()
            SortMenu(SortSettings.favoriteSongs.group(SongSortOptions, sort))
        }
        if (remoteId != null || type == Playlist.DOWNLOADS || (type == Playlist.FAVORITES && actions.isServer))
            DownloadButton(songs.orEmpty(), title, DownloadRepository.autoDownloadKey(playlist).takeIf { actions.isServer })
        val anchor = rememberOptionsAnchor()
        IconButton(onClick = anchor.open { actions.playlistPageOptions(playlist, songs.orEmpty()) }, modifier = anchor.modifier) {
            Icon(Icons.Default.MoreVert, contentDescription = "More options")
        }
    }) { padding ->
        val list = songs
        val header: @Composable (List<Song>) -> Unit = { shown ->
            DetailHeader(
                    artwork = { modifier, shape ->
                        if (artwork != null) ArtworkImage(artwork, playlist.icon, modifier, shape)
                        else Box(modifier.background(MaterialTheme.colorScheme.secondaryContainer, shape), contentAlignment = Alignment.Center) {
                            Icon(playlist.icon, contentDescription = null, modifier = Modifier.size(72.dp),
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer)
                        }
                    },
                    // Device smart playlists (recently added / played...), Downloads and read-only server playlists.
                    kind = if (type == Playlist.USER && !readonly) "Playlist" else "Smart playlist",
                    title = title,
                    pills = listOfNotNull("Read-only".takeIf { readonly && remoteId != null }),
                    details = list?.let { "${songCount(shown.size)} • ${formatDuration(shown.sumOf { it.duration })}" }) {
                HeaderPlayButtons(shown.isNotEmpty(),
                        onPlay = { actions.play(shown); PlaylistPlays.record(playlist) },
                        onShuffle = { actions.shuffle(shown); PlaylistPlays.record(playlist) })
            }
        }
        if (list != null && list.isNotEmpty() && isUser) {
            ReorderablePlaylist(list, playlist, viewModel, currentId, padding, listState, header)
            return@HeaderScaffold
        }
        LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = padding) {
            item(key = "header") { header(list.orEmpty()) }
            when {
                list == null -> songsOrState(null, error, viewModel::retry) {}
                list.isEmpty() -> item {
                    Text(when {
                        type == Playlist.DOWNLOADS -> "Downloaded songs appear here. Download songs, albums and playlists from their options."
                        type == Playlist.FAVORITES -> "Songs you favorite appear here"
                        remoteId != null -> "Add songs with \"Add to playlist\" in a song's options"
                        isUser -> "Add songs with the + button"
                        else -> "Nothing here yet"
                    }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 24.dp))
                }
                else -> songItems(list, currentId) { PlaylistPlays.record(playlist) }
            }
        }
    }
}

/** User playlist with drag handles below the [header]; the new order is saved when a drag ends. */
@Composable
private fun ReorderablePlaylist(songs: List<Song>, playlist: Playlist, viewModel: PlaylistDetailViewModel, currentId: Long?, padding: PaddingValues,
                                listState: LazyListState, header: @Composable (List<Song>) -> Unit) {
    val actions = LocalAppActions.current
    val items = remember { mutableStateListOf<Song>() }
    var dragFrom by remember { mutableIntStateOf(-1) }
    LaunchedEffect(songs) { if (dragFrom < 0) { items.clear(); items.addAll(songs) } }
    val headerCount = 1
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        val f = from.index - headerCount
        val t = to.index - headerCount
        if (f in items.indices && t in items.indices) items.add(t, items.removeAt(f))
    }
    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = padding) {
        item(key = "header") { header(items) }
        items(items, key = { it.playlistSongId }) { song ->
            ReorderableItem(reorderState, key = song.playlistSongId) { _ ->
                SongRow(song,
                        onClick = { actions.play(items.toList(), items.indexOf(song)); PlaylistPlays.record(playlist) },
                        onMore = { actions.songOptions(song, playlist) },
                        isCurrent = song.id == currentId,
                        // The handle is on the left, away from the options button and the right-hand scrolling thumb.
                        leading = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = {}, modifier = Modifier.draggableHandle(
                                        onDragStarted = { dragFrom = items.indexOf(song) },
                                        onDragStopped = {
                                            val to = items.indexOf(song)
                                            if (dragFrom >= 0 && to != dragFrom) viewModel.move(dragFrom, to)
                                            dragFrom = -1
                                        })) {
                                    Icon(Icons.Default.DragHandle, contentDescription = "Reorder")
                                }
                                SongArtwork(song, Modifier.size(48.dp))
                            }
                        })
            }
        }
    }
}

@Composable
fun PlaylistAddSongsScreen(playlistId: Long, title: String) {
    val viewModel: PlaylistAddSongsViewModel = koinViewModel(key = "add:$playlistId") { parametersOf(playlistId) }
    val songs by viewModel.songs.collectAsStateWithLifecycle()
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    DetailScaffold("Add to $title") { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = padding) {
            items(songs, key = { it.id }) { song ->
                ListItem(
                        onClick = { viewModel.toggle(song) },
                        leadingContent = { xyz.udesh.coffeemusic.ui.compose.components.SongArtwork(song, Modifier.size(48.dp)) },
                        supportingContent = { Text(song.artistName, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        trailingContent = { Checkbox(checked = song.id in selected, onCheckedChange = { viewModel.toggle(song) }) }) { Text(song.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/** A one-line problem with the music server, with a retry. */
@Composable
fun ServerNotice(message: String, onRetry: () -> Unit) {
    ListItem(
            leadingContent = { Icon(Icons.Default.CloudOff, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            trailingContent = { androidx.compose.material3.TextButton(onClick = onRetry) { Text("Retry") } }) { Text(message, style = MaterialTheme.typography.bodyMedium) }
}
