package app.tapas.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * A small, consistent line-icon set: 24dp grid with 2dp round strokes, matching the
 * bead motif. Drawn here so the app doesn't need a network font or an icons library.
 */
object TapasIcons {
    private fun icon(name: String, block: PathBuilder.() -> Unit): ImageVector =
        ImageVector.Builder(name, 24.dp, 24.dp, 24f, 24f).apply {
            path(
                fill = null,
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = block,
            )
        }.build()

    private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy)
        arcToRelative(r, r, 0f, true, true, 2 * r, 0f)
        arcToRelative(r, r, 0f, true, true, -2 * r, 0f)
        close()
    }

    val Check = icon("Check") { moveTo(5f, 12.5f); lineTo(9.5f, 17f); lineTo(19f, 7.5f) }
    val Plus = icon("Plus") { moveTo(12f, 5f); lineTo(12f, 19f); moveTo(5f, 12f); lineTo(19f, 12f) }
    val Minus = icon("Minus") { moveTo(5f, 12f); lineTo(19f, 12f) }
    val Settings = icon("Settings") {
        moveTo(4f, 7f); lineTo(14f, 7f); moveTo(18f, 7f); lineTo(20f, 7f)
        moveTo(4f, 17f); lineTo(8f, 17f); moveTo(12f, 17f); lineTo(20f, 17f)
        circle(16f, 7f, 2f); circle(10f, 17f, 2f)
    }
    val Timer = icon("Timer") { circle(12f, 13f, 8f); moveTo(12f, 9f); lineTo(12f, 13f); lineTo(14.5f, 15f); moveTo(10f, 2f); lineTo(14f, 2f) }
    val Play = icon("Play") { moveTo(8f, 5.5f); lineTo(18.5f, 12f); lineTo(8f, 18.5f); close() }
    val Pause = icon("Pause") { moveTo(9f, 6f); lineTo(9f, 18f); moveTo(15f, 6f); lineTo(15f, 18f) }
    val Today = icon("Today") { circle(12f, 12f, 8f); circle(12f, 12f, 3f) }
    val History = icon("History") { circle(6f, 6f, 2.5f); circle(18f, 6f, 2.5f); circle(6f, 18f, 2.5f); circle(18f, 18f, 2.5f) }
    val Insights = icon("Insights") { moveTo(3f, 17f); lineTo(9f, 11f); lineTo(13f, 15f); lineTo(21f, 7f) }
    val DragHandle = icon("DragHandle") { moveTo(5f, 9f); lineTo(19f, 9f); moveTo(5f, 15f); lineTo(19f, 15f) }
    val Back = icon("Back") { moveTo(15f, 5f); lineTo(8f, 12f); lineTo(15f, 19f) }
    val Up = icon("Up") { moveTo(5f, 15f); lineTo(12f, 8f); lineTo(19f, 15f) }
    val Down = icon("Down") { moveTo(5f, 9f); lineTo(12f, 16f); lineTo(19f, 9f) }
    val Train = icon("Train") { moveTo(4f, 9f); lineTo(4f, 15f); moveTo(7f, 7f); lineTo(7f, 17f); moveTo(7f, 12f); lineTo(17f, 12f); moveTo(17f, 7f); lineTo(17f, 17f); moveTo(20f, 9f); lineTo(20f, 15f) }
    val Food = icon("Food") { moveTo(3.5f, 11f); lineTo(20.5f, 11f); arcToRelative(8.5f, 8.5f, 0f, false, true, -17f, 0f); close(); moveTo(9f, 7.5f); curveToRelative(0f, -2f, 2f, -2f, 2f, -4f); moveTo(14f, 7.5f); curveToRelative(0f, -2f, 2f, -2f, 2f, -4f) }
    val Search = icon("Search") { circle(11f, 11f, 6.5f); moveTo(16f, 16f); lineTo(20f, 20f) }
    val Close = icon("Close") { moveTo(6f, 6f); lineTo(18f, 18f); moveTo(18f, 6f); lineTo(6f, 18f) }
    val Share = icon("Share") { circle(18f, 5.5f, 2.5f); circle(6f, 12f, 2.5f); circle(18f, 18.5f, 2.5f); moveTo(8.2f, 10.8f); lineTo(15.8f, 6.7f); moveTo(8.2f, 13.2f); lineTo(15.8f, 17.3f) }
    val Forward = icon("Forward") { moveTo(9f, 5f); lineTo(16f, 12f); lineTo(9f, 19f) }
}
