package xyz.udesh.coffeemusic.ui.compose

import xyz.udesh.coffeemusic.ui.compose.player.MotionPrefetch
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldLayout
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuite
import androidx.compose.material3.Surface
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteItem
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import xyz.udesh.coffeemusic.ui.compose.player.RailMiniPlayer
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.NavController
import androidx.compose.runtime.DisposableEffect
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import xyz.udesh.coffeemusic.data.DataRepository
import xyz.udesh.coffeemusic.data.MediaRepository
import xyz.udesh.coffeemusic.data.download.DownloadRepository
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.ui.compose.components.AppDialogHost
import xyz.udesh.coffeemusic.ui.compose.components.LocalDownloadedIds
import xyz.udesh.coffeemusic.ui.compose.components.OptionsMenuHost
import xyz.udesh.coffeemusic.ui.compose.detail.AlbumDetailScreen
import xyz.udesh.coffeemusic.ui.compose.detail.ArtistDetailScreen
import xyz.udesh.coffeemusic.ui.compose.detail.GenreDetailScreen
import xyz.udesh.coffeemusic.ui.compose.detail.PlaylistAddSongsScreen
import xyz.udesh.coffeemusic.ui.compose.detail.PlaylistDetailScreen
import xyz.udesh.coffeemusic.ui.compose.editor.EditorScreen
import xyz.udesh.coffeemusic.ui.compose.home.HomeScreen
import xyz.udesh.coffeemusic.ui.compose.library.LibraryScreen
import xyz.udesh.coffeemusic.ui.compose.navigation.AlbumRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.ArtistRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.EditorRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.GenreRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.HomeRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.PageTransitions
import androidx.compose.ui.platform.LocalDensity
import xyz.udesh.coffeemusic.ui.compose.navigation.LibraryRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.PlaylistAddSongsRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.PlaylistRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.SearchRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.DiscoverRoute
import xyz.udesh.coffeemusic.ui.compose.navigation.DiscoverCategoryRoute
import xyz.udesh.coffeemusic.ui.compose.discover.DiscoverScreen
import xyz.udesh.coffeemusic.ui.compose.discover.DiscoverCategoryScreen
import xyz.udesh.coffeemusic.data.recs.RecCategory
import xyz.udesh.coffeemusic.ui.compose.navigation.SettingsRoute
import xyz.udesh.coffeemusic.ui.compose.player.MiniPlayer
import xyz.udesh.coffeemusic.ui.compose.player.PlayerScreen
import xyz.udesh.coffeemusic.ui.compose.player.PlayerSheetHost
import xyz.udesh.coffeemusic.ui.compose.player.playerSheetDraggable
import xyz.udesh.coffeemusic.ui.compose.player.rememberPlayerSheetFling
import xyz.udesh.coffeemusic.ui.compose.player.rememberPlayerSheetState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.material3.LocalRippleThemeConfiguration
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import xyz.udesh.coffeemusic.ui.compose.components.FocusRing
import xyz.udesh.coffeemusic.ui.compose.components.rememberNoTouchscreen
import xyz.udesh.coffeemusic.ui.compose.components.isKeyboardNavigation
import xyz.udesh.coffeemusic.ui.compose.player.PlayerSheetValue
import androidx.compose.foundation.focusGroup
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.focusRestorer
import androidx.compose.ui.focus.onFocusChanged
import kotlinx.coroutines.launch
import androidx.compose.ui.input.key.onPreviewKeyEvent
import xyz.udesh.coffeemusic.ui.compose.components.LocalPageFocus
import xyz.udesh.coffeemusic.ui.compose.components.PageFocus
import xyz.udesh.coffeemusic.ui.compose.player.RailMiniPlayerHeight
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow
import xyz.udesh.coffeemusic.ui.compose.search.SearchScreen
import xyz.udesh.coffeemusic.ui.compose.settings.SettingsScreen
import xyz.udesh.coffeemusic.ui.compose.theme.CoffeeTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.runtime.movableContentOf
import xyz.udesh.coffeemusic.ui.compose.theme.LocalPageColors
import xyz.udesh.coffeemusic.ui.compose.theme.PageColors
import xyz.udesh.coffeemusic.ui.compose.theme.Section
import xyz.udesh.coffeemusic.ui.compose.theme.SectionTheme
import xyz.udesh.coffeemusic.ui.compose.theme.rememberArtworkSeed
import xyz.udesh.coffeemusic.ui.compose.library.LibraryCategory
import xyz.udesh.coffeemusic.ui.compose.library.LibraryCategoryScreen
import xyz.udesh.coffeemusic.ui.compose.navigation.LibraryCategoryRoute
import org.koin.compose.koinInject
import xyz.udesh.coffeemusic.data.recs.CoffeeRecs

private data class TopLevel(val label: String, val icon: ImageVector, val route: Any, val section: Section)

private const val DISCOVER_LABEL = "Discover"

/**
 * The navigation bar's destinations. Discover needs the music server (Coffee Recs reads its
 * library) and can be turned off by the user.
 */
private fun topLevels(showDiscover: Boolean) = listOfNotNull(
        TopLevel("Home", Icons.Default.Home, HomeRoute, Section.HOME),
        TopLevel(DISCOVER_LABEL, Icons.Default.Explore, DiscoverRoute, Section.DISCOVER).takeIf { showDiscover },
        TopLevel("Library", Icons.Default.LibraryMusic, LibraryRoute, Section.LIBRARY),
        TopLevel("Search", Icons.Default.Search, SearchRoute, Section.SEARCH))

/** Root of the Compose UI. [onDeleteSongs] asks the user to confirm deleting files (activity result). */
@Composable
fun CoffeeApp(onDeleteSongs: (List<Song>) -> Unit, playerExpandedRequest: Boolean = false) {
    val playerState by rememberPlayerState()
    // The artwork's colours theme the navigation bar, mini player and full player; pages use their section's accent.
    val seed = rememberArtworkSeed(playerState.song)

    run {
        val navController = rememberNavController()
        val context = LocalContext.current
        val scope = rememberCoroutineScope()
        val snackbar = remember { SnackbarHostState() }
        val playerSheet = rememberPlayerSheetState(initiallyExpanded = playerExpandedRequest)
        val dataRepository: DataRepository = koinInject()
        val mediaRepository: MediaRepository = koinInject()
        val subsonic: xyz.udesh.coffeemusic.data.subsonic.SubsonicRepository = koinInject()
        val sourceStore: xyz.udesh.coffeemusic.data.source.MusicSourceStore = koinInject()
        val downloads: DownloadRepository = koinInject()
        val downloadedIds by downloads.downloadedIds.collectAsStateWithLifecycle()
        val actions = remember(navController) {
            AppActions(context, sourceStore.isServer, navController, scope, dataRepository, mediaRepository, subsonic, downloads, snackbar, onDeleteSongs) { expand ->
                scope.launch { if (expand) playerSheet.expand() else playerSheet.collapse() }
            }
        }
        // The source is read once (switching it restarts the activity task); Discover can be turned off and on any time.
        val recs: CoffeeRecs = koinInject()
        val discoverHidden by recs.discoverHidden.collectAsStateWithLifecycle()
        val topLevels = remember(discoverHidden) { topLevels(sourceStore.isServer && !discoverHidden) }
        // Until a music source is set up, open Settings (sign-in form) over Home and keep the music screens empty.
        val configured = remember { sourceStore.isConfigured }
        var setupOpened by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            if (!configured && !setupOpened) {
                setupOpened = true
                actions.openSettings()
            }
        }
        val density = LocalDensity.current
        val transitions = remember(density) { PageTransitions(density) }
        DisposableEffect(navController, transitions) {
            val listener = NavController.OnDestinationChangedListener { _, destination, _ -> transitions.onDestinationChanged(destination) }
            navController.addOnDestinationChangedListener(listener)
            onDispose { navController.removeOnDestinationChangedListener(listener) }
        }
        val needsSetup: @Composable (@Composable () -> Unit) -> Unit = { screen ->
            if (configured) screen() else SetupNeeded(onOpenSettings = actions::openSettings)
        }
        val backStack by navController.currentBackStackEntryAsState()
        val destination = backStack?.destination
        // Detail screens keep the section they were opened from highlighted.
        // Kept by label, as the tabs can change (Discover turned on or off).
        var currentTopLabel by rememberSaveable { mutableStateOf(topLevels[0].label) }
        topLevels.firstOrNull { top -> destination?.hierarchy?.any { it.hasRoute(top.route::class) } == true }
                ?.let { currentTopLabel = it.label }
        val currentTop = topLevels.indexOfFirst { it.label == currentTopLabel }.coerceAtLeast(0)
        // D-pad: pages take focus when they open, except those opened by a tab press (focus stays on the tab).
        val tabPress = remember { TabPress() }
        val onTabPressed = {
            tabPress.pending = true
            transitions.onTabPressed()
        }
        val page: @Composable (@Composable () -> Unit) -> Unit = { content -> FocusPage(tabPress, content) }
        /*
         * Each tab keeps its own back stack. Switching to another tab saves the current tab's pages
         * (detail pages and Settings included) and restores where the other tab was. Pressing the tab
         * you're already on goes back to its own page, closing the pages opened over it. Pages keep their
         * state either way (e.g. the Library's selected tab and scroll position).
         */
        val navigateTop: (Int) -> Unit = { index ->
            val root = topLevels[index].route
            if (index == currentTop) {
                // Already on the tab's own page: nothing to do (and no navigation to mark).
                if (destination?.hasRoute(root::class) != true) {
                    onTabPressed()
                    navController.popBackStack(root, inclusive = false)
                }
            } else {
                onTabPressed()
                // The restored page may be a detail page, which doesn't identify its tab: set it here.
                currentTopLabel = topLevels[index].label
                navController.navigate(root) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }
        // Discover turned off (from its own page or Settings): leave its tab for Home and forget its pages.
        LaunchedEffect(discoverHidden) {
            if (!discoverHidden) return@LaunchedEffect
            if (currentTopLabel == DISCOVER_LABEL) {
                onTabPressed()
                currentTopLabel = topLevels[0].label
                navController.navigate(HomeRoute) {
                    popUpTo(navController.graph.findStartDestination().id)
                    launchSingleTop = true
                }
            }
            navController.clearBackStack(DiscoverRoute)
        }
        // Accent for the page: its own for Settings, the editor and playlists, else the section it was opened from.
        val section = when {
            destination?.hasRoute(SettingsRoute::class) == true -> Section.SETTINGS
            destination?.hasRoute(EditorRoute::class) == true -> Section.EDIT
            destination?.hasRoute(PlaylistRoute::class) == true || destination?.hasRoute(PlaylistAddSongsRoute::class) == true -> Section.PLAYLISTS
            else -> topLevels[currentTop].section
        }

        // Nothing to show: put the player away without animating.
        LaunchedEffect(playerState.song == null) { if (playerState.song == null && playerState.connected) playerSheet.snapCollapsed() }
        val sheetFling = rememberPlayerSheetFling(playerSheet)

        // D-pad (Android TV): the full player takes focus when it opens (on play/pause, see PlayerSheetHost)
        // and hands it back to the mini player when it closes.
        val miniPlayerFocus = remember { FocusRequester() }
        val playerFocus = remember { FocusRequester() }
        val keyboard = isKeyboardNavigation()
        var playerWasExpanded by remember { mutableStateOf(false) }
        LaunchedEffect(playerSheet.currentValue) {
            if (playerSheet.currentValue == PlayerSheetValue.Expanded) playerWasExpanded = true
            else if (playerWasExpanded) {
                playerWasExpanded = false
                if (keyboard) {
                    // Once the full player has left the screen: its focus going away mid-way would drop this one.
                    snapshotFlow { playerSheet.isVisible }.first { !it }
                    withFrameNanos { }
                    runCatching { miniPlayerFocus.requestFocus() }
                }
            }
        }

        val pageColors = remember { PageColors() }
        SectionTheme(section) { CompositionLocalProvider(LocalAppActions provides actions, LocalDownloadedIds provides downloadedIds, LocalPageColors provides pageColors,
                LocalRippleThemeConfiguration provides FocusRing) {
            Box(Modifier.fillMaxSize().onSizeChanged { playerSheet.updateHeight(it.height.toFloat()) }) {
                // The navigation bar (down through the system navigation area) and the mini player share the
                // artwork's colours and one container colour, so they read as one surface; pages keep their section.
                CoffeeTheme(seedColor = seed) {
                val barColor = MaterialTheme.colorScheme.surfaceContainer
                // A bar on narrow windows, a rail on wide ones (tablets in landscape, TV). On TV the rail's tabs
                // are centred and the mini player is a compact one at the top of the rail; phones and tablets
                // keep top-aligned tabs and the mini player under the content.
                val suiteType = NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfo())
                val tv = rememberNoTouchscreen()
                val rail = tv && suiteType != NavigationSuiteType.NavigationBar && suiteType != NavigationSuiteType.ShortNavigationBarCompact &&
                        suiteType != NavigationSuiteType.ShortNavigationBarMedium && suiteType != NavigationSuiteType.None
                val onExpandPlayer = { scope.launch { playerSheet.expand() }; Unit }
                // Room for the tabs (up to 64dp each) between two rail player spaces.
                val windowHeight = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
                val railBalanced = windowHeight >= RailMiniPlayerHeight * 2 + 64.dp * topLevels.size
                // The layout and the suite separately rather than NavigationSuiteScaffold: its primary action
                // slot is composed twice (in the rail and in the scaffold's own layout), and the mini player
                // must exist once (it holds a focus requester).
                Surface(color = NavigationSuiteScaffoldDefaults.containerColor, contentColor = NavigationSuiteScaffoldDefaults.contentColor) {
                NavigationSuiteScaffoldLayout(
                        navigationSuiteType = suiteType,
                        navigationSuite = {
                            NavigationSuite(
                                    navigationSuiteType = suiteType,
                                    colors = NavigationSuiteDefaults.colors(
                                            navigationBarContainerColor = barColor, navigationRailContainerColor = barColor),
                                    verticalArrangement = if (rail) Arrangement.Center else NavigationSuiteDefaults.verticalArrangement,
                                    // The rail player's space is kept whether or not anything plays, so the tabs
                                    // don't move when playback starts or the queue empties.
                                    primaryActionContent = {
                                        if (rail) Box(Modifier.height(RailMiniPlayerHeight), contentAlignment = Alignment.TopCenter) {
                                            RailMiniPlayer(onExpand = onExpandPlayer, focusRequester = miniPlayerFocus,
                                                    modifier = Modifier.graphicsLayer { alpha = 1f - playerSheet.progress })
                                        }
                                    }) {
                                topLevels.forEachIndexed { index, top ->
                                    NavigationSuiteItem(
                                            navigationSuiteType = suiteType,
                                            selected = index == currentTop,
                                            onClick = { navigateTop(index) },
                                            icon = { Icon(top.icon, contentDescription = null) },
                                            label = { Text(top.label) })
                                }
                                // The same space under the tabs centres them on the screen, where there's room for it.
                                if (rail && railBalanced) Spacer(Modifier.height(RailMiniPlayerHeight))
                            }
                        }) {
                    // A bottom bar covers the system navigation area, so pages (their Scaffolds) mustn't pad for it again.
                    val bottomBar = suiteType == NavigationSuiteType.NavigationBar || suiteType == NavigationSuiteType.ShortNavigationBarCompact ||
                            suiteType == NavigationSuiteType.ShortNavigationBarMedium
                    Column(Modifier.fillMaxSize().then(if (bottomBar)
                        Modifier.consumeWindowInsets(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom)) else Modifier)) {
                        Box(Modifier.weight(1f)) { SectionTheme(section) { Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                            NavHost(navController, startDestination = HomeRoute,
                                    enterTransition = transitions.enter, exitTransition = transitions.exit,
                                    popEnterTransition = transitions.popEnter, popExitTransition = transitions.popExit,
                                    predictivePopEnterTransition = transitions.predictivePopEnter,
                                    predictivePopExitTransition = transitions.predictivePopExit) {
                                composable<HomeRoute> { page { needsSetup { HomeScreen() } } }
                                composable<LibraryRoute> { page { needsSetup { LibraryScreen() } } }
                                composable<SearchRoute> { page { needsSetup { SearchScreen() } } }
                                composable<DiscoverRoute> { page { needsSetup { DiscoverScreen() } } }
                                composable<DiscoverCategoryRoute> { page { DiscoverCategoryScreen(RecCategory.valueOf(it.toRoute<DiscoverCategoryRoute>().category)) } }
                                composable<SettingsRoute> { page { SettingsScreen() } }
                                composable<LibraryCategoryRoute> { page { LibraryCategoryScreen(LibraryCategory.valueOf(it.toRoute<LibraryCategoryRoute>().category)) } }
                                composable<AlbumRoute> { page { val r = it.toRoute<AlbumRoute>(); AlbumDetailScreen(r.albumId, r.title, r.remoteId, r.coverArt) } }
                                composable<ArtistRoute> { page { val r = it.toRoute<ArtistRoute>(); ArtistDetailScreen(r.artistId, r.name, r.remoteId, r.coverArt) } }
                                composable<GenreRoute> { page { val r = it.toRoute<GenreRoute>(); GenreDetailScreen(r.genreId, r.name, r.remote) } }
                                composable<PlaylistRoute> { page { val r = it.toRoute<PlaylistRoute>(); PlaylistDetailScreen(r.playlistId, r.type, r.title, r.remoteId, r.readonly, r.coverArt) } }
                                composable<PlaylistAddSongsRoute> { page { val r = it.toRoute<PlaylistAddSongsRoute>(); PlaylistAddSongsScreen(r.playlistId, r.title) } }
                                composable<EditorRoute> { page { EditorScreen(it.toRoute<EditorRoute>().songId) } }
                            }
                            SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(8.dp))
                        } } }
                        // Drag up to pull the full player out of it; fades as the player covers it.
                        if (!rail) MiniPlayer(onExpand = onExpandPlayer,
                                containerColor = barColor,
                                modifier = Modifier
                                        .graphicsLayer { alpha = 1f - playerSheet.progress }
                                        .focusRequester(miniPlayerFocus)
                                        .playerSheetDraggable(playerSheet, sheetFling))
                    }
                }
                }
                }
                // Motion artwork is looked up while the song plays, so the full player opens with it.
                MotionPrefetch(playerState.song, next = playerState.queue.getOrNull(playerState.index + 1))
                if (playerState.song != null) {
                    CoffeeTheme(seedColor = seed) {
                        PlayerSheetHost(playerSheet, initialFocus = playerFocus) {
                            PlayerScreen(onCollapse = { scope.launch { playerSheet.collapse() } }, initialFocus = playerFocus)
                        }
                    }
                }
                // Menus and dialogs take the colours of what they open over: the full player's, else the
                // page's own (artwork-tinted pages, Favorites), else the section's.
                val pageScheme = pageColors.scheme
                // Movable, so an open dialog keeps its state if the colours' source changes under it.
                val overlays = remember(actions) { movableContentOf { OptionsMenuHost(actions); AppDialogHost(actions) } }
                when {
                    playerState.song != null && playerSheet.isVisible -> CoffeeTheme(seedColor = seed, content = overlays)
                    pageScheme != null -> MaterialExpressiveTheme(colorScheme = pageScheme, motionScheme = MotionScheme.expressive(),
                            typography = MaterialTheme.typography, content = overlays)
                    else -> overlays()
                }
            }
        } }
    }
}

/** Whether the page being opened came from a tab press (read once by that page's [FocusPage]). */
private class TabPress {
    var pending = true // The first page at launch leaves focus where the system puts it (the navigation rail).
}

/**
 * A page that takes D-pad focus when it opens (Android TV), so focus moves from the item that opened
 * it into the new page instead of falling back to the navigation rail: on the control the page asks
 * for ([PageFocus], e.g. Play on detail pages), also when coming back to it; else the item that had
 * focus before, as far as [focusRestorer] can tell (it only remembers the page's direct child, so
 * often the first control). Pages opened by a tab press leave focus on the tab.
 */
@Composable
private fun FocusPage(tabPress: TabPress, content: @Composable () -> Unit) {
    val requester = remember { FocusRequester() }
    val pageFocus = remember { PageFocus() }
    val keyboard = isKeyboardNavigation()
    val hasFocus = remember { BooleanArray(1) }
    val keyPressed = remember { BooleanArray(1) }
    LaunchedEffect(Unit) {
        val fromTab = tabPress.pending
        tabPress.pending = false
        if (!keyboard || fromTab) return@LaunchedEffect
        // Lists compose their items in the first layouts, and pages may still be loading (with the wanted
        // control missing or disabled): retry for up to ~2 s, focusing the page's first control meanwhile,
        // until the user presses a key.
        repeat(120) {
            if (keyPressed[0]) return@LaunchedEffect
            if (pageFocus.wanted && runCatching { pageFocus.requester.requestFocus() }.getOrDefault(false)) return@LaunchedEffect
            if (!hasFocus[0]) {
                runCatching { requester.requestFocus() }
                if (hasFocus[0] && !pageFocus.wanted) return@LaunchedEffect
            }
            withFrameNanos { }
        }
    }
    CompositionLocalProvider(LocalPageFocus provides pageFocus) {
        Box(Modifier
                .fillMaxSize()
                .onPreviewKeyEvent { keyPressed[0] = true; false }
                .onFocusChanged { hasFocus[0] = it.hasFocus }
                .focusRequester(requester)
                .focusRestorer()
                .focusGroup()) { content() }
    }
}

/** Shown on the music screens until a music source is set up in Settings. */
@Composable
private fun SetupNeeded(onOpenSettings: () -> Unit) {
    Column(Modifier.fillMaxSize().safeDrawingPadding().padding(32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
            horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.LibraryMusic, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Text("Choose where your music comes from", style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Text("Connect to your music server, or use the music on this device.", textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        Button(onClick = onOpenSettings) { Text("Open settings") }
    }
}
