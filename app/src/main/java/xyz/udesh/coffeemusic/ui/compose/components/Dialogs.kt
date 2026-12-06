package xyz.udesh.coffeemusic.ui.compose.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import xyz.udesh.coffeemusic.data.download.DownloadRepository
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import xyz.udesh.coffeemusic.data.MediaRepository
import xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository
import xyz.udesh.coffeemusic.model.Playlist
import xyz.udesh.coffeemusic.ui.compose.AppActions
import xyz.udesh.coffeemusic.ui.compose.AppDialog
import xyz.udesh.coffeemusic.ui.compose.player.ShareStoryDialog
import org.koin.compose.koinInject

/** Dialog with a single text field (playlist names...). */
@Composable
fun TextInputDialog(title: String, label: String, initial: String = "", confirm: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = { OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text(label) }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = text.isNotBlank(), onClick = { onConfirm(text.trim()); onDismiss() }) { Text(confirm) }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

@Composable
fun ConfirmDialog(title: String, message: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm) } },
            dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } })
}

/** The playlist dialogs requested through [AppActions]. */
@Composable
fun AppDialogHost(actions: AppActions) {
    val dialog = actions.dialog ?: return
    val dismiss = { actions.dialog = null }
    when (dialog) {
        is AppDialog.AddToPlaylist -> AddToPlaylistDialog(dialog, actions, dismiss)
        is AppDialog.NewPlaylist -> TextInputDialog("New playlist", "Name",
                confirm = "Create", onDismiss = dismiss) {
            actions.createPlaylist(it, dialog.songs, dialog.onServer, dialog.onAdded)
        }
        is AppDialog.RenamePlaylist -> TextInputDialog("Rename playlist", "Name", dialog.playlist.title, "Rename", dismiss) {
            actions.applyRename(dialog.playlist, it)
        }
        is AppDialog.DeletePlaylist -> ConfirmDialog("Delete playlist", "Delete ${dialog.playlist.title}?", "Delete", dismiss) {
            actions.applyDelete(dialog.playlist, dialog.goBack)
        }
        is AppDialog.RemoveDownloads -> {
            // Counts the songs that are actually on the device (or downloading), not the whole album or playlist.
            val downloads: DownloadRepository = koinInject()
            val saved = remember(dialog) { dialog.songs.filter { it.remoteId in downloads.downloads.value }.distinctBy { it.remoteId } }
            ConfirmDialog("Remove downloads",
                    if (saved.size == 1) "Remove ${saved[0].title} from this device? You can still stream it."
                    else "Remove these ${saved.size} songs from this device? You can still stream them.",
                    "Remove", dismiss) {
                actions.applyRemoveDownloads(saved)
            }
        }
        is AppDialog.DownloadPlaylist -> DownloadPlaylistDialog(dialog, actions, dismiss)
        is AppDialog.ShareStory -> ShareStoryDialog(dialog.song, actions, dismiss)
        is AppDialog.ManageAutoDownload -> AlertDialog(
                onDismissRequest = dismiss,
                title = { Text(if (dialog.auto) "Auto-download" else "Downloaded") },
                text = {
                    Text(if (dialog.auto) "Songs added to ${dialog.title} download automatically."
                    else "${dialog.title} is on this device. Songs added to it later aren't downloaded.")
                },
                confirmButton = {
                    Column(horizontalAlignment = Alignment.End) {
                        TextButton(onClick = { actions.setAutoDownload(dialog.autoKey, !dialog.auto); dismiss() }) {
                            Text(if (dialog.auto) "Stop auto-download" else "Auto-download new songs")
                        }
                        TextButton(onClick = { actions.removeAutoDownloads(dialog.songs, dialog.autoKey); dismiss() }) { Text("Remove downloads") }
                        TextButton(onClick = dismiss) { Text("Cancel") }
                    }
                })
    }
}

/** Download a playlist, optionally keeping it downloaded as songs are added. */
@Composable
private fun DownloadPlaylistDialog(dialog: AppDialog.DownloadPlaylist, actions: AppActions, dismiss: () -> Unit) {
    var auto by remember { mutableStateOf(true) }
    AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("Download ${dialog.title}") },
            text = {
                Column {
                    Text("Save this playlist on this device to listen offline.")
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp).clip(MaterialTheme.shapes.small)
                            .toggleable(auto, role = Role.Checkbox) { auto = it }
                            .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = auto, onCheckedChange = null)
                        Text("Also download songs added later", Modifier.padding(start = 12.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { actions.applyDownloadPlaylist(dialog, auto); dismiss() }) { Text("Download") } },
            dismissButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}

@Composable
private fun AddToPlaylistDialog(dialog: AppDialog.AddToPlaylist, actions: AppActions, dismiss: () -> Unit) {
    val mediaRepository: MediaRepository = koinInject()
    val subsonic: SubsonicRepository = koinInject()
    var playlists by remember { mutableStateOf<List<Playlist>?>(null) }
    // The current music source's playlists (device playlists hold device songs, server playlists server songs),
    // most recently changed first (the device query sorts them already).
    LaunchedEffect(dialog) {
        playlists = if (actions.isServer) {
            runCatching { subsonic.playlists() }.getOrDefault(emptyList())
                    .filter { !it.readonly && it.id != dialog.excludePlaylistId }
                    .sortedByDescending { it.changed }
        } else mediaRepository.loadPlaylistsExcept(dialog.excludePlaylistId ?: -1)
    }
    AlertDialog(
            onDismissRequest = dismiss,
            title = { Text("Add to playlist") },
            text = {
                LazyColumn(Modifier.heightIn(max = 360.dp)) {
                    item {
                        ListItem(
                                onClick = { dismiss(); actions.newPlaylist(dialog.songs, dialog.onAdded) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                leadingContent = { Icon(Icons.Default.Add, contentDescription = null) }) { Text("New playlist") }
                    }
                    items(playlists.orEmpty(), key = { it.id }) { playlist ->
                        ListItem(
                                onClick = { dismiss(); actions.addSongsToPlaylist(playlist, dialog.songs, dialog.onAdded) },
                                colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                                leadingContent = {
                                    PlaylistArtwork(playlist, Modifier.size(40.dp)) { m ->
                                        Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null, modifier = m.padding(8.dp))
                                    }
                                }) { Text(playlist.title) }
                    }
                }
            },
            confirmButton = { TextButton(onClick = dismiss) { Text("Cancel") } })
}
