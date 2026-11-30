package xyz.udesh.coffeemusic.ui.compose.discover

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import xyz.udesh.coffeemusic.data.recs.RecCategory
import xyz.udesh.coffeemusic.data.recs.RecItem
import xyz.udesh.coffeemusic.data.recs.RecKind
import xyz.udesh.coffeemusic.ui.compose.LocalAppActions
import xyz.udesh.coffeemusic.ui.compose.components.EmptyState
import xyz.udesh.coffeemusic.ui.compose.components.GridPadding
import xyz.udesh.coffeemusic.ui.compose.components.PageBottomPadding
import xyz.udesh.coffeemusic.ui.compose.components.PageLoadingIndicator
import xyz.udesh.coffeemusic.ui.compose.components.SectionHeader
import xyz.udesh.coffeemusic.ui.compose.components.TopLevelScaffold
import xyz.udesh.coffeemusic.ui.compose.components.RefreshBox
import xyz.udesh.coffeemusic.ui.compose.components.RefreshButton
import xyz.udesh.coffeemusic.ui.compose.components.withPageBottom
import xyz.udesh.coffeemusic.ui.compose.detail.ServerNotice
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import xyz.udesh.coffeemusic.data.recs.CoffeeRecs
import org.koin.core.parameter.parametersOf

private val CardWidth = 150.dp
private val ArtistWidth = 128.dp

/**
 * Discover: recommendations from Coffee Recs as Home-like sections (new releases, new songs, artists,
 * albums, songs, missing albums, new from recommended artists), each with "See all" for its whole list.
 * Songs are a short list rather than a row of cards.
 */
@Composable
fun DiscoverScreen(viewModel: DiscoverViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val app = LocalAppActions.current
    val actions = rememberRecActions()
    val liked = rememberLiked()
    val recs: CoffeeRecs = koinInject()

    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val canRefresh = state !is DiscoverState.NotSetUp

    TopLevelScaffold("Discover", actions = { RefreshButton(viewModel::refresh, canRefresh) }) { padding ->
        RefreshBox(refreshing, viewModel::refresh, Modifier.fillMaxSize(), enabled = canRefresh, indicatorTop = padding.calculateTopPadding()) {
            when (val s = state) {
                DiscoverState.NotSetUp -> RecsSetupPrompt(app::openSettings, modifier = Modifier.padding(padding), onHidePage = {
                    recs.setDiscoverHidden(true)
                    app.message("Discover is hidden. Turn it back on in Settings → Recommendations.")
                })
                DiscoverState.Loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
                is DiscoverState.Loaded -> when {
                    s.isEmpty && s.error != null -> Box(Modifier.padding(padding)) { ServerNotice(s.error, viewModel::retry) }
                    s.isEmpty && s.preparing -> EmptyState("Coffee Recs is preparing your recommendations from your library. They show up here when they're ready.",
                            Modifier.padding(padding), Icons.Default.Explore)
                    s.isEmpty -> EmptyState("Recommendations show up here after Coffee Recs finishes its first run", Modifier.padding(padding), Icons.Default.Explore)
                    else -> LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = PageBottomPadding)) {
                        s.error?.let { error -> item(key = "error") { ServerNotice("Some recommendations didn't load: $error", viewModel::retry) } }
                        for (section in s.sections) section(section, actions, liked, onSeeAll = { app.openDiscoverCategory(section.category) })
                    }
                }
            }
        }
    }
}

private fun LazyListScope.section(section: DiscoverSection, actions: RecActions, liked: Set<String>, onSeeAll: () -> Unit) {
    if (section.items.isEmpty()) return
    val category = section.category
    item(key = "header:${category.name}") {
        SectionHeader(category.title) { TextButton(onClick = onSeeAll) { Text("See all") } }
    }
    when (category.kind) {
        RecKind.SONG -> items(section.items, key = { "${category.name}:${it.mbid}" }) { RecSongRow(it, actions, it.mbid in liked, category.showDate) }
        RecKind.ARTIST -> item(key = "row:${category.name}") {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                items(section.items, key = { it.mbid }) { RecArtistCard(it, actions, it.mbid in liked, Modifier.width(ArtistWidth)) }
            }
        }
        RecKind.RELEASE -> item(key = "row:${category.name}") {
            LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                items(section.items, key = { it.mbid }) {
                    RecReleaseCard(it, actions, it.mbid in liked, category.showDate, Modifier.width(CardWidth))
                }
            }
        }
    }
}

/** A Discover category's whole list: releases in a grid, artists and songs in a list. Loads more near the end. */
@Composable
fun DiscoverCategoryScreen(category: RecCategory) {
    val viewModel: DiscoverCategoryViewModel = koinViewModel(key = "discover:${category.name}") { parametersOf(category) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val app = LocalAppActions.current
    val actions = rememberRecActions()
    val liked = rememberLiked()

    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()

    TopLevelScaffold("Discover", pageTitle = category.title, onBack = { app.back() }, actions = { RefreshButton(viewModel::refresh) }) { padding ->
        RefreshBox(refreshing, viewModel::refresh, Modifier.fillMaxSize(), indicatorTop = padding.calculateTopPadding()) {
            when {
                state.items.isEmpty() && state.loading -> Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { PageLoadingIndicator() }
                state.items.isEmpty() && state.error != null -> Box(Modifier.padding(padding)) { ServerNotice(state.error!!, viewModel::loadMore) }
                state.items.isEmpty() -> EmptyState(category.empty, Modifier.padding(padding), Icons.Default.Explore)
                category.kind == RecKind.RELEASE -> {
                    val grid = rememberLazyGridState()
                    val nearEnd by remember { derivedStateOf { (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= grid.layoutInfo.totalItemsCount - 10 } }
                    LaunchedEffect(nearEnd, state.items.size) { if (nearEnd) viewModel.loadMore() }
                    LazyVerticalGrid(GridCells.Adaptive(CardWidth), state = grid, modifier = Modifier.fillMaxSize().padding(top = padding.calculateTopPadding()),
                            contentPadding = GridPadding, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        item(span = { GridItemSpan(maxLineSpan) }, key = "count") { Count(state.total) }
                        items(state.items, key = { it.mbid }) { RecReleaseCard(it, actions, it.mbid in liked, category.showDate) }
                        listFooter(state, viewModel::loadMore)?.let { footer -> item(span = { GridItemSpan(maxLineSpan) }, key = "footer") { footer() } }
                    }
                }
                else -> {
                    val list = rememberLazyListState()
                    val nearEnd by remember { derivedStateOf { (list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= list.layoutInfo.totalItemsCount - 10 } }
                    LaunchedEffect(nearEnd, state.items.size) { if (nearEnd) viewModel.loadMore() }
                    LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = padding.withPageBottom()) {
                        item(key = "count") { Count(state.total, Modifier.padding(horizontal = 16.dp)) }
                        items(state.items, key = { it.mbid }) { item: RecItem ->
                            if (category.kind == RecKind.ARTIST) RecArtistRow(item, actions, item.mbid in liked)
                            else RecSongRow(item, actions, item.mbid in liked, category.showDate)
                        }
                        listFooter(state, viewModel::loadMore)?.let { footer -> item(key = "footer") { footer() } }
                    }
                }
            }
        }
    }
}

/** A spinner while the next page loads, or its error with Retry. */
private fun listFooter(state: RecListState, retry: () -> Unit): (@Composable () -> Unit)? = when {
    state.error != null -> ({ ServerNotice(state.error, retry) })
    state.loading -> ({ Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { PageLoadingIndicator() } })
    else -> null
}

@Composable
private fun Count(total: Int, modifier: Modifier = Modifier) {
    Text(if (total == 1) "1 recommendation" else "$total recommendations",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(vertical = 4.dp))
}
