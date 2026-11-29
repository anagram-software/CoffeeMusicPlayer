package xyz.udesh.coffeemusic.ui.compose.player

import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.RepeatOne
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.playback.PlayerConnection
import xyz.udesh.coffeemusic.playback.RepeatModes
import xyz.udesh.coffeemusic.ui.compose.AppActions
import xyz.udesh.coffeemusic.utils.artworkData
import xyz.udesh.coffeemusic.ui.compose.components.formatDuration
import xyz.udesh.coffeemusic.ui.compose.rememberPlayerState
import java.io.File

/** Story images are 9:16, the format of Instagram and WhatsApp stories (and most phones' status apps). */
private const val StoryWidthPx = 1080
private const val StoryHeightPx = 1920

/** The story is laid out 400dp wide at a fixed density, so it looks the same from every phone. */
private const val StoryWidthDp = 400f
private val StoryDensity = Density(density = StoryWidthPx / StoryWidthDp, fontScale = 1f)

/**
 * "Share as story": a preview of the playing song as a 9:16 story image in the full player's design
 * (the Coffee logo, the artwork over its blurred backdrop, the title, the progress and the transport),
 * in the player's colours, with Save (to Pictures/Coffee) and Share (any app, e.g. Instagram or
 * WhatsApp stories). The image is the preview itself, captured at 1080 × 1920.
 */
@Composable
fun ShareStoryDialog(song: Song, actions: AppActions, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val player: PlayerConnection = koinInject()
    val state by rememberPlayerState()
    // The moment the story shows: where the song is now (not moving along while the dialog is open).
    val position = remember { player.currentPosition }
    val layer = rememberGraphicsLayer()
    // The artwork and the backdrop; capturing before both have loaded would leave them out.
    var loaded by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val ready = loaded >= 2 && !busy

    suspend fun capture(): Bitmap = layer.toImageBitmap().asAndroidBitmap()

    // Below Android 10, saving to Pictures needs a storage permission: the user picks where instead.
    val createDocument = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/png")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = true
            val saved = runCatching { writePng(context, capture(), uri) }.isSuccess
            busy = false
            actions.message(if (saved) "Saved" else "Couldn't save the image")
            if (saved) onDismiss()
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier.padding(24.dp)) {
            BoxWithConstraints(Modifier.padding(20.dp)) {
                // The preview as large as fits, leaving room for the buttons.
                val previewHeight = (maxHeight - 72.dp).coerceAtMost(maxWidth * 16f / 9f).coerceAtLeast(160.dp)
                val previewWidth = previewHeight * 9f / 16f
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(previewWidth, previewHeight).clip(MaterialTheme.shapes.medium), contentAlignment = Alignment.Center) {
                        val scale = with(LocalDensity.current) { previewWidth.toPx() } / StoryWidthPx
                        CompositionLocalProvider(LocalDensity provides StoryDensity) {
                            with(StoryDensity) {
                                Box(Modifier
                                        .requiredSize(StoryWidthPx.toDp(), StoryHeightPx.toDp())
                                        .graphicsLayer { scaleX = scale; scaleY = scale }
                                        // Recorded at full size (inside the scale), so the image is 1080 × 1920.
                                        .drawWithContent {
                                            layer.record { this@drawWithContent.drawContent() }
                                            drawLayer(layer)
                                        }) {
                                    StoryCard(song, position, state.duration, state.isPlaying, state.shuffle, state.repeatMode) { loaded++ }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        TextButton(onClick = onDismiss) { Text("Cancel") }
                        OutlinedButton(enabled = ready, shapes = ButtonDefaults.shapes(), onClick = {
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                                createDocument.launch(fileName(song))
                                return@OutlinedButton
                            }
                            scope.launch {
                                busy = true
                                val saved = runCatching { saveToPictures(context, capture(), fileName(song)) }.isSuccess
                                busy = false
                                actions.message(if (saved) "Saved to Pictures/Coffee" else "Couldn't save the image")
                                if (saved) onDismiss()
                            }
                        }) {
                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text("Save")
                        }
                        Button(enabled = ready, shapes = ButtonDefaults.shapes(), onClick = {
                            scope.launch {
                                busy = true
                                val shared = runCatching { shareImage(context, capture(), song) }.isSuccess
                                busy = false
                                if (shared) onDismiss() else actions.message("Couldn't share the image")
                            }
                        }) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(ButtonDefaults.IconSize))
                            Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                            Text("Share")
                        }
                    }
                }
            }
        }
    }
}

/**
 * The story image: the full player's layout for portrait phones, without the parts that only make
 * sense on screen (close, menu, lyrics and queue buttons). [onImageLoaded] is called for each of the
 * two images (backdrop and artwork) once loaded, or failed (then the placeholder is what's drawn).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StoryCard(song: Song, position: Long, duration: Long, isPlaying: Boolean, shuffle: Boolean, repeatMode: Int, onImageLoaded: () -> Unit) {
    val context = LocalContext.current
    val artwork = song.artworkData()
    val surface = MaterialTheme.colorScheme.surfaceContainer
    val light = surface.luminance() > 0.5f
    // The player's backdrop: a tiny decode scaled up (soft without a blur effect, which a capture may
    // drop), under the same surface gradient and accent wash.
    val (top, middle, bottom) = if (light) Triple(0.72f, 0.78f, 0.86f) else Triple(0.78f, 0.84f, 0.92f)
    val scrim = Brush.verticalGradient(0f to surface.copy(alpha = top), 0.5f to surface.copy(alpha = middle), 1f to surface.copy(alpha = bottom))
    val tint = MaterialTheme.colorScheme.primary.copy(alpha = if (light) 0.12f else 0.1f)
    // Software bitmaps: a capture can't always read hardware ones.
    val backdrop = remember(artwork) { ImageRequest.Builder(context).data(artwork).size(32).allowHardware(false).build() }
    val cover = remember(artwork) { ImageRequest.Builder(context).data(artwork).size(StoryWidthPx).allowHardware(false).build() }

    Box(Modifier.fillMaxSize().background(surface)) {
        AsyncImage(backdrop, contentDescription = null, contentScale = ContentScale.Crop, filterQuality = FilterQuality.Low,
                colorFilter = if (light) ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(1.8f) }) else null,
                onSuccess = { onImageLoaded() }, onError = { onImageLoaded() }, modifier = Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(scrim))
        Box(Modifier.fillMaxSize().background(tint))

        // A story is shorter than a phone screen (9:16 against about 9:20): wider margins than the player's
        // make the artwork a little smaller, so everything below it keeps the player's sizes.
        Column(Modifier.fillMaxSize().padding(horizontal = 48.dp, vertical = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            CoffeeLogo()
            Spacer(Modifier.weight(1f))
            Box(Modifier.fillMaxWidth().aspectRatio(1f).artworkShadow().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center) {
                Icon(Icons.Default.MusicNote, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.size(96.dp))
                AsyncImage(cover, contentDescription = null, contentScale = ContentScale.Crop,
                        onSuccess = { onImageLoaded() }, onError = { onImageLoaded() }, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(24.dp))
            Column(Modifier.fillMaxWidth()) {
                // One line each, set close together (the default line heights leave a wide gap).
                Text(song.title, style = MaterialTheme.typography.headlineSmall.copy(lineHeight = 30.sp), fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("${song.artistName} • ${song.albumName}", style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 20.sp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(20.dp))
            // The progress bar as the player's slider draws it: active track, gap, inactive track.
            val fraction = if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f
            ProgressTrack(fraction)
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(formatDuration(position), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                Spacer(Modifier.weight(1f))
                Text(formatDuration(duration), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
            }
            Spacer(Modifier.height(16.dp))
            // Shuffle and repeat next to the transport, not out at the edges.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Shuffle, contentDescription = null, modifier = Modifier.size(24.dp),
                        tint = if (shuffle) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.SkipPrevious, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp).size(36.dp))
                    Box(Modifier.size(72.dp).clip(if (isPlaying) RoundedCornerShape(24.dp) else CircleShape).background(MaterialTheme.colorScheme.primary),
                            contentAlignment = Alignment.Center) {
                        Icon(if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(40.dp))
                    }
                    Icon(Icons.Default.SkipNext, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(10.dp).size(36.dp))
                }
                Icon(if (repeatMode == RepeatModes.PREF_ONE) Icons.Default.RepeatOne else Icons.Default.Repeat, contentDescription = null,
                        modifier = Modifier.size(24.dp),
                        tint = if (repeatMode == RepeatModes.PREF_NONE) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary)
            }
            Spacer(Modifier.weight(1f))
        }
    }
}

/** A still of the player's slider: the played part, the handle, then the rest. */
@Composable
private fun ProgressTrack(fraction: Float) {
    val active = MaterialTheme.colorScheme.primary
    val inactive = MaterialTheme.colorScheme.secondaryContainer
    Row(Modifier.fillMaxWidth().height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        if (fraction > 0.01f) Box(Modifier.weight(fraction).height(16.dp).clip(RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 2.dp, bottomEnd = 2.dp)).background(active))
        Spacer(Modifier.width(6.dp))
        Box(Modifier.width(4.dp).height(44.dp).clip(RoundedCornerShape(2.dp)).background(active))
        Spacer(Modifier.width(6.dp))
        if (fraction < 0.99f) Box(Modifier.weight(1f - fraction).height(16.dp).clip(RoundedCornerShape(topStart = 2.dp, bottomStart = 2.dp, topEnd = 8.dp, bottomEnd = 8.dp)).background(inactive))
    }
}

private fun fileName(song: Song): String =
        "Coffee - ${song.title}".replace(Regex("[\\\\/:*?\"<>|]"), "_").take(80) + ".png"

/** Android 10+: into Pictures/Coffee through MediaStore (no permission needed). */
private suspend fun saveToPictures(context: Context, bitmap: Bitmap, name: String) = withContext(Dispatchers.IO) {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, Environment.DIRECTORY_PICTURES + "/Coffee")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: error("No MediaStore entry")
    try {
        resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: error("Can't write")
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
}

private suspend fun writePng(context: Context, bitmap: Bitmap, uri: Uri) = withContext(Dispatchers.IO) {
    context.contentResolver.openOutputStream(uri, "wt")?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: error("Can't write")
}

/** Writes the image to the cache (shared through the app's FileProvider) and opens the share sheet. */
private suspend fun shareImage(context: Context, bitmap: Bitmap, song: Song) {
    val uri = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "shared").apply { mkdirs() }
        val file = File(dir, "story.png")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        FileProvider.getUriForFile(context, context.packageName + ".files", file)
    }
    val intent = Intent(Intent.ACTION_SEND)
            .setType("image/png")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_TEXT, "${song.title} • ${song.artistName}")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    // The preview in the share sheet.
    intent.clipData = ClipData.newRawUri(null, uri)
    context.startActivity(Intent.createChooser(intent, "Share story").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}
