@file:OptIn(ExperimentalCoroutinesApi::class)

package xyz.udesh.coffeemusic.ui.compose.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import xyz.udesh.coffeemusic.data.recs.CachedSection
import xyz.udesh.coffeemusic.data.recs.CoffeeRecs
import xyz.udesh.coffeemusic.data.recs.DiscoverCache
import xyz.udesh.coffeemusic.data.recs.RecCategory
import xyz.udesh.coffeemusic.data.recs.RecItem
import xyz.udesh.coffeemusic.data.recs.RecKind
import xyz.udesh.coffeemusic.data.recs.RecsException
import xyz.udesh.coffeemusic.data.recs.hiddenBy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.cancelAndJoin
import xyz.udesh.coffeemusic.ui.compose.components.Refresher

/** One Discover section: its first items, or why they couldn't be loaded. */
data class DiscoverSection(val category: RecCategory, val items: List<RecItem>, val total: Int, val error: String? = null)

sealed interface DiscoverState {
    /** Coffee Recs is off, or has no address. */
    data object NotSetUp : DiscoverState
    data object Loading : DiscoverState
    /**
     * [sections] in page order, without dismissed items; [error]: some (or all) sections failed.
     * [preparing]: the service is syncing this user's library for their first lists (the page reloads when they're ready).
     */
    data class Loaded(val sections: List<DiscoverSection>, val error: String?, val preparing: Boolean = false) : DiscoverState {
        val isEmpty get() = sections.all { it.items.isEmpty() }
    }
}

/** The Discover page: the first items of every [RecCategory], loaded together. */
class DiscoverViewModel(private val recs: CoffeeRecs) : ViewModel() {

    private val reload = MutableStateFlow(0)

    fun retry() { reload.value++ }

    private val refresher = Refresher(viewModelScope)
    /** A pull to refresh is running. */
    val refreshing: StateFlow<Boolean> = refresher.refreshing

    /** Loads every list again (pull to refresh), keeping the page as it is meanwhile. */
    fun refresh() = refresher.refresh { reload.value++ }

    val state: StateFlow<DiscoverState> = combine(recs.api, reload) { api, _ -> api }.flatMapLatest { api ->
        if (api == null) flowOf(DiscoverState.NotSetUp)
        else flow<Pair<List<DiscoverSection>, Boolean>?> {
            val owner = DiscoverCache.owner(api)
            val refreshing = refresher.isRefreshing
            // The lists as last loaded show at once (else the spinner) until the service answers.
            val cached = recs.discoverCache.read(owner)
            if (!refreshing) emit(cached?.let { cachedSections(it) to false })
            recs.ensureFeedbackLoaded()
            val (loaded, ready) = refresher.track {
                coroutineScope {
                    val ready = async { isReady() }
                    loadSections() to ready.await()
                }
            }
            val sections = withCachedFallback(loaded, cached)
            if (refreshing) viewModelScope.launch { recs.refreshSession(sections.songItems()) }
            emit(sections to (ready == false))
            save(owner, sections)
            if (ready == false) {
                // A first sign-in: the service syncs and scores this user's library in the background.
                while (isReady() != true) delay(PREPARING_POLL_MS)
                val fresh = withCachedFallback(loadSections(), cached)
                emit(fresh to false)
                save(owner, fresh)
            }
        }.combine(recs.dismissed) { loaded, dismissed ->
            if (loaded == null) DiscoverState.Loading
            else {
                val sections = loaded.first.map { s -> s.copy(items = s.items.filterNot { hiddenBy(it, dismissed) }) }
                DiscoverState.Loaded(sections, sections.firstNotNullOfOrNull { it.error }, preparing = loaded.second)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverState.Loading)

    /** Keeps the page for next time, unless nothing loaded (offline: the cache stays as it was). */
    private suspend fun save(owner: String, sections: List<DiscoverSection>) {
        if (sections.all { it.error != null }) return
        recs.discoverCache.write(owner, sections.map { CachedSection(it.category.name, it.total, it.items) })
    }

    private suspend fun loadSections() = coroutineScope {
        RecCategory.entries.map { category ->
            async {
                try {
                    val page = recs.page(category, offset = 0, limit = sectionSize(category))
                    DiscoverSection(category, page.items, page.total)
                } catch (e: RecsException) {
                    DiscoverSection(category, emptyList(), 0, e.message ?: "Couldn't load")
                }
            }
        }.awaitAll()
    }

    /** Whether this user's lists have been computed; null if the service can't say right now. */
    private suspend fun isReady(): Boolean? = try {
        recs.status().user.isReady
    } catch (e: RecsException) {
        null
    }

    private fun List<DiscoverSection>.songItems() = filter { it.category.kind == RecKind.SONG }.flatMap { it.items }

    private fun sectionSize(category: RecCategory) = if (category.kind == RecKind.SONG) SONG_ROWS else CARDS

    companion object {
        /** Cards per horizontal section; "See all" has the rest. */
        const val CARDS = 15
        /** Song rows on the page (songs are a list, not a row of cards). */
        const val SONG_ROWS = 5
        private const val PREPARING_POLL_MS = 5_000L
    }
}

/** The cached sections in page order (categories the app no longer has are left out). */
internal fun cachedSections(cached: List<CachedSection>): List<DiscoverSection> = RecCategory.entries.mapNotNull { category ->
    cached.firstOrNull { it.category == category.name }?.let { DiscoverSection(category, it.items, it.total) }
}

/**
 * [loaded] sections as they came, except failed ones, which show what [cached] has for them
 * (keeping the error, so the page says some lists didn't load).
 */
internal fun withCachedFallback(loaded: List<DiscoverSection>, cached: List<CachedSection>?): List<DiscoverSection> = loaded.map { s ->
    val old = cached?.firstOrNull { it.category == s.category.name }
    if (s.error != null && old != null) s.copy(items = old.items, total = old.total) else s
}

/** A category's whole list, loaded a page at a time as it scrolls. */
data class RecListState(val items: List<RecItem> = emptyList(), val total: Int = 0, val loading: Boolean = true,
                        val error: String? = null, val endReached: Boolean = false)

class DiscoverCategoryViewModel(val category: RecCategory, private val recs: CoffeeRecs) : ViewModel() {

    private val loaded = MutableStateFlow(RecListState())
    private var job: Job? = null

    private val refresher = Refresher(viewModelScope)
    /** A pull to refresh is running. */
    val refreshing: StateFlow<Boolean> = refresher.refreshing

    /** Without the items dismissed since loading. */
    val state: StateFlow<RecListState> = combine(loaded, recs.dismissed) { s, dismissed ->
        s.copy(items = s.items.filterNot { hiddenBy(it, dismissed) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecListState())

    init {
        viewModelScope.launch { recs.ensureFeedbackLoaded() }
        loadMore()
    }

    /** Loads the list again from the start (pull to refresh); the old items stay until the first page arrives. */
    fun refresh() = refresher.refreshWith {
        job?.cancelAndJoin()
        try {
            val page = recs.page(category, offset = 0, limit = PAGE_SIZE)
            val items = page.items.distinctBy { it.mbid }
            loaded.value = RecListState(items = items, total = page.total, loading = false,
                    endReached = page.items.isEmpty() || page.items.size >= page.total)
            if (category.kind == RecKind.SONG) viewModelScope.launch { recs.refreshSession(items) }
        } catch (e: RecsException) {
            loaded.update { it.copy(loading = false, error = e.message ?: "Couldn't load") }
        }
    }

    /** Loads the next page (or retries the failed one). */
    fun loadMore() {
        val s = loaded.value
        if (job?.isActive == true || s.endReached || refresher.isRefreshing) return
        loaded.update { it.copy(loading = true, error = null) }
        job = viewModelScope.launch {
            try {
                val page = recs.page(category, offset = s.items.size, limit = PAGE_SIZE)
                loaded.update { old ->
                    // A rescore between pages can shift an item onto the next page too.
                    val seen = old.items.mapTo(HashSet()) { it.mbid }
                    val items = old.items + page.items.filter { seen.add(it.mbid) }
                    old.copy(items = items, total = page.total, loading = false,
                            endReached = page.items.isEmpty() || old.items.size + page.items.size >= page.total)
                }
            } catch (e: RecsException) {
                loaded.update { it.copy(loading = false, error = e.message ?: "Couldn't load") }
            }
        }
    }

    private companion object {
        const val PAGE_SIZE = 60
    }
}

/** Liked MBIDs, for the menus' "More like this" / "Remove like". */
fun CoffeeRecs.likedFlow() = feedback.map { map -> map.orEmpty().filterValues { it == "like" }.keys }
