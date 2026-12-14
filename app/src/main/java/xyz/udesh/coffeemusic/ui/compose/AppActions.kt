package xyz.udesh.coffeemusic.ui.compose

import xyz.udesh.coffeemusic.data.Pin
import xyz.udesh.coffeemusic.ui.compose.components.hasNoTouchscreen
import android.content.Context
import android.content.Intent
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import xyz.udesh.coffeemusic.ui.compose.components.OptionsAnchor
import androidx.navigation.NavController
import xyz.udesh.coffeemusic.data.DataRepository
import xyz.udesh.coffeemusic.data.MediaRepository
import xyz.udesh.coffeemusic.data.download.DownloadRepository
import xyz.udesh.coffeemusic.data.subsonic.SubsonicException
import xyz.udesh.coffeemusic.data.subsonic.externalProvider
import xyz.udesh.coffeemusic.data.subsonic.isExternal
import xyz.udesh.coffeemusic.ui.compose.library.LibraryCategory
import xyz.udesh.coffeemusic.utils.PlaylistPlays
import xyz.udesh.coffeemusic.utils.ProcessLifecycleScope
import xyz.udesh.coffeemusic.ui.compose.navigation.LibraryCategoryRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.DiscoverCategoryRoute
import xyz.udesh.coffeemusic.data.recs.RecCategory
import xyz.udesh.coffeemusic.ui.compose.components.songCount
import xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository
import xyz.udesh.coffeemusic.extensions.connectedPlayer
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.model.Artist
import xyz.udesh.coffeemusic.model.Genre
import xyz.udesh.coffeemusic.model.Playlist
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.ui.compose.navigation.AlbumRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.ArtistRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.EditorRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.GenreRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.PlaylistAddSongsRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.PlaylistRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.SettingsRoute
import xyz.udesh.coffeemusic.utils.MediaAccess
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import xyz.udesh.coffeemusic.ui.compose.components.SortSettings
import xyz.udesh.coffeemusic.ui.compose.components.sortedSongs

/** What an options menu is for. */
sealed interface OptionsTarget {
    /** [extras]: page-specific actions, shown as the menu's last group (the full player's "Share as story"). */
    data class ForSong(val song: Song, val playlist: Playlist? = null, val extras: List<OptionsExtra> = emptyList()) : OptionsTarget
    /**
     * [playlist]: a user playlist, offering rename and delete ([fromPlaylistPage]: deleting leaves its page).
     * [extras]: page-specific actions, shown as the menu's last group (an artist's image, for example).
     */
    data class ForCollection(val title: String, val songs: List<Song>, val playlist: Playlist? = null,
                             val extras: List<OptionsExtra> = emptyList(), val fromPlaylistPage: Boolean = false,
                             /** A server album's ID: "Add to library" for its provider songs goes through it. */
                             val albumId: String? = null,
                             /** An album or playlist that can be pinned to the Library page. */
                             val pin: Pin? = null) : OptionsTarget
    /** A menu of its own actions, in groups (for items that aren't songs, such as recommendations). */
    data class Custom(val groups: List<List<OptionsExtra>>) : OptionsTarget
}

/** A page-specific entry in an options menu. */
data class OptionsExtra(val icon: ImageVector, val label: String, val onClick: () -> Unit)

/** An open options menu, shown by the app scaffold at [anchor] (window coordinates; see [OptionsAnchor]). */
data class OptionsMenu(val target: OptionsTarget, val anchor: Rect)

/** A dialog shown by the app scaffold. */
sealed interface AppDialog {
    /** [onAdded] gets the playlist's name once the songs are in it (also through New playlist). */
    data class AddToPlaylist(val songs: List<Song>, val excludePlaylistId: Long? = null,
                             val onAdded: ((String) -> Unit)? = null) : AppDialog
    /** [onServer]: create it on the music server (the songs must be server songs). */
    data class NewPlaylist(val songs: List<Song>, val onServer: Boolean, val onAdded: ((String) -> Unit)? = null) : AppDialog
    data class RenamePlaylist(val playlist: Playlist) : AppDialog
    data class DeletePlaylist(val playlist: Playlist, val goBack: Boolean) : AppDialog
    /** Confirms removing the downloaded (or downloading) copies of [songs]. */
    data class RemoveDownloads(val songs: List<Song>) : AppDialog
    /** Downloads a playlist's [songs], offering to download songs added to it later too ([autoKey]). */
    data class DownloadPlaylist(val title: String, val songs: List<Song>, val autoKey: String) : AppDialog
    /**
     * A downloaded playlist's options: turn auto-download on or off ([auto]: it's on), or remove its
     * downloads (which also turns it off).
     */
    /** A story image of the playing [song] to save or share. */
    data class ShareStory(val song: Song) : AppDialog
    data class ManageAutoDownload(val title: String, val songs: List<Song>, val autoKey: String, val auto: Boolean) : AppDialog
}

/**
 * App-wide actions available to every screen through [LocalAppActions]: playback, navigation,
 * and the shared song/collection options and playlist dialogs.
 */
class AppActions(
        private val context: Context,
        /** The music source is the server (see MusicSourceStore); new playlists go there. */
        val isServer: Boolean,
        private val navController: NavController,
        private val scope: CoroutineScope,
        private val dataRepository: DataRepository,
        private val mediaRepository: MediaRepository,
        private val subsonic: SubsonicRepository,
        private val downloads: DownloadRepository,
        val snackbar: SnackbarHostState,
        /** Deletes songs from the device (asks for consent; implemented by the activity). */
        private val onDeleteSongs: (List<Song>) -> Unit,
        /** Expands or collapses the full player. */
        val setPlayerExpanded: (Boolean) -> Unit
) {
    var menu by mutableStateOf<OptionsMenu?>(null)
    /** Where the next options menu opens, set by [OptionsAnchor] just before the opening action runs. */
    internal var menuAnchor: Rect = Rect.Zero
    var dialog by mutableStateOf<AppDialog?>(null)

    // Playback
    /** TV: playing an album or artist opens the full player (phones and tablets stay on the page). */
    private val tv = context.hasNoTouchscreen()

    /** Plays [songs] from [index]; with [openPlayer] (albums and artists) the full player opens too, on TV only. */
    fun play(songs: List<Song>, index: Int = 0, openPlayer: Boolean = false) {
        if (songs.isEmpty()) return
        connectedPlayer()?.setQueue(songs, index, true)
        if (openPlayer && tv) setPlayerExpanded(true)
    }

    fun shuffle(songs: List<Song>, openPlayer: Boolean = false) = play(songs.shuffled(), openPlayer = openPlayer)

    // Offline downloads (music server songs only)
    fun download(songs: List<Song>) {
        val server = songs.filter { it.isRemote }
        if (server.isEmpty()) return
        // Counts only the songs that weren't downloaded (or downloading) already.
        val started = downloads.download(server)
        message(when (started) {
            0 -> if (server.size == 1) "Already downloaded" else "All songs are already downloaded"
            1 -> if (server.size == 1) "Downloading ${server[0].title}" else "Downloading 1 song"
            else -> "Downloading $started songs"
        })
    }

    /** A playlist's download button: asks whether to download its future songs too ([autoKey], when it can). */
    fun downloadPlaylist(title: String, songs: List<Song>, autoKey: String?) {
        if (autoKey == null) download(songs) else dialog = AppDialog.DownloadPlaylist(title, songs, autoKey)
    }

    fun applyDownloadPlaylist(dialog: AppDialog.DownloadPlaylist, auto: Boolean) {
        download(dialog.songs)
        if (auto) downloads.setAutoDownload(dialog.autoKey, true)
    }

    fun manageAutoDownload(title: String, songs: List<Song>, autoKey: String, auto: Boolean) {
        dialog = AppDialog.ManageAutoDownload(title, songs, autoKey, auto)
    }

    fun setAutoDownload(autoKey: String, enabled: Boolean) {
        downloads.setAutoDownload(autoKey, enabled)
        message(if (enabled) "New songs will download automatically" else "Stopped auto-downloading")
    }

    /** Removes the playlist's downloads and stops auto-downloading it (which would download them again). */
    fun removeAutoDownloads(songs: List<Song>, autoKey: String) {
        downloads.setAutoDownload(autoKey, false)
        downloads.remove(songs)
        message("Removed downloads")
    }

    /** Asks first when finished downloads would be deleted; stopping unfinished ones needs no confirmation. */
    fun removeDownloads(songs: List<Song>) {
        val done = downloads.downloadedIds.value
        if (songs.any { it.remoteId in done }) {
            dialog = AppDialog.RemoveDownloads(songs)
        } else {
            downloads.remove(songs)
            message("Stopped downloading")
        }
    }

    fun applyRemoveDownloads(songs: List<Song>) {
        downloads.remove(songs)
        message(if (songs.size == 1) "Removed download" else "Removed downloads")
    }

    fun queue(songs: List<Song>, next: Boolean) {
        if (songs.isEmpty()) return
        connectedPlayer()?.addToQueue(songs, next)
        message(if (next) "Playing next" else "Added to queue")
    }

    fun playAlbum(album: Album) = launch { play(albumSongs(album), openPlayer = true) }
    fun playArtist(artist: Artist) = launch { play(artistSongs(artist), openPlayer = true) }
    fun shuffleArtist(artist: Artist) = launch { shuffle(artistSongs(artist), openPlayer = true) }

    /** Has the server (Octo-Fiesta) download an album's streaming-provider tracks into the library. */
    fun addAlbumToLibrary(albumId: String, title: String, missing: List<Song>) = launch {
        if (missing.isEmpty()) return@launch
        subsonic.addAlbumToLibrary(albumId, missing)
        val provider = externalProvider(missing.first().remoteId) ?: "the streaming service"
        message("Adding \"$title\": downloading ${songCount(missing.size)} from $provider")
    }
    fun albumOptions(album: Album) = showMenu { OptionsTarget.ForCollection(album.title, albumSongs(album), albumId = album.remoteId, pin = Pin.of(album)) }
    fun artistOptions(artist: Artist) = showMenu { OptionsTarget.ForCollection(artist.name, artistSongs(artist)) }
    fun genreOptions(genre: Genre) = showMenu {
        OptionsTarget.ForCollection(genre.name, if (genre.remote) subsonic.genreSongs(genre.name) else mediaRepository.loadGenreSongs(genre.id))
    }
    fun playPlaylist(playlist: Playlist) = launch {
        play(playlistSongs(playlist))
        PlaylistPlays.record(playlist)
    }
    fun playlistOptions(playlist: Playlist) = showMenu {
        OptionsTarget.ForCollection(playlist.title, playlistSongs(playlist), playlist.takeIf { it.type == Playlist.USER }, pin = Pin.of(playlist))
    }

    /** Opens an options menu at the current [menuAnchor] (captured now, as loading the songs may take a moment). */
    private fun showMenu(target: suspend () -> OptionsTarget) {
        val anchor = menuAnchor
        launch { menu = OptionsMenu(target(), anchor) }
    }

    private suspend fun playlistSongs(playlist: Playlist): List<Song> = when {
        playlist.type == Playlist.FAVORITES && isServer -> subsonic.loadStarred().sortedSongs(SortSettings.favoriteSongs.state.value)
        playlist.type == Playlist.FAVORITES -> mediaRepository.loadPlaylistSongs(playlist.id, playlist.type).sortedSongs(SortSettings.favoriteSongs.state.value)
        playlist.type == Playlist.DOWNLOADS -> downloads.downloadedSongs.first()
        else -> playlist.remoteId?.let { subsonic.playlistSongs(it) } ?: mediaRepository.loadPlaylistSongs(playlist.id, playlist.type)
    }

    private suspend fun albumSongs(album: Album): List<Song> =
            album.remoteId?.let { subsonic.albumSongs(it) } ?: mediaRepository.loadAlbumSongs(album.id).sortedBy { it.track }

    private suspend fun artistSongs(artist: Artist): List<Song> =
            artist.remoteId?.let { subsonic.artistSongs(it) } ?: mediaRepository.loadArtistSongs(artist.id)

    /**
     * Runs [block], reporting music server failures as a message instead of crashing. [longRunning]
     * work (waiting for the server to download provider songs) outlives the screen.
     */
    private fun launch(longRunning: Boolean = false, block: suspend () -> Unit) = (if (longRunning) ProcessLifecycleScope else scope).launch {
        try {
            block()
        } catch (e: SubsonicException) {
            message(e.message ?: "Couldn't reach the music server")
        }
    }

    // Menus and dialogs
    fun songOptions(song: Song, playlist: Playlist? = null, extras: List<OptionsExtra> = emptyList()) {
        menu = OptionsMenu(OptionsTarget.ForSong(song, playlist, extras), menuAnchor)
    }
    /** The playing song as a story image, to save or share (from the full player). */
    fun shareStory(song: Song) { dialog = AppDialog.ShareStory(song) }
    fun collectionOptions(title: String, songs: List<Song>, extras: List<OptionsExtra> = emptyList(), albumId: String? = null, pin: Pin? = null) {
        menu = OptionsMenu(OptionsTarget.ForCollection(title, songs, extras = extras, albumId = albumId, pin = pin), menuAnchor)
    }
    fun customOptions(groups: List<List<OptionsExtra>>) { menu = OptionsMenu(OptionsTarget.Custom(groups), menuAnchor) }
    /** Options for the open playlist page (deleting the playlist goes back). */
    fun playlistPageOptions(playlist: Playlist, songs: List<Song>) {
        menu = OptionsMenu(OptionsTarget.ForCollection(playlist.title, songs, playlist.takeIf { it.type == Playlist.USER },
                fromPlaylistPage = true, pin = Pin.of(playlist)), menuAnchor)
    }
    fun addToPlaylist(songs: List<Song>, excludePlaylistId: Long? = null, onAdded: ((String) -> Unit)? = null) {
        if (songs.isNotEmpty()) dialog = AppDialog.AddToPlaylist(songs, excludePlaylistId, onAdded)
    }
    fun newPlaylist(songs: List<Song> = emptyList(), onAdded: ((String) -> Unit)? = null) {
        dialog = AppDialog.NewPlaylist(songs, onServer = isServer, onAdded = onAdded)
    }
    fun renamePlaylist(playlist: Playlist) { dialog = AppDialog.RenamePlaylist(playlist) }
    fun deletePlaylist(playlist: Playlist, goBack: Boolean = false) { dialog = AppDialog.DeletePlaylist(playlist, goBack) }

    // Navigation
    private fun open(route: Any) {
        setPlayerExpanded(false)
        navController.navigate(route) { launchSingleTop = true }
    }

    fun openAlbum(album: Album) = open(AlbumRoute(album.id, album.title, album.remoteId, album.coverArt))
    fun openAlbum(song: Song) {
        if (song.isRemote && song.albumRemoteId == null) return
        open(AlbumRoute(song.albumId, song.albumName, song.albumRemoteId))
    }
    fun openArtist(artist: Artist) = open(ArtistRoute(artist.id, artist.name, artist.remoteId, artist.coverArt))
    fun openArtist(song: Song) {
        if (song.isRemote && song.artistRemoteId == null) return
        open(ArtistRoute(song.artistId, song.artistName, song.artistRemoteId))
    }
    fun openLibraryCategory(category: LibraryCategory) = open(LibraryCategoryRoute(category.name))
    fun openDiscoverCategory(category: RecCategory) = open(DiscoverCategoryRoute(category.name))
    fun openGenre(genre: Genre) = open(GenreRoute(genre.id, genre.name, genre.remote))
    fun openPlaylist(playlist: Playlist) = open(PlaylistRoute(playlist.id, playlist.type, playlist.title, playlist.remoteId, playlist.readonly, playlist.coverArt))
    fun openPlaylistAddSongs(playlist: Playlist) = open(PlaylistAddSongsRoute(playlist.id, playlist.title))
    fun openSettings() = open(SettingsRoute)
    fun openEditor(song: Song) = open(EditorRoute(song.id))
    fun back() = navController.popBackStack()

    // Song actions
    fun deleteSongs(songs: List<Song>) = onDeleteSongs(songs)

    /** Device songs are favorited in the app's database; server songs are starred on the server. */
    fun toggleFavorite(song: Song) = launch {
        val remote = song.remoteId
        val added = if (remote != null) {
            val star = remote !in subsonic.starredIds.value
            subsonic.setStarred(listOf(remote), star)
            star
        } else dataRepository.toggleFavorite(song.id)
        message(if (added) "Added to favorites" else "Removed from favorites")
    }

    fun addToFavorites(songs: List<Song>) = launch {
        val (remote, local) = songs.partition { it.isRemote }
        if (local.isNotEmpty()) dataRepository.addToFavorites(local)
        subsonic.setStarred(remote.mapNotNull { it.remoteId }, true)
        message("Added to favorites")
    }

    fun share(song: Song) {
        val intent = Intent(Intent.ACTION_SEND)
                .setType("audio/*")
                .putExtra(Intent.EXTRA_STREAM, MediaAccess.songUri(song.id))
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        context.startActivity(Intent.createChooser(intent, "Share song").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    // Playlist edits. Device playlists hold device songs, server playlists hold server songs
    // (with one music source at a time, songs from the other kind only show up by accident).
    fun createPlaylist(name: String, songs: List<Song>, onServer: Boolean = false, onAdded: ((String) -> Unit)? = null) {
        val usable = songs.filter { it.isRemote == onServer }
        launch(longRunning = usable.any { it.isExternal }) {
            var failed = 0
            if (onServer) {
                announceProviderDownloads(name, usable)
                failed = subsonic.createPlaylist(name, usable.mapNotNull { it.remoteId }).failed.size
            } else {
                val id = mediaRepository.addPlaylist(name)
                if (usable.isNotEmpty()) mediaRepository.addToPlaylist(id, usable)
            }
            if (usable.size > failed) onAdded?.invoke(name)
            message(skippedNote(if (songs.isEmpty()) "Created $name" else "Added to $name", songs.size - usable.size + failed))
        }
    }

    fun addSongsToPlaylist(playlist: Playlist, songs: List<Song>, onAdded: ((String) -> Unit)? = null) {
        val remote = playlist.remoteId
        val usable = songs.filter { it.isRemote == (remote != null) }
        launch(longRunning = usable.any { it.isExternal }) {
            var skipped = songs.size - usable.size
            if (remote != null) {
                announceProviderDownloads(playlist.title, usable)
                skipped += subsonic.addToPlaylist(remote, usable.mapNotNull { it.remoteId }).failed.size
            } else mediaRepository.addToPlaylist(playlist.id, usable)
            if (usable.isNotEmpty()) onAdded?.invoke(playlist.title)
            message(skippedNote("Added to ${playlist.title}", skipped))
        }
    }

    /**
     * Provider songs (Octo-Fiesta) are downloaded into the library before the server adds them to a
     * playlist, which takes a while: says so up front.
     */
    private fun announceProviderDownloads(playlistTitle: String, songs: List<Song>) {
        val external = songs.filter { it.isExternal }
        if (external.isEmpty()) return
        val provider = externalProvider(external.first().remoteId) ?: "the streaming service"
        val what = if (external.size == 1) "“${external[0].title}”" else songCount(external.size)
        message("Adding to $playlistTitle once $what downloaded from $provider")
    }

    /**
     * Has the server (Octo-Fiesta) download streaming-provider songs into the library: an album's
     * through its provider album when [albumId] is given (see SubsonicRepository.addAlbumToLibrary).
     */
    fun addToLibrary(title: String, songs: List<Song>, albumId: String? = null) = launch {
        val missing = songs.filter { it.isExternal }
        if (missing.isEmpty()) return@launch message("“$title” is already in your library")
        if (albumId != null) subsonic.addAlbumToLibrary(albumId, missing) else subsonic.addSongsToLibrary(missing)
        val provider = externalProvider(missing.first().remoteId) ?: "the streaming service"
        message(if (songs.size == 1) "Adding “$title” to your library. It'll appear once the server has downloaded it from $provider."
                else "Adding “$title”: downloading ${songCount(missing.size)} from $provider")
    }

    private fun skippedNote(text: String, skipped: Int) = when (skipped) {
        0 -> text
        1 -> "$text (1 song skipped)"
        else -> "$text ($skipped songs skipped)"
    }

    /** Removes one entry from a user playlist ([Song.playlistSongId]: the entry ID, or the position for server playlists). */
    fun removeFromPlaylist(playlist: Playlist, song: Song) = launch {
        val remote = playlist.remoteId
        if (remote != null) subsonic.removeFromPlaylist(remote, song.playlistSongId.toInt())
        else mediaRepository.removePlaylistItem(playlist.id, song.playlistSongId)
    }

    fun applyRename(playlist: Playlist, name: String) = launch {
        playlist.remoteId?.let { subsonic.renamePlaylist(it, name) } ?: mediaRepository.renamePlaylist(playlist.id, name)
    }

    fun applyDelete(playlist: Playlist, goBack: Boolean) = launch {
        playlist.remoteId?.let { subsonic.deletePlaylist(it) } ?: mediaRepository.deletePlaylist(playlist.id)
        message("Deleted ${playlist.title}")
        if (goBack) back()
    }

    fun message(text: String) {
        scope.launch { snackbar.showSnackbar(text) }
    }
}

val LocalAppActions = staticCompositionLocalOf<AppActions> { error("AppActions not provided") }
