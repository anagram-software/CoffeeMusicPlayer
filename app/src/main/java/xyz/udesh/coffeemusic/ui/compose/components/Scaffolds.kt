package xyz.udesh.coffeemusic.ui.compose.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TopAppBarColors
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.animation.core.tween
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import xyz.udesh.coffeemusic.ui.compose.LocalAppActions
import xyz.udesh.coffeemusic.ui.compose.theme.LocalSection

/**
 * The section's title on a rounded square in its accent colour (uppercase, 8dp corners), as in the
 * original app's toolbar and the web player's top bar.
 */
@Composable
fun SectionPill(title: String, modifier: Modifier = Modifier) {
    val section = LocalSection.current
    val background by animateColorAsState(section.accent, label = "pill")
    val content by animateColorAsState(section.onAccent, label = "pillText")
    Text(title.uppercase(), color = content, style = MaterialTheme.typography.titleSmall,
            modifier = modifier
                    .background(background, RoundedCornerShape(8.dp))
                    .padding(horizontal = 10.dp, vertical = 4.dp))
}

/**
 * Scaffold for the section pages: the [title] pill, [actions], then the settings button. With
 * [onBack] it gets a back button (Settings itself, opened over a page). [pageTitle] follows the
 * pill, for pages within a section (Library -> Albums).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopLevelScaffold(
        title: String,
        pageTitle: String? = null,
        actions: @Composable () -> Unit = {},
        floatingActionButton: @Composable () -> Unit = {},
        onBack: (() -> Unit)? = null,
        showSettings: Boolean = true,
        content: @Composable (PaddingValues) -> Unit
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val topBarScroll = remember(scrollBehavior) { TopBarScroll(scrollBehavior.nestedScrollConnection) }
    val focus = rememberScaffoldFocus()
    Scaffold(
            modifier = topBarScroll.scaffoldModifier,
            topBar = {
                TopAppBar(
                        modifier = focus.topBar,
                        title = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                SectionPill(title)
                                pageTitle?.let {
                                    Spacer(Modifier.width(12.dp))
                                    Text(it, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        },
                        navigationIcon = {
                            onBack?.let { IconButton(onClick = it) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back") } }
                        },
                        actions = { actions(); if (showSettings) SettingsButton() },
                        colors = fadingTopAppBarColors(scrollBehavior),
                        scrollBehavior = scrollBehavior)
            },
            floatingActionButton = floatingActionButton,
            content = { padding ->
                CompositionLocalProvider(LocalTopBarScroll provides topBarScroll) { ScaffoldFocusContent(focus, padding) { content(padding) } }
            })
}

/**
 * Top app bar colours that fade (300 ms) between the plain and scrolled container colours. The bar's
 * own animation, with the expressive motion scheme's quick effects spring, looks like a jump.
 * [transparentAtRest]: no container until something scrolls under the bar, so whatever reaches above
 * the content's top padding (the detail header artwork's shadow) isn't cut off by it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun fadingTopAppBarColors(scrollBehavior: TopAppBarScrollBehavior, transparentAtRest: Boolean = false): TopAppBarColors {
    val defaults = TopAppBarDefaults.topAppBarColors()
    val scrolled by remember(scrollBehavior) { derivedStateOf { scrollBehavior.state.overlappedFraction > 0.01f } }
    val rest = if (transparentAtRest) defaults.scrolledContainerColor.copy(alpha = 0f) else defaults.containerColor
    val container by animateColorAsState(if (scrolled) defaults.scrolledContainerColor else rest,
            tween(TopBarFadeMs), label = "topBarColor")
    return TopAppBarDefaults.topAppBarColors(containerColor = container, scrolledContainerColor = container)
}

private const val TopBarFadeMs = 300

/** Opens Settings; the last action in every section page's top app bar. */
@Composable
fun SettingsButton() {
    val actions = LocalAppActions.current
    IconButton(onClick = actions::openSettings) { Icon(Icons.Default.Settings, contentDescription = "Settings") }
}
