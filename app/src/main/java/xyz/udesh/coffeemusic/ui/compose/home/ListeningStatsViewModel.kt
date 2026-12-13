package xyz.udesh.coffeemusic.ui.compose.home

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import xyz.udesh.coffeemusic.data.listens.ListenService
import xyz.udesh.coffeemusic.data.listens.ListenServiceStore
import xyz.udesh.coffeemusic.data.listens.ListeningStats
import xyz.udesh.coffeemusic.data.metabrainz.ListenBrainzAccount
import xyz.udesh.coffeemusic.data.metabrainz.ListenBrainzScrobbler
import xyz.udesh.coffeemusic.data.metabrainz.ListenBrainzUser
import xyz.udesh.coffeemusic.data.metabrainz.MetaBrainzException
import xyz.udesh.coffeemusic.data.metabrainz.loadStats
import xyz.udesh.coffeemusic.data.recs.CoffeeRecs
import xyz.udesh.coffeemusic.data.recs.RecsApi
import xyz.udesh.coffeemusic.data.recs.RecsException
import xyz.udesh.coffeemusic.data.recs.RecsScrobbler
import xyz.udesh.coffeemusic.data.recs.RecsStatsParser
import xyz.udesh.coffeemusic.data.source.MusicSourceStore
import xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository
import xyz.udesh.coffeemusic.ui.compose.components.Refresher
import xyz.udesh.coffeemusic.utils.CoverArt

sealed interface ListeningStatsState {
    /** The listen service in use isn't connected: nothing is shown. */
    object Hidden : ListeningStatsState
    object Loading : ListeningStatsState
    data class Loaded(val stats: ListeningStats) : ListeningStatsState
    data class Failed(val service: ListenService, val message: String) : ListeningStatsState
}

/** Where the stats come from: the [ListenService] in use, when it's connected. */
private sealed interface StatsSource {
    data class ListenBrainz(val user: ListenBrainzUser) : StatsSource
    data class CoffeeRecs(val api: RecsApi) : StatsSource
}

/**
 * The user's listening stats for Home, from the listen service in use (ListenBrainz or Coffee
 * Recs, never both). Fetched when that service connects or changes, the app starts, and the user
 * navigates to Home ([refresh]). In between, the listen count is kept locally: each listen the
 * service accepts adds to it, and a fetch never lowers it (ListenBrainz can lag behind a listen
 * it just accepted).
 */
class ListeningStatsViewModel(private val account: ListenBrainzAccount, listenBrainz: ListenBrainzScrobbler, recsScrobbler: RecsScrobbler,
                              service: ListenServiceStore, recs: CoffeeRecs, private val sourceStore: MusicSourceStore,
                              private val subsonic: SubsonicRepository) : ViewModel() {

    private val _state = MutableStateFlow<ListeningStatsState>(ListeningStatsState.Hidden)
    val state: StateFlow<ListeningStatsState> = _state.asStateFlow()

    private var source: StatsSource? = null
    private var job: Job? = null

    init {
        viewModelScope.launch {
            combine(service.currentFlow, account.user, recs.api) { current, user, api ->
                when (current) {
                    ListenService.LISTENBRAINZ -> user?.let(StatsSource::ListenBrainz)
                    ListenService.COFFEE_RECS -> api?.let(StatsSource::CoffeeRecs)
                }
            }.distinctUntilChanged().collect { new ->
                job?.cancel()
                source = new
                _state.value = ListeningStatsState.Hidden
                load()
            }
        }
        viewModelScope.launch {
            // Only the scrobbler in use sends, so at most one of these counts.
            merge(listenBrainz.accepted, recsScrobbler.accepted).collect { count ->
                (_state.value as? ListeningStatsState.Loaded)?.let { loaded ->
                    _state.value = ListeningStatsState.Loaded(loaded.stats.copy(listens = loaded.stats.listens + count))
                }
            }
        }
    }

    /** Fetches the stats (on navigating to Home, or Retry); keeps showing the old ones meanwhile. */
    fun refresh() { load() }

    private val refresher = Refresher(viewModelScope)
    /** A pull to refresh is running. */
    val refreshing: StateFlow<Boolean> = refresher.refreshing

    /** Pull to refresh: [refresh], with [refreshing] true until the stats are in. */
    fun pullRefresh() = refresher.refreshWith { load()?.join() }

    /** Starts a fetch, or returns the one running; null when not connected. */
    private fun load(): Job? {
        val source = source ?: return null
        job?.takeIf { it.isActive }?.let { return it }
        if (_state.value !is ListeningStatsState.Loaded) _state.value = ListeningStatsState.Loading
        val service = when (source) {
            is StatsSource.ListenBrainz -> ListenService.LISTENBRAINZ
            is StatsSource.CoffeeRecs -> ListenService.COFFEE_RECS
        }
        return viewModelScope.launch {
            try {
                val stats = when (source) {
                    is StatsSource.ListenBrainz -> account.loadStats(artistArtwork = ::serverArtistArtwork)
                    is StatsSource.CoffeeRecs -> RecsStatsParser.stats(source.api.username, source.api.stats())
                } ?: return@launch
                // Keep the local count if it's ahead (listens the service hasn't counted yet).
                val local = (_state.value as? ListeningStatsState.Loaded)?.stats
                        ?.takeIf { it.name == stats.name && it.service == stats.service }?.listens ?: 0
                _state.value = ListeningStatsState.Loaded(stats.copy(listens = maxOf(stats.listens, local)))
            } catch (e: MetaBrainzException) {
                failed(service, e, e.message)
            } catch (e: RecsException) {
                failed(service, e, if (e.status == 404) "Update Coffee Recs to see your listening stats" else e.message)
            }
        }.also { job = it }
    }

    private fun failed(service: ListenService, e: Exception, message: String?) {
        Log.w(TAG, "Couldn't load ${service.label} stats", e)
        // Keep stale stats rather than replacing them with an error.
        if (_state.value !is ListeningStatsState.Loaded)
            _state.value = ListeningStatsState.Failed(service, message ?: "Couldn't load ${service.label}")
    }

    /** The music server's picture of the artist named [name] (an exact name match from search3), as a [CoverArt] model. */
    private suspend fun serverArtistArtwork(name: String): Any? {
        if (!sourceStore.isServer || !subsonic.isSignedIn) return null
        val artists = subsonic.search(name).artists
        val match = artists.firstOrNull { it.name.equals(name, ignoreCase = true) && it.coverArt != null } ?: return null
        return CoverArt(match.coverArt!!)
    }

    private companion object {
        const val TAG = "ListeningStatsViewModel"
    }
}
