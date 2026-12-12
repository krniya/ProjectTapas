package app.tapas.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tapas.ui.theme.TapasColors
import app.tapas.ui.theme.TapasTheme

/** What a single bead shows. The same vocabulary is used by the heatmap, mala strand and legend. */
@Immutable
sealed interface BeadLook {
    /** A scored day or a habit's level: index 0–4 into the heat ramp. */
    data class Level(val level: Int) : BeadLook

    /** Partly dyed from the bottom up: progress toward today's target, 0–1. */
    data class Dyed(val fraction: Float) : BeadLook

    /** A planned rest day: a turmeric ring, distinct by shape as well as colour. */
    data object Rest : BeadLook

    /** A day still to come: a dashed outline. */
    data object Future : BeadLook

    /** Nothing to judge (before a habit existed, an off day): a faint dot that keeps the grid's shape. */
    data object Empty : BeadLook

    /** Padding outside the displayed range: drawn as nothing at all. */
    data object Blank : BeadLook
}

/**
 * Maps a completion fraction to a heat level, using the buckets in SPEC.md §2.4:
 * 0 → none, up to 25% → 1, up to 50% → 2, under 100% → 3, 100% → 4.
 */
fun heatLevel(fraction: Float): Int = when {
    fraction.isNaN() || fraction <= 0f -> 0
    fraction <= 0.25f -> 1
    fraction <= 0.5f -> 2
    fraction < 1f -> 3
    else -> 4
}

/**
 * Draws one bead centred at [center]. Kept as a [DrawScope] extension so the heatmap
 * can paint hundreds of beads in a few canvases instead of hundreds of composables.
 */
fun DrawScope.drawBead(
    look: BeadLook,
    center: Offset,
    radius: Float,
    colors: TapasColors,
    isToday: Boolean = false,
) {
    val ring = radius * 0.22f
    val fillRadius = if (isToday) radius - ring * 1.6f else radius
    when (look) {
        BeadLook.Blank -> Unit
        BeadLook.Empty -> drawCircle(colors.heat[0], radius * 0.22f, center)
        is BeadLook.Level -> drawCircle(colors.heat[look.level.coerceIn(0, 4)], fillRadius, center)
        is BeadLook.Dyed -> {
            drawCircle(colors.beadTrack, fillRadius, center)
            val f = look.fraction.coerceIn(0f, 1f)
            if (f > 0f) {
                val bounds = Rect(center, fillRadius)
                clipPath(Path().apply { addOval(bounds) }) {
                    val top = bounds.bottom - bounds.height * f
                    drawRect(colors.heat[3], topLeft = Offset(bounds.left, top), size = Size(bounds.width, bounds.bottom - top))
                }
            }
        }
        BeadLook.Rest -> drawCircle(colors.rest, fillRadius - ring / 2, center, style = Stroke(ring))
        BeadLook.Future -> {
            val stroke = (radius * 0.12f).coerceAtLeast(1.5f)
            val dash = (radius * 0.42f).coerceAtLeast(2f)
            drawCircle(
                colors.beadOutline,
                radius - stroke / 2,
                center,
                style = Stroke(stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash * 0.7f))),
            )
        }
    }
    if (isToday && look != BeadLook.Blank && look != BeadLook.Empty) {
        drawCircle(colors.ink, radius - ring * 0.3f, center, style = Stroke(ring * 0.6f))
    }
}

/** A single bead as a composable, for legends and small inline use. */
@Composable
fun Bead(look: BeadLook, modifier: Modifier = Modifier, size: Dp = 14.dp, isToday: Boolean = false) {
    val colors = TapasTheme.colors
    Canvas(modifier.size(size)) { drawBead(look, center, this.size.minDimension / 2, colors, isToday) }
}

@ThemePreviews
@Composable
private fun BeadPreview() = TapasTheme {
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        (0..4).forEach { Bead(BeadLook.Level(it), size = 24.dp) }
        Bead(BeadLook.Dyed(0.6f), size = 24.dp)
        Bead(BeadLook.Rest, size = 24.dp)
        Bead(BeadLook.Future, size = 24.dp)
        Bead(BeadLook.Empty, size = 24.dp)
        Bead(BeadLook.Level(3), size = 24.dp, isToday = true)
    }
}
