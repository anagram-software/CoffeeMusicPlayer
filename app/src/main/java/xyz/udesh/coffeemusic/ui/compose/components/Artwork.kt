package xyz.udesh.coffeemusic.ui.compose.components

import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import android.content.Context
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.memory.MemoryCache
import coil3.request.CachePolicy
import coil3.request.ImageRequest
import xyz.udesh.coffeemusic.utils.CoverArtCache
import xyz.udesh.coffeemusic.model.Album
import xyz.udesh.coffeemusic.model.Artist
import xyz.udesh.coffeemusic.model.Playlist
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Favorite
import xyz.udesh.coffeemusic.ui.compose.theme.Section
import xyz.udesh.coffeemusic.ui.compose.theme.SectionTheme
import androidx.compose.material.icons.filled.NewReleases
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.utils.AlbumArt
import xyz.udesh.coffeemusic.utils.artistImageFile
import xyz.udesh.coffeemusic.utils.artworkData
import xyz.udesh.coffeemusic.utils.CoverArt

/**
 * Image with a tinted icon placeholder shown until (or instead of) the image. Server artwork
 * ([CoverArt]) first shows the newest cached picture of the item, possibly out of date, while the
 * current one loads (see [CoverArtCache]).
 */
@Composable
fun ArtworkImage(model: Any?, fallback: ImageVector, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.small) {
    // A pull to refresh (a new generation while this is on screen) loads server artwork again, showing
    // its cached picture meanwhile. Artwork composed after the refresh (scrolled to) uses the cache as usual.
    val generation by CoverArtCache.generation.collectAsState()
    val firstGeneration = remember(model) { generation }
    val refreshKey = if (model is CoverArt) generation else 0
    var loaded by remember(model, refreshKey) { mutableStateOf(false) }
    val context = LocalContext.current
    val requests = remember(model, refreshKey) {
        (model as? CoverArt)?.let { coverArtRequests(context, it, refresh = generation != firstGeneration) }
    }
    Box(modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
        if (!loaded) {
            Icon(fallback, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxSize().padding(12.dp))
            requests?.cached?.let {
                AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
        }
        // A new painter on refresh: Coil keeps the loaded image and doesn't start the new request otherwise.
        key(refreshKey) {
            AsyncImage(
                    model = requests?.current ?: model,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    onSuccess = {
                        loaded = true
                        if (requests?.revalidating == true) CoverArtCache.markRevalidated(model as CoverArt)
                    },
                    onError = {
                        loaded = false
                        if (requests?.revalidating == true) CoverArtCache.markRevalidated(model as CoverArt)
                    },
                    modifier = Modifier.fillMaxSize())
        }
    }
}

/**
 * [current] loads [data] (from the server first when it [CoverArtCache.needsRevalidation], or on a pull
 * to [refresh]); [cached] is the newest picture of the item on disk, shown under it until it loads (null
 * when [current] is already in memory, so it shows at once). On a refresh [cached] is the picture just
 * shown, from memory or disk.
 */
private class CoverArtRequests(val current: ImageRequest, val cached: ImageRequest?, val revalidating: Boolean)

private fun coverArtRequests(context: Context, data: CoverArt, refresh: Boolean = false): CoverArtRequests {
    val revalidating = refresh || CoverArtCache.needsRevalidation(data)
    val current = ImageRequest.Builder(context).data(data)
            .apply {
                if (revalidating) {
                    memoryCachePolicy(CachePolicy.WRITE_ONLY)
                    diskCachePolicy(CachePolicy.WRITE_ONLY)
                }
            }
            .build()
    if (refresh) {
        val shown = ImageRequest.Builder(context).data(data)
                .memoryCachePolicy(CachePolicy.READ_ONLY)
                .diskCachePolicy(CachePolicy.READ_ONLY)
                .networkCachePolicy(CachePolicy.DISABLED)
                .build()
        return CoverArtRequests(current, shown, revalidating = true)
    }
    val inMemory = SingletonImageLoader.get(context).memoryCache?.get(MemoryCache.Key(CoverArtCache.key(data))) != null
    val cached = if (inMemory && !revalidating) null else ImageRequest.Builder(context).data(data)
            .diskCacheKey(CoverArtCache.latestKey(data))
            .memoryCacheKey(CoverArtCache.latestKey(data))
            // Only a placeholder: read from disk, and don't hold a second copy in memory.
            .memoryCachePolicy(CachePolicy.DISABLED)
            .diskCachePolicy(CachePolicy.READ_ONLY)
            .networkCachePolicy(CachePolicy.DISABLED)
            .build()
    return CoverArtRequests(current, cached, revalidating)
}

/** Icon for a playlist: the smart playlists have their own, user playlists a generic one. */
val Playlist.icon: ImageVector
    get() = when (type) {
        Playlist.MOST_PLAYED -> Icons.AutoMirrored.Filled.TrendingUp
        Playlist.RECENTLY_PLAYED -> Icons.Default.History
        Playlist.RECENTLY_ADDED -> Icons.Default.NewReleases
        Playlist.DOWNLOADS -> Icons.Default.DownloadDone
        Playlist.FAVORITES -> Icons.Default.Favorite
        else -> Icons.AutoMirrored.Filled.PlaylistPlay
    }

/** The Favorites playlist keeps the Favorites pink wherever it shows; other playlists use the page's accent. */
@Composable
fun PlaylistAccent(playlist: Playlist, content: @Composable () -> Unit) =
        if (playlist.type == Playlist.FAVORITES) SectionTheme(Section.FAVORITES, content = content) else content()

/**
 * A playlist's picture: the server's cover art for server playlists (with the playlist icon while it
 * loads or if it fails), else [noArtwork], since device playlists have none.
 */
@Composable
fun PlaylistArtwork(playlist: Playlist, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.small,
                    noArtwork: @Composable (Modifier) -> Unit) {
    val cover = playlist.coverArt
    if (cover != null) ArtworkImage(CoverArt(cover), playlist.icon, modifier, shape) else noArtwork(modifier)
}

@Composable
fun SongArtwork(song: Song?, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.small) =
        ArtworkImage(song?.artworkData(), Icons.Default.MusicNote, modifier, shape)

@Composable
fun AlbumArtwork(albumId: Long, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.small) =
        ArtworkImage(AlbumArt(albumId), Icons.Default.Album, modifier, shape)

@Composable
fun AlbumArtwork(album: Album, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.small) =
        ArtworkImage(album.artworkData(), Icons.Default.Album, modifier, shape)

/**
 * Artist image. Server artists use the server's image; device artists the image the user chose
 * (stored in app storage), if any.
 */
@Composable
fun ArtistArtwork(artist: Artist, modifier: Modifier = Modifier, shape: Shape = MaterialTheme.shapes.small) {
    if (artist.isRemote) {
        ArtworkImage((artist.coverArt ?: artist.remoteId)?.let { CoverArt(it) }, Icons.Default.Person, modifier, shape)
        return
    }
    val context = LocalContext.current
    // File checks run off the main thread; the cache key changes whenever the image file does.
    val model by produceState<Any?>(null, artist.id) {
        suspend fun stored(): Any? = withContext(Dispatchers.IO) {
            val file = artistImageFile(artist.id)
            if (!file.exists()) null
            else coil3.request.ImageRequest.Builder(context).data(file)
                    .memoryCacheKey("artist:${file.path}:${file.lastModified()}").build()
        }
        value = stored()
    }
    ArtworkImage(model, Icons.Default.Person, modifier, shape)
}
