@file:OptIn(ExperimentalCoroutinesApi::class)

package com.udeshcoffee.android.ui.compose.discover

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.udeshcoffee.android.data.recs.CoffeeRecs
import com.udeshcoffee.android.data.recs.RecCategory
import com.udeshcoffee.android.data.recs.RecItem
import com.udeshcoffee.android.data.recs.RecKind
import com.udeshcoffee.android.data.recs.RecsException
import com.udeshcoffee.android.data.recs.hiddenBy
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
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

/** One Discover section: its first items, or why they couldn't be loaded. */
data class DiscoverSection(val category: RecCategory, val items: List<RecItem>, val total: Int, val error: String? = null)

sealed interface DiscoverState {
    /** No Coffee Recs address and key yet. */
    data object NotSetUp : DiscoverState
    data object Loading : DiscoverState
    /** [sections] in page order, without dismissed items; [error]: some (or all) sections failed. */
    data class Loaded(val sections: List<DiscoverSection>, val error: String?) : DiscoverState {
        val isEmpty get() = sections.all { it.items.isEmpty() }
    }
}

/** The Discover page: the first items of every [RecCategory], loaded together. */
class DiscoverViewModel(private val recs: CoffeeRecs) : ViewModel() {

    private val reload = MutableStateFlow(0)

    fun retry() { reload.value++ }

    val state: StateFlow<DiscoverState> = combine(recs.api, reload) { api, _ -> api }.flatMapLatest { api ->
        if (api == null) flowOf(DiscoverState.NotSetUp)
        else flow<List<DiscoverSection>?> {
            emit(null)
            recs.ensureFeedbackLoaded()
            val sections = coroutineScope {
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
            emit(sections)
        }.combine(recs.dismissed) { loaded, dismissed ->
            if (loaded == null) DiscoverState.Loading
            else {
                val sections = loaded.map { s -> s.copy(items = s.items.filterNot { hiddenBy(it, dismissed) }) }
                DiscoverState.Loaded(sections, sections.firstNotNullOfOrNull { it.error })
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DiscoverState.Loading)

    private fun sectionSize(category: RecCategory) = if (category.kind == RecKind.SONG) SONG_ROWS else CARDS

    companion object {
        /** Cards per horizontal section; "See all" has the rest. */
        const val CARDS = 15
        /** Song rows on the page (songs are a list, not a row of cards). */
        const val SONG_ROWS = 5
    }
}

/** A category's whole list, loaded a page at a time as it scrolls. */
data class RecListState(val items: List<RecItem> = emptyList(), val total: Int = 0, val loading: Boolean = true,
                        val error: String? = null, val endReached: Boolean = false)

class DiscoverCategoryViewModel(val category: RecCategory, private val recs: CoffeeRecs) : ViewModel() {

    private val loaded = MutableStateFlow(RecListState())
    private var job: Job? = null

    /** Without the items dismissed since loading. */
    val state: StateFlow<RecListState> = combine(loaded, recs.dismissed) { s, dismissed ->
        s.copy(items = s.items.filterNot { hiddenBy(it, dismissed) })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), RecListState())

    init {
        viewModelScope.launch { recs.ensureFeedbackLoaded() }
        loadMore()
    }

    /** Loads the next page (or retries the failed one). */
    fun loadMore() {
        val s = loaded.value
        if (job?.isActive == true || s.endReached) return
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
