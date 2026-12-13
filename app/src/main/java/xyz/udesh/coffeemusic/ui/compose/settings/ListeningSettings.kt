package xyz.udesh.coffeemusic.ui.compose.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import org.koin.compose.koinInject
import xyz.udesh.coffeemusic.data.listens.ListenService
import xyz.udesh.coffeemusic.data.listens.ListenServiceStore
import xyz.udesh.coffeemusic.data.recs.CoffeeRecs
import xyz.udesh.coffeemusic.data.recs.RecsScrobbler
import xyz.udesh.coffeemusic.data.recs.RecsStatus
import xyz.udesh.coffeemusic.data.source.MusicSourceStore

/**
 * Listens and stats: on a music server, which service gets the listens and gives the stats on
 * Home (ListenBrainz or Coffee Recs, one at a time), then that service's settings. Device music
 * always uses ListenBrainz (Coffee Recs needs the server's sign-in).
 */
@Composable
fun ListeningSettings() {
    val store: ListenServiceStore = koinInject()
    val isServer = koinInject<MusicSourceStore>().isServer
    val selected by store.selected.collectAsStateWithLifecycle()
    val current = ListenServiceStore.effective(selected, isServer)
    var choosing by remember { mutableStateOf(false) }

    // The chosen service stands out (in the accent, on its own line) above what the setting does.
    if (isServer) ListItem(onClick = { choosing = true }, supportingContent = {
        Column {
            Text(current.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text("Gets your listens and gives your stats on Home")
        }
    }) {
        Text("Listen service")
    }
    when (current) {
        ListenService.LISTENBRAINZ -> ListenBrainzSettings()
        ListenService.COFFEE_RECS -> RecsListenSettings()
    }

    if (choosing) ChoiceDialog("Listen service", ListenService.entries.map { it to it.label }, current, onDismiss = { choosing = false },
            description = "Your listens go to one service, and your stats on Home come from it. The other gets nothing while it isn't chosen.",
            supporting = {
                when (it) {
                    ListenService.LISTENBRAINZ -> "listenbrainz.org, with your listens from other apps too. Stats are updated every few days."
                    ListenService.COFFEE_RECS -> "Your Coffee Recs, with your music server's play history. Stats are live."
                }
            }) { store.select(it) }
}

/** Coffee Recs as the listen service: whether it's connected and up to date, and "Submit listens". */
@Composable
private fun RecsListenSettings() {
    val recs: CoffeeRecs = koinInject()
    val scrobbler: RecsScrobbler = koinInject()
    val api by recs.api.collectAsStateWithLifecycle()
    val connected = api
    if (connected == null) {
        ListItem(supportingContent = { Text("Connect it under Recommendations to send your listens and see your stats on Home") }) {
            Text("Coffee Recs isn't connected")
        }
        return
    }
    // null while checking (or if it can't be reached: the Recommendations section says so).
    var status by remember(connected) { mutableStateOf<RecsStatus?>(null) }
    LaunchedEffect(connected) { status = runCatching { connected.status() }.getOrNull() }
    val current = status
    if (current != null && !current.supportsListens) {
        ListItem(supportingContent = { Text("This Coffee Recs doesn't take listens yet. Update it to use it for listens and stats.") }) {
            Text("Update Coffee Recs")
        }
        return
    }
    var scrobble by remember { mutableStateOf(scrobbler.enabled) }
    ListItem(
            onClick = { scrobble = !scrobble; scrobbler.enabled = scrobble },
            supportingContent = { Text("Send the songs you listen to to Coffee Recs") },
            trailingContent = { Switch(checked = scrobble, onCheckedChange = { scrobble = it; scrobbler.enabled = it }) }) { Text("Submit listens") }
}
