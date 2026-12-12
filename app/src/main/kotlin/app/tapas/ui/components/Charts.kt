package app.tapas.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular

/** One value in a chart: an x label, the value (null = nothing to show) and its spoken/printed form. */
data class ChartPoint(
    val label: String,
    val value: Float?,
    val valueText: String,
    /** The full name of the period for the readout and TalkBack ("Week of 7 Dec"). */
    val detail: String = label,
)

/** Scale labels for the y axis: the top of the plot and its halfway line. */
data class YScale(val top: String, val half: String)

/** A narrow gutter on the left holding the y-axis labels at the top and halfway lines. */
@Composable
private fun YGutter(scale: YScale?, height: Dp, inset: Dp = 0.dp) {
    if (scale == null) return
    Box(Modifier.width(40.dp).height(height).clearAndSetSemantics {}) {
        Text(scale.top, Modifier.align(Alignment.TopStart).offset(y = (-8).dp + inset), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(scale.half, Modifier.align(Alignment.CenterStart), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * A single-series bar chart. One indigo hue (no legend needed), thin bars with rounded tops on a
 * shared baseline, a 2dp gap between bars, a recessive grid. Tap a bar to read its value; the
 * selected bar deepens a step. Each bar is also its own accessibility node, which doubles as the
 * chart's table view for TalkBack.
 */
@Composable
fun BarChart(
    points: List<ChartPoint>,
    modifier: Modifier = Modifier,
    maxValue: Float? = null,
    height: Dp = 160.dp,
    scale: YScale? = null,
) {
    if (points.isEmpty()) return
    var chosen by remember(points.size) { mutableIntStateOf(points.indexOfLast { it.value != null }.coerceAtLeast(0)) }
    val colors = TapasTheme.colors
    val grid = colors.hairline
    val top = maxValue ?: (points.maxOf { it.value ?: 0f }.takeIf { it > 0f } ?: 1f)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SelectedReadout(points[chosen])
        Row(Modifier.fillMaxWidth()) {
        YGutter(scale, height)
        Box(Modifier.weight(1f).height(height)) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(points) {
                        detectTapGestures { o -> chosen = (o.x / (size.width / points.size)).toInt().coerceIn(0, points.lastIndex) }
                    },
            ) {
                val slot = size.width / points.size
                val gap = 2.dp.toPx()
                val barWidth = (slot * 0.62f).coerceAtLeast(2f).coerceAtMost(slot - gap)
                val radius = 4.dp.toPx().coerceAtMost(barWidth / 2)
                // Recessive grid: a halfway line and the baseline.
                drawLine(grid, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                drawLine(grid, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
                points.forEachIndexed { i, p ->
                    val v = p.value ?: return@forEachIndexed
                    val h = (v / top).coerceIn(0f, 1f) * size.height
                    if (h <= 0f) return@forEachIndexed
                    val left = i * slot + (slot - barWidth) / 2
                    val path = Path().apply {
                        addRoundRect(
                            RoundRect(
                                left = left, top = size.height - h, right = left + barWidth, bottom = size.height,
                                topLeftCornerRadius = CornerRadius(radius), topRightCornerRadius = CornerRadius(radius),
                            ),
                        )
                    }
                    drawPath(path, if (i == chosen) colors.heat[4] else colors.heat[3])
                }
                drawLine(grid, Offset(0f, 0f), Offset(size.width, 0f), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            }
            // One accessibility node per bar, laid over the canvas.
            Row(Modifier.fillMaxSize()) {
                points.forEachIndexed { i, p ->
                    Box(
                        Modifier.weight(1f).fillMaxSize().semantics {
                            contentDescription = "${p.detail}: ${p.valueText}"
                            selected = i == chosen
                            role = Role.Button
                            onClick { chosen = i; true }
                        },
                    )
                }
            }
        }
        }
        Row { if (scale != null) Box(Modifier.width(40.dp)); AxisLabels(points.map { it.label }) }
    }
}

/**
 * A single-series line chart over 0–100% (the month's daily scores). A 2dp line that breaks
 * where a day has no score, a marker only on the selected day.
 */
@Composable
fun LineChart(points: List<ChartPoint>, modifier: Modifier = Modifier, height: Dp = 140.dp, scale: YScale? = YScale("100%", "50%")) {
    if (points.isEmpty()) return
    var chosen by remember(points.size) { mutableIntStateOf(points.indexOfLast { it.value != null }.coerceAtLeast(0)) }
    val colors = TapasTheme.colors
    val line = colors.heat[4]
    val grid = colors.hairline
    val surface = colors.ground
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SelectedReadout(points[chosen])
        Row(Modifier.fillMaxWidth()) {
        YGutter(scale, height)
        Box(Modifier.weight(1f).height(height)) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .pointerInput(points) {
                        detectTapGestures { o -> chosen = (o.x / (size.width / points.size)).toInt().coerceIn(0, points.lastIndex) }
                    },
            ) {
                val slot = size.width / points.size
                val pad = 6.dp.toPx()
                val plotH = size.height - pad * 2
                fun y(v: Float) = pad + plotH * (1f - v.coerceIn(0f, 1f))
                drawLine(grid, Offset(0f, y(0.5f)), Offset(size.width, y(0.5f)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                drawLine(grid, Offset(0f, y(0f)), Offset(size.width, y(0f)), 1.dp.toPx())
                drawLine(grid, Offset(0f, y(1f)), Offset(size.width, y(1f)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
                var path: Path? = null
                points.forEachIndexed { i, p ->
                    val x = i * slot + slot / 2
                    val v = p.value
                    if (v == null) {
                        path?.let { drawPath(it, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                        path = null
                    } else if (path == null) {
                        path = Path().apply { moveTo(x, y(v)) }
                    } else {
                        path!!.lineTo(x, y(v))
                    }
                }
                path?.let { drawPath(it, line, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
                // Lone points (a score between two gaps) still need to be visible.
                points.forEachIndexed { i, p ->
                    val v = p.value ?: return@forEachIndexed
                    val lonely = points.getOrNull(i - 1)?.value == null && points.getOrNull(i + 1)?.value == null
                    if (lonely) drawCircle(line, 2.5.dp.toPx(), Offset(i * slot + slot / 2, y(v)))
                }
                points.getOrNull(chosen)?.value?.let { v ->
                    val c = Offset(chosen * slot + slot / 2, y(v))
                    drawCircle(surface, 6.dp.toPx(), c)
                    drawCircle(line, 4.dp.toPx(), c)
                }
            }
            Row(Modifier.fillMaxSize()) {
                points.forEachIndexed { i, p ->
                    Box(
                        Modifier.weight(1f).fillMaxSize().semantics {
                            contentDescription = "${p.detail}: ${p.valueText}"
                            selected = i == chosen
                            onClick { chosen = i; true }
                        },
                    )
                }
            }
        }
        }
        Row { if (scale != null) Box(Modifier.width(40.dp)); AxisLabels(listOf(points.first().label, points[points.size / 2].label, points.last().label), spread = true) }
    }
}

@Composable
private fun SelectedReadout(point: ChartPoint) {
    Row(Modifier.semantics { liveRegion = LiveRegionMode.Polite }, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(point.valueText, style = MaterialTheme.typography.titleMedium.tabular)
        Text(point.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Selective axis labels: first, middle and last, so they never collide. */
@Composable
private fun RowScope.AxisLabels(labels: List<String>, spread: Boolean = false) {
    val shown = if (spread || labels.size <= 3) labels else listOf(labels.first(), labels[labels.size / 2], labels.last())
    // Decorative for TalkBack: every bar already speaks its own label.
    Row(Modifier.weight(1f).padding(top = 2.dp).clearAndSetSemantics {}, horizontalArrangement = Arrangement.SpaceBetween) {
        shown.forEachIndexed { i, l ->
            Text(
                l,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = when (i) { 0 -> TextAlign.Start; shown.lastIndex -> TextAlign.End; else -> TextAlign.Center },
            )
        }
    }
}

@ThemePreviews
@Composable
private fun ChartsPreview() = TapasTheme {
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(24.dp)) {
        BarChart(
            listOf(3.2f, 4.1f, null, 2.5f, 5.0f, 6.3f, 4.4f, 5.8f, 6.0f, 3.9f, 5.1f, 4.2f).mapIndexed { i, v ->
                ChartPoint("W${i + 1}", v, v?.let { "%.1f h".format(it) } ?: "nothing logged")
            },
        )
        LineChart(
            (1..31).map { d -> val v = if (d in 14..16 || d > 26) null else (0.4f + (d % 7) * 0.09f); ChartPoint("$d Dec", v, v?.let { "${(it * 100).toInt()}%" } ?: "–") },
        )
    }
}
