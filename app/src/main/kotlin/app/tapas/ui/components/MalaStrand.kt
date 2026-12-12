package app.tapas.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tapas.R
import app.tapas.ui.theme.TapasTheme

/**
 * Today's progress as a strand of prayer beads: one bead per habit due today, dyed from
 * the bottom up as progress is made, ending in the turmeric guru bead.
 *
 * Bead size and thread length shrink to fit the width, so 2 habits and 12 habits both work.
 */
@Composable
fun MalaStrand(
    progress: List<Float>,
    modifier: Modifier = Modifier,
    maxBead: Dp = 30.dp,
) {
    val colors = TapasTheme.colors
    val animated: List<State<Float>> = progress.map {
        animateFloatAsState(it.coerceIn(0f, 1f), spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessLow), label = "bead")
    }
    val kept = progress.count { it >= 1f }
    val started = progress.count { it > 0f && it < 1f }
    val description = pluralStringResource(R.plurals.mala_description, progress.size, kept, progress.size, started)

    Canvas(
        modifier
            .fillMaxWidth()
            .height(maxBead)
            .semantics { contentDescription = description },
    ) {
        val n = progress.size
        if (n == 0) return@Canvas
        val guruW = size.height * 0.46f
        val guruGap = size.height * 0.2f
        val available = size.width - guruW - guruGap
        // Prefer a thread 0.73× the bead; shrink beads only when that can't fit.
        var bead = size.height
        var thread = bead * 0.73f
        val need = n * bead + (n - 1) * thread
        if (need > available) {
            thread = (available - n * bead) / (n - 1).coerceAtLeast(1)
            if (thread < bead * 0.2f) {
                bead = available / (n + (n - 1) * 0.2f)
                thread = bead * 0.2f
            }
        }
        val cy = size.height / 2
        val r = bead / 2
        var x = 0f
        repeat(n) { i ->
            val c = Offset(x + r, cy)
            val f = animated[i].value
            val look = if (f >= 1f) BeadLook.Level(4) else if (f <= 0f) BeadLook.Future else BeadLook.Dyed(f)
            if (f <= 0f) {
                drawCircle(colors.beadOutline, r - 1.dp.toPx(), c, style = androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            } else {
                drawBead(look, c, r, colors)
            }
            x += bead
            if (i < n - 1) {
                drawLine(colors.heat[1], Offset(x, cy), Offset(x + thread, cy), strokeWidth = 2.dp.toPx())
                x += thread
            }
        }
        val guruH = size.height * 0.66f
        drawRoundRect(
            colors.guru,
            topLeft = Offset(x + guruGap, cy - guruH / 2),
            size = Size(guruW, guruH),
            cornerRadius = CornerRadius(guruW / 2),
        )
    }
}

@ThemePreviews
@Composable
private fun MalaStrandPreview() = TapasTheme {
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        MalaStrand(listOf(1f, 1f, 0.63f, 0f))
        MalaStrand(listOf(1f, 0.5f, 0f, 1f, 1f, 0.2f, 0f, 1f, 0f, 1f, 1f, 0f))
    }
}
