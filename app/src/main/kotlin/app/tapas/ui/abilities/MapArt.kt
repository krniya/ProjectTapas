package app.tapas.ui.abilities

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tapas.domain.abilities.Trend
import app.tapas.domain.train.Muscle
import app.tapas.ui.theme.TapasTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

// --- Art (from assets) ---------------------------------------------------------------------

@Serializable private data class BodyPartJson(val slug: String, val side: String, val d: String, val box: List<Float>)
@Serializable private data class BodyViewJson(val bounds: List<Float>, val parts: List<BodyPartJson>)
@Serializable private data class BodyJson(val front: BodyViewJson, val back: BodyViewJson)
@Serializable private data class BrainPartJson(val kind: String, val d: String)
@Serializable private data class BrainJson(val bounds: List<Float>, val parts: List<BrainPartJson>)

class MapPart(val key: String, val path: Path, val box: Rect)
class MapView(val bounds: Rect, val parts: List<MapPart>)

/**
 * Vector art for the Body and Mind maps, loaded once from assets.
 * - Muscles: react-native-body-highlighter by ELABBASSI Hicham, MIT licence (assets/maps).
 * - Brain: "Brain diagram" after Gray's Anatomy, public domain (Wikimedia Commons).
 */
object MapArt {
    private val json = Json { ignoreUnknownKeys = true }
    private var body: Pair<MapView, MapView>? = null
    private var brain: MapView? = null

    private fun rect(v: List<Float>) = Rect(v[0], v[1], v[2], v[3])
    private fun path(d: String) = PathParser().parsePathString(d).toPath()

    suspend fun body(context: Context): Pair<MapView, MapView> = body ?: withContext(Dispatchers.IO) {
        val data = json.decodeFromString(BodyJson.serializer(), context.assets.open("maps/body.json").bufferedReader().readText())
        fun view(v: BodyViewJson) = MapView(rect(v.bounds), v.parts.map { MapPart(it.slug, path(it.d), rect(it.box)) })
        (view(data.front) to view(data.back)).also { body = it }
    }

    suspend fun brain(context: Context): MapView = brain ?: withContext(Dispatchers.IO) {
        val data = json.decodeFromString(BrainJson.serializer(), context.assets.open("maps/brain.json").bufferedReader().readText())
        MapView(rect(data.bounds), data.parts.map { MapPart(it.kind, path(it.d), Rect.Zero) }).also { brain = it }
    }
}

// --- Callouts -------------------------------------------------------------------------------

/**
 * A label pointing at part of the art. Positions are in the card's design units
 * ([designWidth] wide), so the layout matches the design canvas at any screen size.
 * [anchor] is in the art's own coordinates.
 */
data class Callout(
    val title: String,
    val lines: List<Pair<String, Color?>>,
    val left: Boolean,
    val top: Float,
    val anchor: Offset,
    val x: Float? = null,
)

/**
 * Draws [view] filled by [fill] (null = the quiet base colour) inside a card-sized box, with
 * [callouts] around it. [frame] says where the art sits in design units: left, top, scale.
 */
@Composable
fun MapCanvas(
    view: MapView?,
    designWidth: Float,
    designHeight: Float,
    frame: (MapView) -> Triple<Float, Float, Float>,
    fill: (MapPart) -> Color?,
    lineColor: Color?,
    callouts: List<Callout>,
    description: String,
    modifier: Modifier = Modifier,
    labelWidth: Float = 80f,
) {
    val colors = TapasTheme.colors
    val scheme = MaterialTheme.colorScheme
    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .clearAndSetSemantics { contentDescription = description },
    ) {
        val unit: Dp = maxWidth / designWidth
        val density = LocalDensity.current
        val px = with(density) { unit.toPx() }
        Box(Modifier.fillMaxWidth().height(unit * designHeight)) {
            Canvas(Modifier.fillMaxSize()) {
                val v = view ?: return@Canvas
                val (ox, oy, s) = frame(v)
                withTransform({
                    translate(ox * px, oy * px)
                    scale(s * px, s * px, Offset.Zero)
                    translate(-v.bounds.left, -v.bounds.top)
                }) {
                    v.parts.forEach { part ->
                        if (part.key == "line") {
                            drawPath(part.path, (lineColor ?: colors.sheet).copy(alpha = 0.55f), style = Stroke(3f))
                        } else {
                            drawPath(part.path, fill(part) ?: colors.beadTrack.copy(alpha = 0.55f))
                            drawPath(part.path, colors.sheet, style = Stroke(2.5f / s))
                        }
                    }
                }
                callouts.forEach { c ->
                    val ax = (ox + (c.anchor.x - v.bounds.left) * s) * px
                    val ay = (oy + (c.anchor.y - v.bounds.top) * s) * px
                    // Side labels point from their inner edge; placed labels from just above or below.
                    val lx = (c.x?.let { it + 60f } ?: if (c.left) 8f + labelWidth + 4f else designWidth - 8f - labelWidth - 4f) * px
                    val ly = (if (c.x != null) (if (c.top < designHeight / 2) c.top + 40f else c.top - 4f) else c.top + 9f) * px
                    val bend = if (c.x != null) lx else lx + (if (c.left) 6f else -6f) * px
                    drawLine(scheme.onSurface, Offset(lx, ly), Offset(bend, ly), strokeWidth = 1.5f)
                    drawLine(scheme.onSurface, Offset(bend, ly), Offset(ax, ay), strokeWidth = 1.5f)
                    drawCircle(colors.sheet, 4.5f * density.density, Offset(ax, ay))
                    drawCircle(scheme.onSurface, 4.5f * density.density, Offset(ax, ay), style = Stroke(1.5f * density.density))
                }
            }
            callouts.forEach { c ->
                val x = c.x ?: if (c.left) 8f else designWidth - 8f - labelWidth
                Column(Modifier.offset(unit * x, unit * c.top).width(unit * labelWidth)) {
                    val align = if (c.left && c.x == null) TextAlign.End else TextAlign.Start
                    Text(c.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge, textAlign = align)
                    c.lines.forEach { (text, color) ->
                        Text(text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall, color = color ?: scheme.onSurfaceVariant, textAlign = align)
                    }
                }
            }
        }
    }
}

/** Loads the body art once per composition. */
@Composable
fun rememberBodyArt(): Pair<MapView, MapView>? {
    val context = LocalContext.current
    val art by produceState<Pair<MapView, MapView>?>(null) { value = runCatching { MapArt.body(context) }.getOrNull() }
    return art
}

@Composable
fun rememberBrainArt(): MapView? {
    val context = LocalContext.current
    val art by produceState<MapView?>(null) { value = runCatching { MapArt.brain(context) }.getOrNull() }
    return art
}

/** Centre of a muscle's shapes, on the left or right half of the figure. */
fun MapView.centreOf(slug: String, leftHalf: Boolean?): Offset? {
    val mid = (bounds.left + bounds.right) / 2
    val boxes = parts.filter { it.key == slug }.map { it.box }.filter { b ->
        leftHalf == null || (b.center.x < mid) == leftHalf
    }
    if (boxes.isEmpty()) return null
    return Offset(boxes.map { it.center.x }.average().toFloat(), boxes.map { it.center.y }.average().toFloat())
}

/** A point near the top of a shape, for long shapes whose centre sits among other muscles. */
fun MapView.upperOf(slug: String): Offset? {
    val boxes = parts.filter { it.key == slug }.map { it.box }
    if (boxes.isEmpty()) return null
    val top = boxes.minOf { it.top }
    val bottom = boxes.maxOf { it.bottom }
    return Offset(boxes.map { it.center.x }.average().toFloat(), top + (bottom - top) * 0.18f)
}

fun muscleOf(slug: String): Muscle? = Muscle.entries.firstOrNull { it.slug == slug }

/** Heat colour for a trend; untrained stays the quiet base. */
@Composable
fun trendColor(trend: Trend?): Color? = trend?.takeIf { it != Trend.UNTRAINED }?.let { TapasTheme.colors.heat[it.ordinal] }
