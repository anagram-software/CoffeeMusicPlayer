package com.udeshcoffee.android.ui.compose.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedSecureTextField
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
import com.udeshcoffee.android.data.recs.CoffeeRecs
import com.udeshcoffee.android.data.recs.RecsApi
import com.udeshcoffee.android.data.recs.RecsException
import com.udeshcoffee.android.data.recs.RecsStatus
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * The Discover page switch, then the Coffee Recs address and API key it needs (music server
 * source only). With the page off, the connection settings are hidden.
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
    if (hidden) return
    val current = api
    if (current == null) RecsForm(recs) else RecsConnected(current, onDisconnect = recs::disconnect)
}

@Composable
private fun RecsConnected(api: RecsApi, onDisconnect: () -> Unit) {
    // null while checking; the error text if the service can't be reached.
    var status by remember(api) { mutableStateOf<Result<RecsStatus>?>(null) }
    LaunchedEffect(api) { status = runCatching { api.status() } }
    val summary = when (val s = status) {
        null -> "Checking…"
        else -> s.fold(
                onSuccess = { "Coffee Recs ${it.version} · ${it.library.confirmed} of ${it.library.artists + it.library.albums} items matched" },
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
    // Not saveable: the key shouldn't end up in saved instance state.
    val key = remember { TextFieldState() }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun submit() {
        if (busy || key.text.isBlank() || url.text.isBlank()) return
        busy = true
        error = null
        scope.launch {
            try {
                recs.connect(url.text.toString(), key.text.toString())
                key.clearText()
            } catch (e: RecsException) {
                error = e.message
            } finally {
                busy = false
            }
        }
    }

    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Connect Coffee Recs", style = MaterialTheme.typography.titleMedium)
        Text("The Discover page comes from Coffee Recs, a separate service that matches your server's library with MusicBrainz.",
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(url, label = { Text("Address") }, enabled = !busy, modifier = Modifier.fillMaxWidth(), lineLimits = TextFieldLineLimits.SingleLine,
                placeholder = { Text("https://recs.example.com") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Next))
        OutlinedSecureTextField(key, label = { Text("API key") }, enabled = !busy, modifier = Modifier.fillMaxWidth(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                onKeyboardAction = { submit() })
        error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        Button(onClick = ::submit, enabled = !busy && key.text.isNotBlank() && url.text.isNotBlank(), shapes = ButtonDefaults.shapes(),
                modifier = Modifier.fillMaxWidth()) {
            if (busy) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Text("Connect")
        }
    }
}
