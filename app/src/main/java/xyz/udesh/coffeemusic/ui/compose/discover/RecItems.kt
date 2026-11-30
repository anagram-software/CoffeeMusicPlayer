package xyz.udesh.coffeemusic.ui.compose.discover

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.LibraryAdd
import androidx.compose.material.icons.filled.LibraryAddCheck
import androidx.compose.material.icons.automirrored.filled.PlaylistAddCheck
import androidx.compose.ui.graphics.vector.ImageVector
import kotlinx.coroutines.flow.StateFlow
import xyz.udesh.coffeemusic.data.recs.RecAdditions
import xyz.udesh.coffeemusic.data.subsonic.isExternal
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbDown
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.TextButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import xyz.udesh.coffeemusic.data.recs.CoffeeRecs
import xyz.udesh.coffeemusic.data.recs.RecItem
import xyz.udesh.coffeemusic.data.recs.RecsException
import xyz.udesh.coffeemusic.data.recs.formatPartialDate
import xyz.udesh.coffeemusic.data.recs.resizedArtistImage
import xyz.udesh.coffeemusic.data.subsonic.SubsonicException
import xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository
import xyz.udesh.coffeemusic.ui.compose.AppActions
import xyz.udesh.coffeemusic.ui.compose.LocalAppActions
import xyz.udesh.coffeemusic.ui.compose.OptionsExtra
import xyz.udesh.coffeemusic.ui.compose.components.ArtworkImage
import xyz.udesh.coffeemusic.ui.compose.components.MediaCard
import xyz.udesh.coffeemusic.ui.compose.components.PageLoadingIndicator
import xyz.udesh.coffeemusic.ui.compose.components.formatDuration
import xyz.udesh.coffeemusic.ui.compose.components.rememberOptionsAnchor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * Opening, playing and rating recommendations. Each is looked up on the music server first
 * (library, then the streaming provider through Octo-Fiesta); [busy] is the MBID being looked up.
 */
@Stable
class RecActions(
        private val context: Context,
        private val app: AppActions,
        private val recs: CoffeeRecs,
        private val subsonic: SubsonicRepository,
        private val scope: CoroutineScope,
) {
    var busy by mutableStateOf<String?>(null)
        private set

    private fun run(item: RecItem, block: suspend () -> Unit) {
        if (busy != null) return
        busy = item.mbid
        scope.launch {
            try {
                block()
            } catch (e: SubsonicException) {
                app.message(e.message ?: "Couldn't reach the music server")
            } finally {
                busy = null
            }
        }
    }

    private fun notFound(item: RecItem) = app.message("Couldn't find “${item.name}” on your server")

    fun openArtist(item: RecItem) = run(item) { recs.resolveArtist(item)?.let(app::openArtist) ?: notFound(item) }

    fun openAlbum(item: RecItem) = run(item) { recs.resolveAlbum(item)?.let(app::openAlbum) ?: notFound(item) }

    fun playAlbum(item: RecItem) = run(item) {
        val id = recs.resolveAlbum(item)?.remoteId ?: return@run notFound(item)
        app.play(subsonic.albumSongs(id), openPlayer = true)
    }

    /** Plays only this song: queueing others would make Octo-Fiesta download each of them. */
    fun playSong(item: RecItem) = run(item) {
        recs.resolveSong(item)?.let { app.play(listOf(it)) } ?: notFound(item)
    }

    /** Songs added from Discover to the library or a playlist, shown on their rows. */
    val additions: StateFlow<RecAdditions> get() = recs.additions

    /** Shown songs found on the server: MBID -> in the library. */
    val songsInLibrary: StateFlow<Map<String, Boolean>> get() = recs.songsInLibrary

    suspend fun checkSongInLibrary(item: RecItem) = recs.checkSongInLibrary(item)

    /** Opens the add-to-playlist dialog for the song as found on the server (library or provider). */
    fun addSongToPlaylist(item: RecItem) = run(item) {
        recs.resolveSong(item)?.let { song -> app.addToPlaylist(listOf(song)) { recs.markAddedToPlaylist(item, it) } } ?: notFound(item)
    }

    /** Has the server (Octo-Fiesta) download a provider song into the library. */
    fun addSongToLibrary(item: RecItem) = run(item) {
        val song = recs.resolveSong(item) ?: return@run notFound(item)
        if (!song.isExternal) {
            return@run app.message("“${song.title}” is already in your library")
        }
        subsonic.addSongsToLibrary(listOf(song))
        recs.markAddedToLibrary(item)
        app.message("Adding “${song.title}” to your library. It'll appear once the server has downloaded it.")
    }

    fun toggleLike(item: RecItem) = scope.launch {
        try {
            if (recs.toggleLike(item)) app.message("Liked “${item.name}”. Recommendations will lean towards it.")
        } catch (e: RecsException) {
            app.message(e.message ?: "Couldn't reach Coffee Recs")
        }
    }

    /** Hides it from every list (and an artist's albums and songs), with Undo. */
    fun dismiss(item: RecItem) = scope.launch {
        try {
            recs.dismiss(item)
        } catch (e: RecsException) {
            app.message(e.message ?: "Couldn't reach Coffee Recs")
            return@launch
        }
        val text = if (item.kind == "artist") "Hid ${item.name} and their albums and songs" else "Hid “${item.name}”"
        if (app.snackbar.showSnackbar(text, actionLabel = "Undo", duration = SnackbarDuration.Short) == SnackbarResult.ActionPerformed) {
            try {
                recs.undoDismiss(item)
            } catch (e: RecsException) {
                app.message(e.message ?: "Couldn't reach Coffee Recs")
            }
        }
    }

    fun openInMusicBrainz(item: RecItem) {
        if (item.musicBrainzUrl.isNotEmpty()) runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, item.musicBrainzUrl.toUri()).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    /** The item's options menu: for songs, add to a playlist or the library; then rating, then MusicBrainz. */
    fun options(item: RecItem, liked: Boolean) = app.customOptions(listOfNotNull(
            if (item.kind != "recording") null else listOfNotNull(
                    OptionsExtra(Icons.AutoMirrored.Filled.PlaylistAdd, "Add to playlist") { addSongToPlaylist(item) },
                    // Not for songs the service already knows are in the library, or that were added.
                    if (item.subsonicId != null || item.mbid in recs.additions.value.library || recs.songsInLibrary.value[item.mbid] == true) null
                    else OptionsExtra(Icons.Default.LibraryAdd, "Add to library") { addSongToLibrary(item) }),
            listOf(
                    if (liked) OptionsExtra(Icons.Filled.ThumbUp, "Remove like") { toggleLike(item) }
                    else OptionsExtra(Icons.Outlined.ThumbUp, "More like this") { toggleLike(item) },
                    OptionsExtra(Icons.Outlined.ThumbDown, "Not interested") { dismiss(item) }),
            listOf(OptionsExtra(Icons.AutoMirrored.Filled.OpenInNew, "Open in MusicBrainz") { openInMusicBrainz(item) })))
}

@Composable
fun rememberRecActions(): RecActions {
    val context = LocalContext.current
    val app = LocalAppActions.current
    val recs: CoffeeRecs = koinInject()
    val subsonic: SubsonicRepository = koinInject()
    val scope = rememberCoroutineScope()
    return remember(app) { RecActions(context, app, recs, subsonic, scope) }
}

/** Liked MBIDs, for the menus. */
@Composable
fun rememberLiked(): Set<String> {
    val recs: CoffeeRecs = koinInject()
    val flow = remember(recs) { recs.likedFlow() }
    return flow.collectAsStateWithLifecycle(emptySet()).value
}

/** A spinner over artwork while the item is looked up on the server. */
@Composable
private fun BusyOverlay(visible: Boolean, shape: Shape = RectangleShape, size: Dp = 40.dp) {
    if (visible) Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.45f), shape), contentAlignment = Alignment.Center) {
        PageLoadingIndicator(Modifier.size(size))
    }
}

/** An album or new release: art card (opens it on the server; ▶ plays it). [showDate]: the full release date instead of the year. */
@Composable
fun RecReleaseCard(item: RecItem, actions: RecActions, liked: Boolean, showDate: Boolean, modifier: Modifier = Modifier) {
    val date = if (showDate) formatPartialDate(item.firstReleaseDate) else item.firstReleaseDate?.take(4)
    val subtitle = listOfNotNull(item.artists.joinToString(", ").ifEmpty { null }, date).joinToString(" • ")
    MediaCard(item.name, subtitle,
            onClick = { actions.openAlbum(item) },
            onLongClick = { actions.options(item, liked) },
            onPlay = { actions.playAlbum(item) },
            artwork = { m ->
                Box(m) {
                    ArtworkImage(item.coverUrl, Icons.Default.Album, Modifier.fillMaxSize(), MaterialTheme.shapes.extraSmall)
                    if (item.upcoming == true) {
                        Text("UPCOMING", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.align(Alignment.TopStart).padding(8.dp)
                                        .background(MaterialTheme.colorScheme.primary, MaterialTheme.shapes.extraSmall)
                                        .padding(horizontal = 6.dp, vertical = 2.dp))
                    }
                    BusyOverlay(actions.busy == item.mbid)
                }
            },
            modifier = modifier, tintKey = item.coverUrl)
}

/** A recommended artist: round picture, name and why. Opens the artist on the server. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RecArtistCard(item: RecItem, actions: RecActions, liked: Boolean, modifier: Modifier = Modifier) {
    val anchor = rememberOptionsAnchor()
    Column(modifier.then(anchor.modifier)
            .combinedClickable(onClick = { actions.openArtist(item) }, onLongClick = anchor.openAtTouch { actions.options(item, liked) }),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(1f)) {
            ArtworkImage(item.coverUrl?.let { resizedArtistImage(it, 300) }, Icons.Default.Person, Modifier.fillMaxSize(), CircleShape)
            BusyOverlay(actions.busy == item.mbid, CircleShape)
        }
        Text(item.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp))
        item.reasonText.takeIf { it.isNotEmpty() }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        }
    }
}

/** A recommended artist as a list row (the full list). */
@Composable
fun RecArtistRow(item: RecItem, actions: RecActions, liked: Boolean) {
    RecRow(item, actions, liked, onClick = { actions.openArtist(item) },
            leading = {
                Box(Modifier.size(48.dp)) {
                    ArtworkImage(item.coverUrl?.let { resizedArtistImage(it, 144) }, Icons.Default.Person, Modifier.fillMaxSize(), CircleShape)
                    BusyOverlay(actions.busy == item.mbid, CircleShape, 32.dp)
                }
            },
            supporting = item.reasonText.ifEmpty { null })
}

/** A recommended song: tap plays it (just it). */
@Composable
fun RecSongRow(item: RecItem, actions: RecActions, liked: Boolean, showDate: Boolean = false) {
    val details = listOfNotNull(item.artists.joinToString(", ").ifEmpty { null }, item.releaseName).joinToString(" • ")
    // [showDate]: the release date leads the reason line ("20 Nov 2026 · You have X").
    val reason = listOfNotNull(if (showDate) formatPartialDate(item.firstReleaseDate) else null,
            item.reasonText.ifEmpty { null }).joinToString(" · ")
    RecRow(item, actions, liked, onClick = { actions.playSong(item) },
            leading = {
                Box(Modifier.size(48.dp)) {
                    ArtworkImage(item.coverUrl, Icons.Default.MusicNote, Modifier.fillMaxSize(), MaterialTheme.shapes.small)
                    BusyOverlay(actions.busy == item.mbid, MaterialTheme.shapes.small, 32.dp)
                }
            },
            supporting = details.ifEmpty { null },
            reason = reason.ifEmpty { null },
            status = { RecSongStatusIcons(item, actions) },
            trailingText = item.lengthMs?.takeIf { it > 0 }?.let(::formatDuration))
}

@Composable
private fun RecRow(item: RecItem, actions: RecActions, liked: Boolean, onClick: () -> Unit, leading: @Composable () -> Unit,
                   supporting: String?, reason: String? = null, status: (@Composable () -> Unit)? = null,
                   trailingText: String? = null) {
    val rowAnchor = rememberOptionsAnchor()
    val buttonAnchor = rememberOptionsAnchor()
    val menu = { actions.options(item, liked) }
    ListItem(
            onClick = onClick,
            onLongClick = rowAnchor.openAtTouch(menu),
            modifier = rowAnchor.modifier,
            // Three-line rows would otherwise put the artwork and trailing content at the top.
            verticalAlignment = Alignment.CenterVertically,
            leadingContent = leading,
            supportingContent = if (supporting == null && reason == null && status == null) null else {
                {
                    Column {
                        supporting?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        // [status]: icons leading the reason line (before the release date).
                        if (reason != null || status != null) Row(verticalAlignment = Alignment.CenterVertically) {
                            status?.invoke()
                            reason?.let { Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodySmall) }
                        }
                    }
                }
            },
            trailingContent = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    trailingText?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                    IconButton(onClick = buttonAnchor.open(menu), modifier = buttonAnchor.modifier) {
                        Icon(Icons.Default.MoreVert, contentDescription = "Options for ${item.name}")
                    }
                }
            }) {
        Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/**
 * Icons for where a recommended song already is, leading its reason line: in the library (found there
 * on the server, the service says so, or added from Discover: a provider song takes a while to download)
 * and in a playlist it was added to from Discover. Nothing otherwise.
 */
@Composable
private fun RecSongStatusIcons(item: RecItem, actions: RecActions) {
    val additions by actions.additions.collectAsStateWithLifecycle()
    val inLibrary by actions.songsInLibrary.collectAsStateWithLifecycle()
    LaunchedEffect(item.mbid) { actions.checkSongInLibrary(item) }
    val library = when {
        item.subsonicId != null || inLibrary[item.mbid] == true -> "In your library"
        item.mbid in additions.library -> "Added to library"
        else -> null
    }
    val playlists = additions.playlists[item.mbid].orEmpty()
    val playlist = when (playlists.size) {
        0 -> null
        1 -> "In ${playlists[0]}"
        else -> "In ${playlists.size} playlists"
    }
    library?.let { StatusIcon(Icons.Default.LibraryAddCheck, it) }
    playlist?.let { StatusIcon(Icons.AutoMirrored.Filled.PlaylistAddCheck, it) }
}

@Composable
private fun StatusIcon(icon: ImageVector, description: String) {
    Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(end = 4.dp).size(14.dp))
}

/** The Discover page's prompt until Coffee Recs is set up; [onHidePage] turns the page off for those who don't use it. */
@Composable
fun RecsSetupPrompt(onOpenSettings: () -> Unit, onHidePage: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize().padding(32.dp), verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Explore, contentDescription = null,
                modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Discover new music", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text("Artists, albums, new releases and songs picked from your library by Coffee Recs, a recommendation service built on " +
                "MusicBrainz. It signs in with your music server login: turn it on in Settings to start.",
                textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onOpenSettings, shapes = ButtonDefaults.shapes()) { Text("Set up recommendations") }
        TextButton(onClick = onHidePage, shapes = ButtonDefaults.shapes()) { Text("Dismiss Discover page") }
    }
}
