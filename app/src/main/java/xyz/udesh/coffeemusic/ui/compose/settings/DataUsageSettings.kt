package xyz.udesh.coffeemusic.ui.compose.settings

import android.text.format.Formatter
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import xyz.udesh.coffeemusic.data.usage.DataUsage
import xyz.udesh.coffeemusic.data.usage.DataUsageSummary
import java.text.DateFormat
import java.util.Date

/** The app's mobile and Wi-Fi data usage since install or the last reset, with a confirmed Reset. */
@Composable
fun DataUsageSettings() {
    val context = LocalContext.current
    val dataUsage: DataUsage = koinInject()
    val scope = rememberCoroutineScope()
    var generation by remember { mutableIntStateOf(0) }
    var confirmReset by remember { mutableStateOf(false) }
    val summary by produceState<DataUsageSummary?>(null, generation) { value = dataUsage.load() }

    fun size(bytes: Long?) = bytes?.let { Formatter.formatShortFileSize(context, it) } ?: "…"
    val since = summary?.let { DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(it.since)) }

    ListItem(trailingContent = { Text(size(summary?.traffic?.mobile), style = MaterialTheme.typography.bodyLarge) }) { Text("Mobile data") }
    ListItem(trailingContent = { Text(size(summary?.traffic?.wifi), style = MaterialTheme.typography.bodyLarge) }) { Text("Wi-Fi") }
    ListItem(
            onClick = { confirmReset = true },
            supportingContent = {
                Text((since?.let { "Counting since $it. " } ?: "") +
                        "Includes streaming, downloads, artwork and online services. Android updates these figures from time to time, so recent use can take a while to show.")
            }) { Text("Reset data usage") }

    if (confirmReset) AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset data usage?") },
            text = { Text("Mobile data and Wi-Fi usage start again from zero.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmReset = false
                    scope.launch { dataUsage.reset(); generation++ }
                }) { Text("Reset") }
            },
            dismissButton = { TextButton(onClick = { confirmReset = false }) { Text("Cancel") } })
}
