package xyz.udesh.coffeemusic.data.listens

import android.content.SharedPreferences
import androidx.core.content.edit
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import xyz.udesh.coffeemusic.data.source.MusicSourceStore

/** The service that gets the user's listens and gives their stats on Home: one at a time, never both. */
enum class ListenService(val label: String, val key: String) {
    LISTENBRAINZ("ListenBrainz", "listenbrainz"),
    /** Music server source only: Coffee Recs signs in with the server account. */
    COFFEE_RECS("Coffee Recs", "coffee_recs");

    companion object {
        fun of(key: String?) = entries.firstOrNull { it.key == key } ?: LISTENBRAINZ
    }
}

/**
 * Which [ListenService] the user picked (default prefs, `pref_listen_service`; ListenBrainz by
 * default, as before the choice existed). Device music always uses ListenBrainz, as Coffee Recs
 * needs the music server's sign-in.
 */
class ListenServiceStore(private val settings: SharedPreferences, private val sourceStore: MusicSourceStore) {

    private val _selected = MutableStateFlow(ListenService.of(settings.getString(KEY, null)))
    /** The user's choice, whatever the music source. */
    val selected: StateFlow<ListenService> = _selected.asStateFlow()

    /** The service in use: the choice on a music server, else ListenBrainz. */
    val current: ListenService get() = effective(_selected.value, sourceStore.isServer)

    val currentFlow: Flow<ListenService> get() = _selected.map { effective(it, sourceStore.isServer) }

    fun select(service: ListenService) {
        settings.edit { putString(KEY, service.key) }
        _selected.value = service
    }

    companion object {
        const val KEY = "pref_listen_service"

        fun effective(selected: ListenService, isServer: Boolean) = if (isServer) selected else ListenService.LISTENBRAINZ
    }
}

/** A user's listening stats, as shown on Home, from the [service] in use. */
data class ListeningStats(
        val service: ListenService,
        val name: String,
        /** Their profile page, if the service has one. */
        val profileUrl: String?,
        /** All listens ever submitted. */
        val listens: Long,
        /** All-time distinct artists, albums and tracks. */
        val artists: Long,
        val albums: Long,
        val tracks: Long,
        /** The week's top album; null if there were no listens (or stats aren't calculated yet). */
        val topAlbum: TopItem?,
        /** The week's top artists and tracks (up to 5 each). */
        val topArtists: List<TopItem>,
        val topTracks: List<TopItem>,
        /** The all-time top artist. */
        val topArtistAllTime: TopItem? = null,
        /** Past listens are still being imported, so the totals are still growing. */
        val importing: Boolean = false,
) {
    val topTrack: TopItem? get() = topTracks.firstOrNull()

    /**
     * ListenBrainz's week is the last full week; Coffee Recs' the last 7 days, up to now.
     * [weekly] labels a carousel item, [thisWeek] ends a list's title.
     */
    val weekly: String get() = if (service == ListenService.COFFEE_RECS) "7 days" else "Weekly"
    val thisWeek: String get() = if (service == ListenService.COFFEE_RECS) "in the last 7 days" else "this week"
}

/**
 * An album, track or artist (by [artist]), with its listen count for the period and artwork if
 * there is some: [imageUrl] (Cover Art Archive), or [artwork], a Coil model shown instead (e.g. the
 * music server's artist picture).
 */
data class TopItem(val name: String, val artist: String?, val plays: Long, val imageUrl: String? = null, val artwork: Any? = null) {
    val image: Any? get() = artwork ?: imageUrl
}
