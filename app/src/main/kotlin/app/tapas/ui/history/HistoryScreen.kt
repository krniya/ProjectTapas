package app.tapas.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import app.tapas.ui.tapasViewModel
import app.tapas.ui.theme.TapasTheme
import java.time.LocalDate
import java.time.YearMonth

data class HistoryActions(
    val onMode: (HistoryMode) -> Unit = {},
    val onShiftYear: (Int) -> Unit = {},
    val onShiftMonth: (Long) -> Unit = {},
    val onOpenDay: (LocalDate) -> Unit = {},
    val onCloseDay: () -> Unit = {},
    val onPlanRest: (LocalDate, LocalDate) -> Unit = { _, _ -> },
    val onCancelRest: (Long) -> Unit = {},
    val log: LogActions = LogActions(),
)

@Composable
fun HistoryRoute(onOpenHabit: (Long) -> Unit, bottomBar: @Composable () -> Unit) {
    val vm = tapasViewModel { HistoryViewModel(it.habits, it.settings, it.dayTicker.today) }
    val state by vm.state.collectAsStateWithLifecycle()
    HistoryScreen(
        state,
        HistoryActions(
            onMode = vm::setMode,
            onShiftYear = vm::shiftYear,
            onShiftMonth = vm::shiftMonth,
            onOpenDay = vm::openDay,
            onCloseDay = vm::closeDay,
            onPlanRest = { s, e -> vm.planRest(s, e) },
            onCancelRest = { vm.cancelRest(it) },
            log = LogActions(
                onChecked = { item, checked -> vm.log.setChecked(item.habit.id, item.date, checked) },
                onStep = { item, up -> vm.log.step(item.habit.id, item.habit.goalType, item.date, up) },
                onSetAmount = { item, amount -> vm.log.setAmount(item.habit.id, item.habit.goalType, item.date, amount) },
                onOpenHabit = { vm.closeDay(); onOpenHabit(it) },
            ),
        ),
        bottomBar,
    )
}

@Composable
fun HistoryScreen(state: HistoryUiState, actions: HistoryActions, bottomBar: @Composable () -> Unit = {}) {
    var planning by rememberSaveable { mutableStateOf(false) }
    Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = bottomBar) { padding ->
        if (state.loading) return@Scaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Text(
                stringResource(R.string.history_title),
                Modifier.padding(start = 12.dp, top = 16.dp).semantics { heading() },
                style = MaterialTheme.typography.displaySmall,
            )
            val modes = listOf(HistoryMode.YEAR to R.string.view_year, HistoryMode.MONTH to R.string.view_month)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                modes.forEachIndexed { i, (mode, label) ->
                    SegmentedButton(
                        selected = state.mode == mode,
                        onClick = { actions.onMode(mode) },
                        shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                    ) { Text(stringResource(label)) }
                }
            }
            if (!state.hasHabits) {
                Text(
                    stringResource(R.string.no_history_yet),
                    Modifier.padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (state.mode == HistoryMode.YEAR) {
                YearView(state, actions)
            } else {
                MonthView(state, actions)
            }
            RestSection(
                items = state.rests,
                today = state.today,
                onPlan = { planning = true },
                onCancel = actions.onCancelRest,
                modifier = Modifier.padding(top = 8.dp, bottom = 24.dp),
            )
        }
    }
    state.dayPlan?.let { DayLogSheet(it, state.today, actions.log, actions.onCloseDay) }
    if (planning) {
        RestPlannerDialog(
            title = stringResource(R.string.plan_rest_for, stringResource(R.string.rest_all_habits).lowercase()),
            today = state.today,
            onPlan = { s, e -> actions.onPlanRest(s, e); planning = false },
            onDismiss = { planning = false },
        )
    }
}

@Composable
private fun Switcher(label: String, canBack: Boolean, canForward: Boolean, backLabel: String, forwardLabel: String, onBack: () -> Unit, onForward: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack, enabled = canBack, modifier = Modifier.size(48.dp)) {
            Icon(TapasIcons.Back, contentDescription = backLabel)
        }
        Text(
            label,
            Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        IconButton(onClick = onForward, enabled = canForward, modifier = Modifier.size(48.dp)) {
            Icon(TapasIcons.Forward, contentDescription = forwardLabel)
        }
    }
}

@Composable
private fun YearView(state: HistoryUiState, actions: HistoryActions) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Switcher(
            state.year.toString(), state.canPreviousYear, state.canNextYear,
            stringResource(R.string.previous_year), stringResource(R.string.next_year),
            { actions.onShiftYear(-1) }, { actions.onShiftYear(1) },
        )
        BeadHeatmap(state.yearWeeks, Modifier.padding(horizontal = 12.dp), beadSize = 14.dp, gap = 4.dp, onDayClick = actions.onOpenDay)
        HeatLegend(Modifier.padding(horizontal = 12.dp))
        Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                pluralStringResource(R.plurals.days_fully_kept, state.fullDays, state.fullDays, state.year.toString()),
                style = MaterialTheme.typography.titleMedium,
            )
            state.averagePercent?.let {
                Text(stringResource(R.string.average_kept, it), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun MonthView(state: HistoryUiState, actions: HistoryActions) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Switcher(
            Dates.monthYear(state.month), state.canPreviousMonth, state.canNextMonth,
            stringResource(R.string.previous_month), stringResource(R.string.next_month),
            { actions.onShiftMonth(-1) }, { actions.onShiftMonth(1) },
        )
        MonthCalendar(state.month, state.weekStart, state.monthDays, Modifier.padding(horizontal = 4.dp), onDayClick = actions.onOpenDay)
    }
}

private fun previewHistory(mode: HistoryMode): HistoryUiState {
    val weeks = sampleHeatWeeks(weeks = 50)
    return HistoryUiState(
        loading = false,
        today = LocalDate.of(2026, 12, 12),
        mode = mode,
        year = 2026,
        minYear = 2026,
        yearWeeks = weeks,
        fullDays = 112,
        averagePercent = 71,
        month = YearMonth.of(2026, 12),
        minMonth = YearMonth.of(2026, 1),
        monthDays = weeks.flatMap { it.days }.filterNotNull().associateBy { it.date },
        hasHabits = true,
    )
}

@ThemePreviews
@Composable
private fun HistoryYearPreview() = TapasTheme { HistoryScreen(previewHistory(HistoryMode.YEAR), HistoryActions()) }

@ThemePreviews
@Composable
private fun HistoryMonthPreview() = TapasTheme { HistoryScreen(previewHistory(HistoryMode.MONTH), HistoryActions()) }
