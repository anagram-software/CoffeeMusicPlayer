package xyz.udesh.coffeemusic.ui.compose.theme

import androidx.compose.runtime.collectAsState
import xyz.udesh.coffeemusic.utils.CoverArt
import xyz.udesh.coffeemusic.utils.CoverArtCache
import android.os.Build
import com.materialkolor.dynamicColorScheme
import com.materialkolor.ktx.animateColorScheme
import com.materialkolor.ktx.toColor
import com.materialkolor.hct.Hct
import com.materialkolor.palettes.TonalPalette
import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.ui.platform.LocalContext
import androidx.palette.graphics.Palette
import com.materialkolor.PaletteStyle
import com.materialkolor.dynamiccolor.ColorSpec
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import xyz.udesh.coffeemusic.model.Song
import xyz.udesh.coffeemusic.utils.artworkData
import xyz.udesh.coffeemusic.utils.loadBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val CoffeeBrown = Color(0xFF8D5B3C)

private val FallbackDark = darkColorScheme(primary = Color(0xFFFFB68F), secondary = Color(0xFFE6BEAA), tertiary = Color(0xFFCDC991))
private val FallbackLight = lightColorScheme(primary = CoffeeBrown, secondary = Color(0xFF765849), tertiary = Color(0xFF656032))

/**
 * App theme. With a [seedColor] (taken from the playing song's artwork) the whole colour scheme
 * is generated from it; otherwise Material You wallpaper colours (Android 12+) or the app palette.
 */
@Composable
fun CoffeeTheme(seedColor: Color? = null, darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val context = LocalContext.current
    val scheme = remember(seedColor, darkTheme) {
        when {
            // TonalSpot keeps the artwork's hue (materialkolor's expressive default shifts it).
            seedColor != null -> dynamicColorScheme(seedColor, darkTheme, primary = if (darkTheme) null else lightAccent(seedColor),
                    style = PaletteStyle.TonalSpot, specVersion = ColorSpec.SpecVersion.Default)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
                if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            darkTheme -> FallbackDark
            else -> FallbackLight
        }
    }
    // One theme call whatever the seed: switching between two theme composables would rebuild
    // everything inside (the whole app, losing every page's state) when the first song starts.
    // The colours change with the song as its artwork does in the player (SongChangeFade), not with a quick spring.
    MaterialExpressiveTheme(colorScheme = animateColorScheme(scheme, animationSpec = { SongChangeFade.colorSpec }),
            motionScheme = MotionScheme.expressive(), typography = AppTypography, content = content)
}

/**
 * The light theme's primary key colour for [seed]: its hue with the chroma capped. The primary palette keeps
 * the seed's own chroma, so vivid reds, pinks and purples (which reach far higher chroma than blues or greens)
 * would give near-pure accents at light tone 40 that glare against the pale, tinted player. Dark themes use a
 * pale tone of the palette, which stays soft, so they keep the seed as it is.
 */
internal fun lightAccent(seed: Color): Color {
    val hct = Hct.fromInt(seed.toArgb())
    return Hct.from(hct.hue, minOf(hct.chroma, LIGHT_ACCENT_MAX_CHROMA), hct.tone).toColor()
}

private const val LIGHT_ACCENT_MAX_CHROMA = 56.0

/**
 * How the player changes from one song to the next: artwork, backdrop, title and the artwork-seeded
 * colours fade together. Long and even (ease in and out), because the standard easing makes most of
 * the change at once, which reads as a jump.
 */
object SongChangeFade {
    const val DURATION_MS = 650
    fun <T> spec(): TweenSpec<T> = tween(DURATION_MS, easing = EaseInOut)
    val colorSpec: TweenSpec<Color> = spec()
}

/** A seed colour extracted from [song]'s artwork, or null while loading / without artwork. */
@Composable
fun rememberArtworkSeed(song: Song?): Color? = rememberArtworkSeed(song?.artworkData())

/**
 * A seed colour extracted from an artwork model ([Song.artworkData], [xyz.udesh.coffeemusic.model.Album.artworkData],
 * an image file...), or null while loading / without artwork. [data] (a value type) and [key] key the work.
 */
@Composable
fun rememberArtworkSeed(data: Any?, key: Any? = null): Color? {
    val context = LocalContext.current
    var seed by remember { mutableStateOf<Color?>(null) }
    // After a pull to refresh, server artwork is fetched again (it may have changed under the same ID).
    val generation by CoverArtCache.generation.collectAsState()
    val refreshKey = if (data is CoverArt) generation else 0
    val firstKey = remember(data) { refreshKey }
    LaunchedEffect(data, key, refreshKey) {
        if (data == null) {
            seed = null
            return@LaunchedEffect
        }
        val bitmap = loadBitmap(context, data, size = 128, fresh = refreshKey != firstKey)
        seed = bitmap?.let {
            withContext(Dispatchers.Default) {
                val palette = Palette.from(it).generate()
                (palette.vibrantSwatch ?: palette.dominantSwatch)?.rgb?.let { rgb -> Color(rgb) }
            }
        }
    }
    return seed
}

/**
 * A page in its artwork's colours (album, artist): the whole colour scheme, surfaces included, is
 * generated from [seed], as the player's is from the playing song. Without a seed (loading, no
 * artwork) the section's colours stay; changes animate.
 */
@Composable
fun ArtworkTint(seed: Color?, darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val target = remember(seed, darkTheme) { seed?.let { artworkColorScheme(it, darkTheme) } } ?: base
    MaterialExpressiveTheme(colorScheme = animateColorScheme(target), motionScheme = MotionScheme.expressive(), typography = AppTypography) {
        SharePageColors()
        content()
    }
}

/**
 * A colour scheme from [seed] whose surfaces clearly carry its hue: the default style keeps them
 * nearly grey (neutral chroma ~6), so the neutral palettes get the seed's hue at a higher chroma.
 * Light backgrounds (tone 98) can hold almost no colour, so in light mode the page sits at tone 95.
 */
internal fun artworkColorScheme(seed: Color, darkTheme: Boolean): ColorScheme {
    val hue = Hct.fromInt(seed.toArgb()).hue
    val neutral = TonalPalette.fromHueAndChroma(hue, ARTWORK_NEUTRAL_CHROMA)
    val scheme = dynamicColorScheme(seed, darkTheme,
            neutral = neutral.keyColor.toColor(),
            neutralVariant = Hct.from(hue, ARTWORK_NEUTRAL_VARIANT_CHROMA, 50.0).toColor())
    if (darkTheme) return scheme
    val page = Color(neutral.tone(LIGHT_PAGE_TONE))
    return scheme.copy(background = page, surface = page)
}

/**
 * A container colour in [accent]'s hue, as strong as an album page's ([artworkColorScheme]'s neutral chroma), for a
 * card that should carry the artwork's colour inside a theme whose surfaces are nearly grey (the player's). A little
 * lighter than surfaceContainerHigh in dark mode, so it still sits above the player's artwork backdrop.
 */
internal fun artworkContainer(accent: Color, darkTheme: Boolean): Color =
        Color(TonalPalette.fromHueAndChroma(Hct.fromInt(accent.toArgb()).hue, ARTWORK_NEUTRAL_CHROMA)
                .tone(if (darkTheme) DARK_CONTAINER_TONE else LIGHT_CONTAINER_TONE))

private const val ARTWORK_NEUTRAL_CHROMA = 16.0
private const val DARK_CONTAINER_TONE = 24
private const val LIGHT_CONTAINER_TONE = 92
private const val ARTWORK_NEUTRAL_VARIANT_CHROMA = 20.0
private const val LIGHT_PAGE_TONE = 95
