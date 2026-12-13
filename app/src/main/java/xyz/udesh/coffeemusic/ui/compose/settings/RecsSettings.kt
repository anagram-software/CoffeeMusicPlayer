package xyz.udesh.coffeemusic.ui.compose.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import xyz.udesh.coffeemusic.data.listens.ListenService
import xyz.udesh.coffeemusic.data.listens.ListenServiceStore
import xyz.udesh.coffeemusic.data.recs.CoffeeRecs
import xyz.udesh.coffeemusic.data.recs.MotionArtwork
import xyz.udesh.coffeemusic.data.recs.MotionMode
import xyz.udesh.coffeemusic.data.recs.RecsApi
import xyz.udesh.coffeemusic.data.recs.RecsException
import xyz.udesh.coffeemusic.data.recs.RecsStatus
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * The Discover page switch, then the Coffee Recs address (music server source only). Coffee Recs
 * signs in with the music server account, so connecting only needs the address; disconnecting
 * stops sending it the token. With the page off, the connection settings are hidden, unless
 * Coffee Recs is the listen service.
 */
@Composable
fun RecsSettings() {
    val recs: CoffeeRecs = koinInject()
    val api by recs.api.collectAsStateWithLifecycle()
    val hidden by recs.discoverHidden.collectAsStateWithLifecycle()
    ListItem(
            onClick = { recs.setDiscoverHidden(!hidden) },
            supportingContent = { Text("Recommendations from Coffee Recs in the navigation bar") },
            trailingContent = { Switch(checked = !hidden, onCheckedChange = { recs.setDiscoverHidden(!it) }) }) { Text("Show Discover page") }
    // The connection stays reachable while Coffee Recs is the listen service, Discover page or not.
    val listenService by koinInject<ListenServiceStore>().selected.collectAsStateWithLifecycle()
    if (hidden && listenService != ListenService.COFFEE_RECS) return
    val current = api
    if (current == null) RecsForm(recs) else {
        RecsConnected(current, onDisconnect = recs::disconnect)
        MotionArtworkSetting()
    }
}

/** Coffee Recs' motion artwork (looping videos) in the full player: none, square only or Canvas, and whether only on Wi-Fi. */
@Composable
private fun MotionArtworkSetting() {
    val motion: MotionArtwork = koinInject()
    val mode by motion.mode.collectAsStateWithLifecycle()
    val wifiOnly by motion.wifiOnly.collectAsStateWithLifecycle()
    var choosing by remember { mutableStateOf(false) }
    ListItem(onClick = { choosing = true }, supportingContent = { Text("Looping videos in the player, where Coffee Recs has it · ${mode.label}") }) {
        Text("Motion artwork")
    }
    if (mode != MotionMode.NONE) ListItem(
            onClick = { motion.setWifiOnly(!wifiOnly) },
            supportingContent = { Text("On mobile data, only videos already on this device play. Album videos are usually 5 to 40 MB each, Canvas videos much smaller, and both are kept for replays.") },
            trailingContent = { Switch(checked = wifiOnly, onCheckedChange = motion::setWifiOnly) }) { Text("Motion artwork on Wi-Fi only") }
    if (choosing) ChoiceDialog("Motion artwork", MotionMode.entries.map { it to it.label }, mode, onDismiss = { choosing = false },
            description = "Without a video, the still cover stays. Canvas is used with the screen upright.",
            supporting = { it.description }) { motion.setMode(it) }
}

/** "Signed in as alice · 120 of 150 items matched", or that the first lists are being prepared. */
internal fun connectionSummary(status: RecsStatus): String {
    val who = "Signed in as ${status.user.name}"
    if (!status.user.isReady) return "$who · preparing your recommendations…"
    val library = status.library
    return "$who · ${library.confirmed} of ${library.artists + library.albums} items matched"
}

@Composable
private fun RecsConnected(api: RecsApi, onDisconnect: () -> Unit) {
    // null while checking; the error text if the service can't be reached.
    var status by remember(api) { mutableStateOf<Result<RecsStatus>?>(null) }
    LaunchedEffect(api) { status = runCatching { api.status() } }
    val summary = when (val s = status) {
        null -> "Checking…"
        else -> s.fold(
                onSuccess = ::connectionSummary,
                onFailure = { it.message ?: "Couldn't reach Coffee Recs" })
    }
    ListItem(
            supportingContent = { Text("${api.baseUrl.removePrefix("https://")}\n$summary") },
            trailingContent = { TextButton(onClick = onDisconnect) { Text("Disconnect") } }) { Text("Coffee Recs") }
}

@Composable
private fun RecsForm(recs: CoffeeRecs) {
    val scope = rememberCoroutineScope()
    val url = remember { TextFieldState(recs.url) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy || url.text.isBlank()) return
        busy = true
        error = null
        scope.launch {
            try {
                recs.connect(url.text.toString())
            } catch (e: RecsException) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Connect Coffee Recs", style = MaterialTheme.typography.titleMedium)
        Text("The Discover page comes from Coffee Recs, a separate service that matches your server's library with MusicBrainz. " +
                "It signs in as ${recs.username ?: "you"} with your music server login, so it must use the same Navidrome server.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(url, label = { Text("Address") }, enabled = !busy, modifier = Modifier.fillMaxWidth(), lineLimits = TextFieldLineLimits.SingleLine,
                placeholder = { Text("https://recs.example.com") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                onKeyboardAction = { submit() })
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Button(onClick = ::submit, enabled = !busy && url.text.isNotBlank(), shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth()) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Connect")
        }
    }
}
