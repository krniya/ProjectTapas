package app.tapas.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import app.tapas.domain.HabitStats
import app.tapas.domain.Schedule
import app.tapas.domain.Streak
import app.tapas.domain.StreakUnit
import app.tapas.ui.Dates
import app.tapas.ui.components.BeadHeatmap
import app.tapas.ui.components.HeatLegend
import app.tapas.ui.components.MonthCalendar
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.components.sampleHeatWeeks
import app.tapas.ui.log.DayLogSheet
import app.tapas.ui.log.LogActions
import app.tapas.ui.rest.RestPlannerDialog
import app.tapas.ui.rest.RestSection
import app.tapas.ui.share.ShareSheet
import app.tapas.ui.tapasViewModel
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import java.time.LocalDate
import java.time.YearMonth

data class DetailActions(
    val onBack: () -> Unit = {},
    val onEdit: () -> Unit = {},
    val onShare: () -> Unit = {},
    val onShiftMonth: (Long) -> Unit = {},
    val onOpenDay: (LocalDate) -> Unit = {},
    val onCloseDay: () -> Unit = {},
    val onPlanRest: (LocalDate, LocalDate) -> Unit = { _, _ -> },
    val onCancelRest: (Long) -> Unit = {},
    val log: LogActions = LogActions(),
)

@Composable
fun HabitDetailRoute(habitId: Long, onBack: () -> Unit, onEdit: () -> Unit) {
    val vm = tapasViewModel(key = "detail-$habitId") { HabitDetailViewModel(habitId, it.habits, it.settings, it.dayTicker.today) }
    val state by vm.state.collectAsStateWithLifecycle()
    var sharing by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.missing) { if (state.missing) onBack() }
    if (sharing) ShareSheet(habitId = habitId, onDismiss = { sharing = false })
    HabitDetailScreen(
        state,
        DetailActions(
            onBack = onBack,
            onEdit = onEdit,
            onShare = { sharing = true },
            onShiftMonth = vm::shiftMonth,
            onOpenDay = vm::openDay,
            onCloseDay = vm::closeDay,
            onPlanRest = { s, e -> vm.planRest(s, e) },
            onCancelRest = { vm.cancelRest(it) },
            log = LogActions(
                onChecked = { item, checked -> vm.log.setChecked(item.habit.id, item.date, checked) },
                onStep = { item, up -> vm.log.step(item.habit.id, item.habit.goalType, item.date, up) },
                onSetAmount = { item, amount -> vm.log.setAmount(item.habit.id, item.habit.goalType, item.date, amount) },
                onOpenHabit = { vm.closeDay() },
            ),
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitDetailScreen(state: DetailUiState, actions: DetailActions) {
    var planning by rememberSaveable { mutableStateOf(false) }
    val habit = state.habit
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(TapasIcons.Back, contentDescription = stringResource(R.string.back)) } },
                actions = {
                    if (habit != null) {
                        IconButton(onClick = actions.onShare) { Icon(TapasIcons.Share, contentDescription = stringResource(R.string.share)) }
                        TextButton(onClick = actions.onEdit, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.edit)) }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (state.loading || habit == null) return@Scaffold
        val stats = state.stats
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp)) {
                Text(habit.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                habit.description?.let {
                    Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                habit.archivedOn?.let {
                    Text(stringResource(R.string.archived_on, Dates.long(it)), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (stats != null) StatsRow(habit, stats)

            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SectionTitle(stringResource(R.string.past_year))
                BeadHeatmap(state.yearWeeks, Modifier.padding(horizontal = 12.dp), beadSize = 14.dp, gap = 4.dp, onDayClick = actions.onOpenDay)
                HeatLegend(Modifier.padding(horizontal = 12.dp))
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { actions.onShiftMonth(-1) }, enabled = state.canPreviousMonth, modifier = Modifier.size(48.dp)) {
                        Icon(TapasIcons.Back, contentDescription = stringResource(R.string.previous_month))
                    }
                    Text(
                        Dates.monthYear(state.month),
                        Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                    )
                    IconButton(onClick = { actions.onShiftMonth(1) }, enabled = state.canNextMonth, modifier = Modifier.size(48.dp)) {
                        Icon(TapasIcons.Forward, contentDescription = stringResource(R.string.next_month))
                    }
                }
                MonthCalendar(state.month, state.weekStart, state.monthDays, Modifier.padding(horizontal = 4.dp), onDayClick = actions.onOpenDay)
            }

            if (habit.archivedOn == null) {
                RestSection(
                    items = state.rests,
                    today = state.today,
                    onPlan = { planning = true },
                    onCancel = actions.onCancelRest,
                    planLabel = stringResource(R.string.plan_rest_for, habit.name),
                    modifier = Modifier.padding(bottom = 32.dp),
                )
            }
        }
    }
    state.dayPlan?.let { DayLogSheet(it, state.today, actions.log, actions.onCloseDay) }
    if (planning && habit != null) {
        RestPlannerDialog(
            title = stringResource(R.string.plan_rest_for, habit.name),
            today = state.today,
            onPlan = { s, e -> actions.onPlanRest(s, e); planning = false },
            onDismiss = { planning = false },
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, Modifier.padding(horizontal = 12.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun StatsRow(habit: Habit, stats: HabitStats) {
    val none = stringResource(R.string.stat_none)
    fun pct(rate: Float?) = rate?.let { (it * 100).toInt() }
    val total = when (habit.goalType) {
        GoalType.YES_NO -> pluralStringResource(R.plurals.stat_days, stats.total.toInt(), stats.total.toInt())
        GoalType.COUNT -> stringResource(R.string.total_units, stats.total.toInt(), habit.unit ?: stringResource(R.string.count_unit_default))
        GoalType.DURATION -> {
            val minutes = (stats.total / 60).toInt()
            if (minutes >= 60) stringResource(R.string.total_hours, minutes / 60, minutes % 60) else stringResource(R.string.total_minutes, minutes)
        }
    }
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        maxItemsInEachRow = 2,
    ) {
        Stat(stringResource(R.string.stat_current), streakText(stats.streak, stats.streak.current), Modifier.weight(1f))
        Stat(stringResource(R.string.stat_best), streakText(stats.streak, stats.streak.best), Modifier.weight(1f))
        Stat(stringResource(R.string.stat_rate30), pct(stats.rate30)?.let { stringResource(R.string.percent, it) } ?: none, Modifier.weight(1f))
        Stat(stringResource(R.string.stat_total), total, Modifier.weight(1f))
    }
}

@Composable
private fun streakText(streak: Streak, value: Int): String =
    if (streak.unit == StreakUnit.WEEKS) pluralStringResource(R.plurals.stat_weeks, value, value)
    else pluralStringResource(R.plurals.stat_days, value, value)

@Composable
private fun Stat(label: String, value: String, modifier: Modifier) {
    Surface(modifier.widthIn(min = 140.dp), shape = MaterialTheme.shapes.medium, color = TapasTheme.colors.sheet) {
        Column(Modifier.padding(16.dp).semantics(mergeDescendants = true) {}) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.headlineSmall.tabular)
        }
    }
}

@ThemePreviews
@Composable
private fun DetailPreview() = TapasTheme {
    val start = LocalDate.of(2026, 1, 5)
    val habit = Habit(1, "Meditate", "A quiet mind before the day begins", GoalType.YES_NO, null, 0, start, null, listOf(Schedule(start, Frequency.Daily, 1)))
    val weeks = sampleHeatWeeks(weeks = 53)
    HabitDetailScreen(
        DetailUiState(
            loading = false,
            today = LocalDate.of(2026, 12, 12),
            habit = habit,
            stats = HabitStats(Streak(21, 48, StreakUnit.DAYS), 0.87f, 0.79f, 0.79f, 268),
            yearWeeks = weeks,
            month = YearMonth.of(2026, 12),
            minMonth = YearMonth.of(2026, 1),
            monthDays = weeks.flatMap { it.days }.filterNotNull().associateBy { it.date },
        ),
        DetailActions(),
    )
}
