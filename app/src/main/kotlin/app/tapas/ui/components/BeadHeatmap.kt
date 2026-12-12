package app.tapas.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.tapas.R
import app.tapas.ui.theme.TapasTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/** One day in a heatmap. [fraction] is 0–1 progress; it's ignored unless [kind] is [HeatKind.Scored]. */
@Immutable
data class HeatDay(
    val date: LocalDate,
    val kind: HeatKind,
    val fraction: Float = 0f,
    val isToday: Boolean = false,
)

enum class HeatKind { Scored, Rest, Future, Outside }

/** One column: seven slots in week order. A null slot falls outside the displayed range. */
@Immutable
data class HeatWeek(val start: LocalDate, val days: List<HeatDay?>) {
    init {
        require(days.size == 7) { "A week has seven slots" }
    }
}

fun HeatDay?.toLook(): BeadLook = when (this?.kind) {
    null, HeatKind.Outside -> BeadLook.Blank
    HeatKind.Future -> BeadLook.Future
    HeatKind.Rest -> BeadLook.Rest
    HeatKind.Scored -> BeadLook.Level(heatLevel(fraction))
}

/**
 * The bead heatmap: one column per week, one bead per day, darker indigo for more kept.
 *
 * With [beadSize] null the beads shrink to fit the width (the compact strip on Today).
 * With a fixed [beadSize] the grid scrolls horizontally and opens at the newest week
 * (the year view). TalkBack reads one summary per week, not 365 separate beads; the
 * month calendar is the per-day accessible alternative.
 */
@Composable
fun BeadHeatmap(
    weeks: List<HeatWeek>,
    modifier: Modifier = Modifier,
    beadSize: Dp? = null,
    gap: Dp = 5.dp,
    onDayClick: ((LocalDate) -> Unit)? = null,
) {
    val colors = TapasTheme.colors
    val weekFormat = remember { DateTimeFormatter.ofPattern("d MMMM") }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val count = weeks.size.coerceAtLeast(1)
        val size = beadSize ?: ((maxWidth - gap * (count - 1)) / count).coerceIn(6.dp, 28.dp)
        val scroll = rememberScrollState()
        if (beadSize != null) {
            LaunchedEffect(scroll.maxValue) { scroll.scrollTo(scroll.maxValue) }
        }
        Row(
            modifier = if (beadSize != null) Modifier.horizontalScroll(scroll) else Modifier,
            horizontalArrangement = Arrangement.spacedBy(gap),
        ) {
            weeks.forEach { week ->
                val description = describeWeek(week, weekFormat)
                Canvas(
                    Modifier
                        .size(size, size * 7 + gap * 6)
                        .semantics { contentDescription = description }
                        .then(
                            if (onDayClick == null) Modifier
                            else Modifier.pointerInput(week) {
                                detectTapGestures { offset ->
                                    val pitch = size.toPx() + gap.toPx()
                                    val row = (offset.y / pitch).toInt().coerceIn(0, 6)
                                    val day = week.days[row]
                                    if (day != null && (day.kind == HeatKind.Scored || day.kind == HeatKind.Rest)) {
                                        onDayClick(day.date)
                                    }
                                }
                            },
                        ),
                ) {
                    val r = size.toPx() / 2
                    val pitch = size.toPx() + gap.toPx()
                    week.days.forEachIndexed { i, day ->
                        drawBead(day.toLook(), Offset(r, r + i * pitch), r, colors, day?.isToday == true)
                    }
                }
            }
        }
    }
}

@Composable
private fun describeWeek(week: HeatWeek, format: DateTimeFormatter): String {
    val scored = week.days.filter { it?.kind == HeatKind.Scored }.filterNotNull()
    val rest = week.days.count { it?.kind == HeatKind.Rest }
    val start = week.start.format(format)
    if (scored.isEmpty() && rest == 0) return stringResource(R.string.heatmap_week_empty, start)
    val average = if (scored.isEmpty()) 0 else (scored.sumOf { it.fraction.coerceIn(0f, 1f).toDouble() } / scored.size * 100).toInt()
    val full = scored.count { it.fraction >= 1f }
    return stringResource(R.string.heatmap_week_summary, start, full, scored.size, average, rest)
}

/** The legend row: fewer → more, plus the rest-day mark. */
@Composable
fun HeatLegend(modifier: Modifier = Modifier) {
    FlowRow(
        modifier,
        itemVerticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(R.string.heatmap_legend_less), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        (0..4).forEach { Bead(BeadLook.Level(it), size = 12.dp) }
        Text(stringResource(R.string.heatmap_legend_more), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Bead(BeadLook.Rest, Modifier.padding(start = 8.dp), size = 12.dp)
        Text(stringResource(R.string.heatmap_legend_rest), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Deterministic sample data for previews and the design showcase. */
fun sampleHeatWeeks(weeks: Int = 16, today: LocalDate = LocalDate.of(2026, 12, 12), seed: Int = 11): List<HeatWeek> {
    var s = seed.toLong()
    fun next(): Float { s = (s * 9301 + 49297) % 233280; return s / 233280f }
    val firstMonday = today.minusDays((today.dayOfWeek.value - 1).toLong()).minusWeeks((weeks - 1).toLong())
    return List(weeks) { w ->
        val start = firstMonday.plusWeeks(w.toLong())
        HeatWeek(start, List(7) { d ->
            val date = start.plusDays(d.toLong())
            val v = next()
            when {
                date.isAfter(today) -> HeatDay(date, HeatKind.Future)
                w == weeks - 7 && d < 3 -> HeatDay(date, HeatKind.Rest)
                else -> HeatDay(date, HeatKind.Scored, if (v < 0.1f) 0f else if (v < 0.22f) 0.2f else if (v < 0.42f) 0.5f else if (v < 0.68f) 0.75f else 1f, date == today)
            }
        })
    }
}

@ThemePreviews
@Composable
private fun CompactHeatmapPreview() = TapasTheme {
    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BeadHeatmap(sampleHeatWeeks())
        HeatLegend()
    }
}

@ThemePreviews
@Composable
private fun YearHeatmapPreview() = TapasTheme {
    BeadHeatmap(sampleHeatWeeks(weeks = 53), Modifier.padding(24.dp), beadSize = 14.dp, gap = 4.dp, onDayClick = {})
}
