package xyz.udesh.coffeemusic.ui.compose.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp

/**
 * A play/pause icon that morphs between the two: the play triangle is drawn as two halves, which
 * slide apart and square off into the pause bars (and back). Same artwork and 24-unit grid as
 * Material's PlayArrow and Pause icons, so it lines up where those were.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlayPauseIcon(isPlaying: Boolean, modifier: Modifier = Modifier, size: Dp = 24.dp, tint: Color = LocalContentColor.current) {
    // 0 = play, 1 = pause. The expressive spatial spring, as the button's shape uses.
    val progress by animateFloatAsState(if (isPlaying) 1f else 0f, MaterialTheme.motionScheme.fastSpatialSpec(), label = "play/pause")
    val path = remember { Path() }
    Canvas(modifier.size(size).semantics {
        contentDescription = if (isPlaying) "Pause" else "Play"
        role = Role.Image
    }) {
        val scale = this.size.minDimension / 24f
        // The spring overshoots; past either end the halves would turn inside out (a spike at the tip).
        val t = progress.coerceIn(0f, 1f)
        path.reset()
        for (half in 0..1) {
            for (i in 0..3) {
                val (px, py) = Play[half][i]
                val (qx, qy) = Pause[half][i]
                val x = lerp(px, qx, t) * scale
                val y = lerp(py, qy, t) * scale
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
        }
        drawPath(path, tint)
    }
}

// Corners in the same order (top start, top end, bottom end, bottom start) for each half.
// Play: the triangle (8,5)-(19,12)-(8,19), split at x = 13.5 (where its top edge is at y = 8.5).
private val Play = arrayOf(
        arrayOf(8f to 5f, 13.5f to 8.5f, 13.5f to 15.5f, 8f to 19f),
        arrayOf(13.5f to 8.5f, 19f to 12f, 19f to 12f, 13.5f to 15.5f))

// Pause: two 4 × 14 bars.
private val Pause = arrayOf(
        arrayOf(6f to 5f, 10f to 5f, 10f to 19f, 6f to 19f),
        arrayOf(14f to 5f, 18f to 5f, 18f to 19f, 14f to 19f))
