package xyz.udesh.coffeemusic.data.recs

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.core.content.edit
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import xyz.udesh.coffeemusic.data.listens.ListenService
import xyz.udesh.coffeemusic.data.listens.ListenServiceStore
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.utils.PreferenceUtil

/** A listen waiting to be sent, with the music server user it belongs to. */
@Serializable
internal data class PendingRecsListen(val username: String, val listen: RecsListen)

/**
 * Submits the music server's songs to Coffee Recs as listens (`POST /listens`) while it is the
 * [ListenService] in use and connected. Like ListenBrainzScrobbler: listens are queued on disk
 * first (the `recs` prefs file, excluded from backup) and sent in batches of up to [BATCH_SIZE],
 * so plays made offline go later. Each keeps the user who played it, so a different sign-in never
 * sends them as someone else's. The service drops a listen sent twice, so a retried batch is safe;
 * and it pairs the app's listen with its Navidrome plugin's report of the same play.
 */
class RecsScrobbler(context: Context, private val recs: CoffeeRecs, private val settings: SharedPreferences,
                    private val service: ListenServiceStore) {

    private val prefs = context.getSharedPreferences(CoffeeRecs.PREFS, Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private val listSerializer = ListSerializer(PendingRecsListen.serializer())

    private val _accepted = MutableSharedFlow<Int>(extraBufferCapacity = 16)
    /** How many new listens Coffee Recs stored, each time some are sent (so the UI can update its counts). */
    val accepted: SharedFlow<Int> = _accepted.asSharedFlow()

    /** "Submit listens" for Coffee Recs (default prefs), on by default: the service counts a play once, whoever reports it. */
    var enabled: Boolean
        get() = settings.getBoolean(PreferenceUtil.PREF_RECS_SCROBBLE, true)
        set(value) = settings.edit { putBoolean(PreferenceUtil.PREF_RECS_SCROBBLE, value) }

    private val api: RecsApi?
        get() = recs.api.value.takeIf { enabled && service.current == ListenService.COFFEE_RECS }

    fun nowPlaying(song: Song, positionMs: Long) {
        val api = api ?: return
        val playing = RecsNowPlaying.of(song, positionMs) ?: return
        scope.launch {
            try {
                api.nowPlaying(playing)
            } catch (e: RecsException) {
                Log.w(TAG, "Now playing failed: ${e.message}")
            }
        }
    }

    /** Queues a play (synchronously, so it survives the process dying) and tries to send the queue. */
    fun scrobble(song: Song, startedAtSec: Long) {
        val api = api ?: return
        val listen = RecsListen.of(song, startedAtSec) ?: return
        synchronized(this) { save((load() + PendingRecsListen(api.username, listen)).takeLast(MAX_PENDING)) }
        flush()
    }

    /** Sends queued listens, if any. */
    fun flush() {
        if (api == null || synchronized(this) { load() }.isEmpty()) return
        scope.launch { mutex.withLock { sendPending() } }
    }

    private suspend fun sendPending() {
        while (true) {
            val api = api ?: return
            // Listens from another sign-in wait for it (and are dropped only when the queue is full).
            val pending = synchronized(this) { load() }
            val batch = pending.filter { it.username.equals(api.username, ignoreCase = true) }.take(BATCH_SIZE)
            if (batch.isEmpty()) return
            try {
                val result = api.submitListens(batch.map { it.listen })
                result.rejected.forEach { Log.w(TAG, "Listen rejected: ${it.error}") }
                if (result.stored > 0) _accepted.tryEmit(result.stored)
            } catch (e: RecsException) {
                if (e.isRetryable) { Log.w(TAG, "Listens deferred: ${e.message}"); return }
                // A malformed batch (400) or one the service refuses: drop it rather than retry forever.
                Log.w(TAG, "Listens rejected: ${e.message}")
            }
            // Accepted, rejected or refused: done with these.
            val sent = batch.toSet()
            synchronized(this) { save(load().filterNot { it in sent }) }
        }
    }

    private fun load(): List<PendingRecsListen> =
            prefs.getString(KEY_PENDING, null)?.let { runCatching { RecsApi.json.decodeFromString(listSerializer, it) }.getOrNull() }
                    ?: emptyList()

    private fun save(list: List<PendingRecsListen>) = prefs.edit(commit = true) {
        if (list.isEmpty()) remove(KEY_PENDING) else putString(KEY_PENDING, RecsApi.json.encodeToString(listSerializer, list))
    }

    private companion object {
        const val TAG = "RecsScrobbler"
        const val KEY_PENDING = "pending_listens"
        /** The most `POST /listens` takes at once. */
        const val BATCH_SIZE = 100
        const val MAX_PENDING = 5000
    }
}
