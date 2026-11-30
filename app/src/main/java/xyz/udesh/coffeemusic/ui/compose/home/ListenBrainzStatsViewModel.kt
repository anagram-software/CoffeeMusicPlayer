package xyz.udesh.coffeemusic.ui.compose.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import xyz.udesh.coffeemusic.data.metabrainz.ListenBrainzAccount
import xyz.udesh.coffeemusic.data.metabrainz.ListenBrainzScrobbler
import xyz.udesh.coffeemusic.data.metabrainz.ListenBrainzStats
import xyz.udesh.coffeemusic.data.metabrainz.MetaBrainzException
import xyz.udesh.coffeemusic.data.metabrainz.loadStats
import xyz.udesh.coffeemusic.data.source.MusicSourceStore
import xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository
import xyz.udesh.coffeemusic.utils.CoverArt
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import xyz.udesh.coffeemusic.ui.compose.components.Refresher

sealed interface ListenBrainzStatsState {
    /** Not connected to ListenBrainz: nothing is shown. */
    object Hidden : ListenBrainzStatsState
    object Loading : ListenBrainzStatsState
    data class Loaded(val stats: ListenBrainzStats) : ListenBrainzStatsState
    data class Failed(val message: String) : ListenBrainzStatsState
}

/**
 * The connected ListenBrainz user's stats for Home. Fetched from ListenBrainz only when the
 * account connects, the app starts, and the user navigates to Home ([refresh]). In between, the
 * listen count is kept locally: each listen ListenBrainz accepts adds to it, and a fetch never
 * lowers it (ListenBrainz can lag behind a listen it just accepted).
 */
class ListenBrainzStatsViewModel(private val account: ListenBrainzAccount, scrobbler: ListenBrainzScrobbler, private val sourceStore: MusicSourceStore,
                           private val subsonic: SubsonicRepository) : ViewModel() {

    private val _state = MutableStateFlow<ListenBrainzStatsState>(ListenBrainzStatsState.Hidden)
    val state: StateFlow<ListenBrainzStatsState> = _state.asStateFlow()

    private var job: Job? = null

    init {
        viewModelScope.launch {
            account.user.collect { user ->
                if (user == null) { job?.cancel(); _state.value = ListenBrainzStatsState.Hidden } else load()
            }
        }
        viewModelScope.launch {
            scrobbler.accepted.collect { count ->
                (_state.value as? ListenBrainzStatsState.Loaded)?.let { loaded ->
                    _state.value = ListenBrainzStatsState.Loaded(loaded.stats.copy(listens = loaded.stats.listens + count))
                }
            }
        }
    }

    /** Fetches the stats from ListenBrainz (on navigating to Home, or Retry); keeps showing the old ones meanwhile. */
    fun refresh() { load() }

    private val refresher = Refresher(viewModelScope)
    /** A pull to refresh is running. */
    val refreshing: StateFlow<Boolean> = refresher.refreshing

    /** Pull to refresh: [refresh], with [refreshing] true until the stats are in. */
    fun pullRefresh() = refresher.refreshWith { load()?.join() }

    /** Starts a fetch, or returns the one running; null when not connected. */
    private fun load(): Job? {
        if (!account.isConnected) return null
        job?.takeIf { it.isActive }?.let { return it }
        if (_state.value !is ListenBrainzStatsState.Loaded) _state.value = ListenBrainzStatsState.Loading
        return viewModelScope.launch {
            try {
                val stats = account.loadStats(artistArtwork = ::serverArtistArtwork) ?: return@launch
                // Keep the local count if it's ahead (listens ListenBrainz hasn't counted yet).
                val local = (_state.value as? ListenBrainzStatsState.Loaded)?.stats?.takeIf { it.name == stats.name }?.listens ?: 0
                _state.value = ListenBrainzStatsState.Loaded(stats.copy(listens = maxOf(stats.listens, local)))
            } catch (e: MetaBrainzException) {
                Log.w(TAG, "Couldn't load ListenBrainz stats", e)
                // Keep stale stats rather than replacing them with an error.
                if (_state.value !is ListenBrainzStatsState.Loaded) _state.value = ListenBrainzStatsState.Failed(e.message ?: "Couldn't load ListenBrainz")
            }
        }.also { job = it }
    }

    /** The music server's picture of the artist named [name] (an exact name match from search3), as a [CoverArt] model. */
    private suspend fun serverArtistArtwork(name: String): Any? {
        if (!sourceStore.isServer || !subsonic.isSignedIn) return null
        val artists = subsonic.search(name).artists
        val match = artists.firstOrNull { it.name.equals(name, ignoreCase = true) && it.coverArt != null } ?: return null
        return CoverArt(match.coverArt!!)
    }

    private companion object {
        const val TAG = "ListenBrainzStatsViewModel"

    }
}
