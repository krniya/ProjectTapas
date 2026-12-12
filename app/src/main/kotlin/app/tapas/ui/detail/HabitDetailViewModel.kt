package app.tapas.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tapas.data.HabitRepository
import app.tapas.data.Settings
import app.tapas.data.SettingsRepository
import app.tapas.domain.DayPlan
import app.tapas.domain.DayPlanner
import app.tapas.domain.Habit
import app.tapas.domain.HabitStats
import app.tapas.domain.HeatDay
import app.tapas.domain.HeatWeek
import app.tapas.domain.Heatmap
import app.tapas.domain.Stats
import app.tapas.ui.LogController
import app.tapas.ui.rest.RestItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** Weeks in the per-habit heatmap: a rolling year. */
const val DETAIL_WEEKS = 53

data class DetailSelection(val month: YearMonth? = null, val selectedDate: LocalDate? = null)

data class DetailUiState(
    val loading: Boolean = true,
    val missing: Boolean = false,
    val today: LocalDate = LocalDate.MIN,
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val habit: Habit? = null,
    val stats: HabitStats? = null,
    val yearWeeks: List<HeatWeek> = emptyList(),
    val month: YearMonth = YearMonth.of(2000, 1),
    val minMonth: YearMonth = YearMonth.of(2000, 1),
    val monthDays: Map<LocalDate, HeatDay> = emptyMap(),
    val rests: List<RestItem> = emptyList(),
    val dayPlan: DayPlan? = null,
) {
    val canPreviousMonth get() = month.isAfter(minMonth)
    val canNextMonth get() = month.isBefore(YearMonth.from(today))
}

class HabitDetailViewModel(
    private val habitId: Long,
    private val habits: HabitRepository,
    settings: SettingsRepository,
    today: Flow<LocalDate>,
) : ViewModel() {

    private val selection = MutableStateFlow(DetailSelection())
    private val context = combine(today, settings.settings, selection) { t, s, sel -> Triple(t, s, sel) }

    val state: StateFlow<DetailUiState> =
        combine(context, habits.allHabits, habits.logs, habits.rests) { (today, s: Settings, sel), all, logs, rests ->
            val habit = all.firstOrNull { it.id == habitId } ?: return@combine DetailUiState(loading = false, missing = true, today = today)
            val log = logs[habitId].orEmpty()
            val mine = rests.filter { it.habitId == null || it.habitId == habitId }
            val cell = { date: LocalDate -> Heatmap.habitDay(habit, log, mine, date, today) }
            val (from, to) = Heatmap.recentRange(today, s.weekStart, DETAIL_WEEKS)
            val minMonth = YearMonth.from(minOf(habit.createdOn, today))
            val current = YearMonth.from(today)
            val month = (sel.month ?: current).let { if (it.isBefore(minMonth)) minMonth else if (it.isAfter(current)) current else it }
            DetailUiState(
                loading = false,
                today = today,
                weekStart = s.weekStart,
                habit = habit,
                stats = Stats.calculate(habit, log, mine, today, s.weekStart),
                yearWeeks = Heatmap.weeks(from, to, s.weekStart, cell),
                month = month,
                minMonth = minMonth,
                monthDays = (1..month.lengthOfMonth()).associate { month.atDay(it) to cell(month.atDay(it)) },
                rests = mine.filter { !it.end.isBefore(today) }.map { RestItem(it, if (it.habitId == null) null else habit.name) },
                dayPlan = sel.selectedDate?.let { DayPlanner.plan(listOf(habit), logs, rests, it, today, s.weekStart) },
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailUiState())

    val log = LogController(habits, viewModelScope) { state.value.today }

    fun shiftMonth(by: Long) = selection.update { it.copy(month = state.value.month.plusMonths(by)) }
    fun openDay(date: LocalDate) = selection.update { it.copy(selectedDate = date) }
    fun closeDay() = selection.update { it.copy(selectedDate = null) }
    fun planRest(start: LocalDate, end: LocalDate) = viewModelScope.launch { habits.planRest(habitId, start, end) }
    fun cancelRest(id: Long) = viewModelScope.launch { habits.cancelRest(id) }
}
