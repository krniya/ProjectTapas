package app.tapas.ui.insights

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapas.R
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import app.tapas.domain.Habit
import app.tapas.domain.HabitReview
import app.tapas.domain.HeatDay
import app.tapas.domain.HeatKind
import app.tapas.domain.PeriodReview
import app.tapas.domain.Schedule
import app.tapas.ui.Dates
import app.tapas.ui.components.BarChart
import app.tapas.ui.components.ChartPoint
import app.tapas.ui.components.HabitDivider
import app.tapas.ui.components.HabitSheet
import app.tapas.ui.components.LineChart
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.YScale
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.tapasViewModel
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import java.time.LocalDate
import java.time.YearMonth

data class InsightsActions(
    val onMode: (ReviewMode) -> Unit = {},
    val onShift: (Int) -> Unit = {},
    val onTrendHabit: (Long?) -> Unit = {},
    val onTrendMonths: (Boolean) -> Unit = {},
)

@Composable
fun InsightsRoute(bottomBar: @Composable () -> Unit) {
    val vm = tapasViewModel { InsightsViewModel(it.habits, it.settings, it.dayTicker.today) }
    val state by vm.state.collectAsStateWithLifecycle()
    InsightsScreen(state, InsightsActions(vm::setMode, vm::shift, vm::setTrendHabit, vm::setTrendMonths), bottomBar)
}

@Composable
fun InsightsScreen(state: InsightsUiState, actions: InsightsActions, bottomBar: @Composable () -> Unit = {}) {
    Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = bottomBar) { padding ->
        val review = state.review
        if (state.loading || review == null) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                stringResource(R.string.insights_title),
                Modifier.padding(start = 12.dp, top = 16.dp).semantics { heading() },
                style = MaterialTheme.typography.displaySmall,
            )
            val modes = listOf(ReviewMode.WEEK to R.string.view_week, ReviewMode.MONTH to R.string.view_month)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                modes.forEachIndexed { i, (mode, label) ->
                    SegmentedButton(
                        selected = state.selection.mode == mode,
                        onClick = { actions.onMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                    ) { Text(stringResource(label)) }
                }
            }
            PeriodSwitcher(state, review, actions)
            if (state.habits.isEmpty() && review.habits.isEmpty()) {
                Text(stringResource(R.string.no_history_yet), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            Summary(review, state.selection.mode)
            if (state.selection.mode == ReviewMode.MONTH) {
                LineChart(
                    review.days.map { d -> ChartPoint(Dates.short(d.date), d.scoredFraction(), d.spoken(), Dates.weekdayDayMonth(d.date)) },
                    Modifier.padding(horizontal = 12.dp),
                )
            }
            ByHabit(review)
            Trends(state, actions)
        }
    }
}

@Composable
private fun PeriodSwitcher(state: InsightsUiState, review: PeriodReview, actions: InsightsActions) {
    val week = state.selection.mode == ReviewMode.WEEK
    val label = when {
        week && state.selection.back == 0 -> stringResource(R.string.this_week)
        week && state.selection.back == 1 -> stringResource(R.string.last_week)
        week -> Dates.range(review.from, review.to)
        else -> Dates.monthYear(YearMonth.from(review.from))
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = { actions.onShift(-1) }, enabled = state.canPrevious, modifier = Modifier.size(48.dp)) {
            Icon(TapasIcons.Back, contentDescription = stringResource(if (week) R.string.previous_week else R.string.previous_month))
        }
        Column(Modifier.weight(1f).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            if (week) Text(Dates.range(review.from, review.to), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { actions.onShift(1) }, enabled = state.canNext, modifier = Modifier.size(48.dp)) {
            Icon(TapasIcons.Forward, contentDescription = stringResource(if (week) R.string.next_week else R.string.next_month))
        }
    }
}

/** The headline: one big number, its change, and the best and hardest days. */
@Composable
private fun Summary(review: PeriodReview, mode: ReviewMode) {
    Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val rate = review.rate
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.semantics(mergeDescendants = true) {}) {
            Text(
                if (rate == null) stringResource(R.string.stat_none) else stringResource(R.string.percent, (rate * 100).toInt()),
                style = MaterialTheme.typography.displayMedium,
            )
            Text(stringResource(R.string.of_habits_kept), Modifier.padding(bottom = 10.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        review.deltaPoints?.let { d ->
            val period = stringResource(if (mode == ReviewMode.WEEK) R.string.previous_week_noun else R.string.previous_month_noun)
            val text = when {
                d > 0 -> pluralStringResource(R.plurals.delta_up, d, d, period)
                d < 0 -> pluralStringResource(R.plurals.delta_down, -d, -d, period)
                else -> stringResource(R.string.delta_same, period)
            }
            Text(text, style = MaterialTheme.typography.titleSmall)
        }
        if (rate == null) {
            Text(stringResource(R.string.nothing_judged_yet), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        review.bestDay?.let { Text(stringResource(R.string.best_day, Dates.weekdayDayMonth(it.date), (it.fraction * 100).toInt()), style = MaterialTheme.typography.bodyMedium) }
        review.hardestDay?.takeIf { it.date != review.bestDay?.date }?.let {
            Text(stringResource(R.string.hardest_day, Dates.weekdayDayMonth(it.date), (it.fraction * 100).toInt()), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun ByHabit(review: PeriodReview) {
    if (review.habits.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(R.string.by_habit), Modifier.padding(horizontal = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        HabitSheet {
            review.habits.forEachIndexed { i, h ->
                if (i > 0) HorizontalHairline()
                HabitReviewRow(h)
            }
        }
    }
}

@Composable
private fun HorizontalHairline() = Box(Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(1.dp).background(TapasTheme.colors.hairline))

@Composable
private fun HabitReviewRow(h: HabitReview) {
    val rateText = h.rate?.let { stringResource(R.string.percent, (it * 100).toInt()) } ?: stringResource(R.string.stat_none)
    val delta = if (h.rate != null && h.previousRate != null) ((h.rate - h.previousRate) * 100).toInt() else null
    Column(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 20.dp, vertical = 12.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(h.habit.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            Text(rateText, style = MaterialTheme.typography.titleMedium.tabular)
        }
        // A thin progress bar: the rate as a length, readable without colour.
        Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(TapasTheme.colors.beadTrack)) {
            Box(Modifier.fillMaxWidth(h.rate ?: 0f).height(6.dp).clip(CircleShape).background(TapasTheme.colors.heat[4]))
        }
        Row {
            Text(totalText(h.habit, h.total), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            delta?.let {
                val text = when {
                    it > 0 -> stringResource(R.string.points_up, it)
                    it < 0 -> stringResource(R.string.points_down, -it)
                    else -> stringResource(R.string.points_same)
                }
                Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun totalText(habit: Habit, total: Long): String = when (habit.goalType) {
    GoalType.YES_NO -> pluralStringResource(R.plurals.days_kept_total, total.toInt(), total.toInt())
    GoalType.COUNT -> stringResource(R.string.total_units, total.toInt(), habit.unit ?: stringResource(R.string.count_unit_default))
    GoalType.DURATION -> {
        val minutes = (total / 60).toInt()
        if (minutes >= 60) stringResource(R.string.total_hours, minutes / 60, minutes % 60) else stringResource(R.string.total_minutes, minutes)
    }
}

/**
 * Rounds a chart's top up so the halfway line lands on a clean value: whole hours (or 30-minute
 * steps under two hours) for time, even numbers for counts.
 */
private fun niceCeiling(max: Float, seconds: Boolean): Float = if (seconds) {
    val step = if (max > 2 * 3600) 7200f else 1800f
    (kotlin.math.ceil(max / step) * step).coerceAtLeast(step)
} else {
    val step = if (max > 20) 10f else 2f
    (kotlin.math.ceil(max / step) * step).coerceAtLeast(step)
}

/** Compact axis label: "6h", "1.5h", "45m", "40". */
private fun totalTextShort(habit: Habit, value: Long): String = when (habit.goalType) {
    GoalType.DURATION -> when {
        value >= 3600 && value % 3600 == 0L -> "${value / 3600}h"
        value >= 3600 -> "%.1fh".format(value / 3600f)
        else -> "${value / 60}m"
    }
    else -> value.toString()
}

@Composable
private fun Trends(state: InsightsUiState, actions: InsightsActions) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(bottom = 24.dp)) {
        Text(stringResource(R.string.trends), Modifier.padding(horizontal = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = state.trendHabit == null,
                onClick = { actions.onTrendHabit(null) },
                label = { Text(stringResource(R.string.all_habits_overall)) },
                modifier = Modifier.heightIn(min = 48.dp),
            )
            state.habits.forEach { h ->
                FilterChip(
                    selected = state.trendHabit?.id == h.id,
                    onClick = { actions.onTrendHabit(h.id) },
                    label = { Text(h.name) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        val months = state.selection.trendMonths
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
            listOf(false to R.string.by_week, true to R.string.by_month).forEachIndexed { i, (m, label) ->
                SegmentedButton(selected = months == m, onClick = { actions.onTrendMonths(m) }, shape = SegmentedButtonDefaults.itemShape(i, 2)) {
                    Text(stringResource(label))
                }
            }
        }
        val habit = state.trendHabit
        val caption = when {
            habit == null -> stringResource(if (months) R.string.trend_overall_month else R.string.trend_overall_week)
            !state.trendIsTotals -> stringResource(if (months) R.string.trend_rate_month else R.string.trend_rate_week, habit.name)
            habit.goalType == GoalType.DURATION -> stringResource(if (months) R.string.trend_minutes_month else R.string.trend_minutes_week, habit.name)
            else -> stringResource(if (months) R.string.trend_units_month else R.string.trend_units_week, habit.unit ?: stringResource(R.string.count_unit_default), habit.name)
        }
        Text(caption, Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        val none = stringResource(R.string.nothing_logged)
        val points = state.trend.map { p ->
            val label = if (months) Dates.monthYear(YearMonth.from(p.start)).substringBefore(' ').take(3) else Dates.short(p.start)
            val text = when {
                p.value == null -> none
                !state.trendIsTotals -> stringResource(R.string.percent, (p.value * 100).toInt())
                habit != null -> totalText(habit, p.value.toLong())
                else -> p.value.toString()
            }
            val detail = if (months) Dates.monthYear(YearMonth.from(p.start)) else stringResource(R.string.week_of, Dates.short(p.start))
            ChartPoint(label, p.value, text, detail)
        }
        val max = niceCeiling(points.maxOfOrNull { it.value ?: 0f }?.takeIf { it > 0f } ?: 1f, habit?.goalType == GoalType.DURATION)
        val scale = when {
            !state.trendIsTotals -> YScale(stringResource(R.string.percent, 100), stringResource(R.string.percent, 50))
            habit != null -> YScale(totalTextShort(habit, max.toLong()), totalTextShort(habit, (max / 2).toLong()))
            else -> null
        }
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = TapasTheme.colors.sheet) {
            BarChart(points, Modifier.padding(20.dp), maxValue = if (state.trendIsTotals) max else 1f, scale = scale)
        }
    }
}

private fun HeatDay.scoredFraction(): Float? = if (kind == HeatKind.Scored && (!isToday || fraction >= 1f)) fraction else null

@Composable
private fun HeatDay.spoken(): String = when (kind) {
    HeatKind.Scored -> if (isToday && fraction < 1f) stringResource(R.string.day_cell_today) else stringResource(R.string.percent, (fraction * 100).toInt())
    HeatKind.Rest -> stringResource(R.string.day_cell_rest)
    HeatKind.Future -> stringResource(R.string.day_cell_future)
    HeatKind.Outside -> stringResource(R.string.day_cell_none)
}

@ThemePreviews
@Composable
private fun InsightsPreview() = TapasTheme {
    val start = LocalDate.of(2026, 11, 1)
    fun h(id: Long, name: String, type: GoalType, unit: String? = null) =
        Habit(id, name, null, type, unit, id.toInt(), start, null, listOf(Schedule(start, Frequency.Daily, if (type == GoalType.COUNT) 8 else 1)))
    val habits = listOf(h(1, "Meditate", GoalType.YES_NO), h(2, "Water", GoalType.COUNT, "glasses"))
    val from = LocalDate.of(2026, 12, 7)
    val review = PeriodReview(
        from, from.plusDays(6), 0.78f, 0.71f,
        HeatDay(from.plusDays(1), HeatKind.Scored, 1f), HeatDay(from.plusDays(4), HeatKind.Scored, 0.25f),
        (0L..6L).map { HeatDay(from.plusDays(it), HeatKind.Scored, 0.5f + it * 0.07f) },
        listOf(HabitReview(habits[0], 0.86f, 0.71f, 6, 5), HabitReview(habits[1], 0.57f, 0.6f, 41, 44)),
    )
    InsightsScreen(
        InsightsUiState(
            loading = false, today = from.plusDays(5), review = review, habits = habits, maxBack = 4,
            trend = (0..11).map { app.tapas.domain.TrendPoint(from.minusWeeks(11L - it), 0.5f + (it % 4) * 0.12f) },
        ),
        InsightsActions(),
    )
}
