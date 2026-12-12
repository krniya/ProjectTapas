package app.tapas.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tapas.data.HabitRepository
import app.tapas.data.Settings
import app.tapas.data.SettingsRepository
import app.tapas.domain.DayPlan
import app.tapas.domain.DayPlanner
import app.tapas.domain.HeatDay
import app.tapas.domain.HeatKind
import app.tapas.domain.HeatWeek
import app.tapas.domain.Heatmap
import app.tapas.domain.weekStartOf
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

enum class HistoryMode { YEAR, MONTH }

data class HistorySelection(
    val mode: HistoryMode = HistoryMode.YEAR,
    /** Null means "the current year/month", so the screen follows the date as it changes. */
    val year: Int? = null,
    val month: YearMonth? = null,
    val selectedDate: LocalDate? = null,
)

data class HistoryUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.MIN,
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val mode: HistoryMode = HistoryMode.YEAR,
    val year: Int = 0,
    val minYear: Int = 0,
    val yearWeeks: List<HeatWeek> = emptyList(),
    val fullDays: Int = 0,
    val averagePercent: Int? = null,
    val month: YearMonth = YearMonth.of(2000, 1),
    val minMonth: YearMonth = YearMonth.of(2000, 1),
    val monthDays: Map<LocalDate, HeatDay> = emptyMap(),
    val rests: List<RestItem> = emptyList(),
    val dayPlan: DayPlan? = null,
    val hasHabits: Boolean = false,
) {
    val canPreviousYear get() = year > minYear
    val canNextYear get() = year < today.year
    val canPreviousMonth get() = month.isAfter(minMonth)
    val canNextMonth get() = month.isBefore(YearMonth.from(today))
}

class HistoryViewModel(
    private val habits: HabitRepository,
    settings: SettingsRepository,
    today: Flow<LocalDate>,
) : ViewModel() {

    private val selection = MutableStateFlow(HistorySelection())
    private val context = combine(today, settings.settings, selection) { t, s, sel -> Triple(t, s, sel) }

    val state: StateFlow<HistoryUiState> =
        combine(context, habits.allHabits, habits.logs, habits.rests) { (today, s: Settings, sel), all, logs, rests ->
            val firstDay = all.minOfOrNull { it.createdOn } ?: today
            val minYear = minOf(firstDay.year, today.year)
            val year = (sel.year ?: today.year).coerceIn(minYear, today.year)
            val minMonth = YearMonth.from(minOf(firstDay, today))
            val month = (sel.month ?: YearMonth.from(today)).let { if (it.isBefore(minMonth)) minMonth else if (it.isAfter(YearMonth.from(today))) YearMonth.from(today) else it }
            val cell = { date: LocalDate -> Heatmap.overallDay(all, logs, rests, date, today) }

            // Year view: 1 Jan to 31 Dec, but the current year stops at the end of this week.
            val yearFrom = LocalDate.of(year, 1, 1)
            val yearTo = if (year == today.year) minOf(LocalDate.of(year, 12, 31), weekStartOf(today, s.weekStart).plusDays(6)) else LocalDate.of(year, 12, 31)
            val yearWeeks = Heatmap.weeks(yearFrom, yearTo, s.weekStart, cell)
            val scored = yearWeeks.flatMap { it.days }.filter { it?.kind == HeatKind.Scored }.filterNotNull()
                .filter { !it.isToday || it.fraction >= 1f } // an unfinished today isn't a result yet

            val monthDays = (1..month.lengthOfMonth()).associate { month.atDay(it) to cell(month.atDay(it)) }
            val names = all.associate { it.id to it.name }
            HistoryUiState(
                loading = false,
                today = today,
                weekStart = s.weekStart,
                mode = sel.mode,
                year = year,
                minYear = minYear,
                yearWeeks = yearWeeks,
                fullDays = scored.count { it.fraction >= 1f },
                averagePercent = if (scored.isEmpty()) null else (scored.sumOf { it.fraction.toDouble() } / scored.size * 100).toInt(),
                month = month,
                minMonth = minMonth,
                monthDays = monthDays,
                rests = rests.filter { !it.end.isBefore(today) }.map { RestItem(it, it.habitId?.let(names::get)) },
                dayPlan = sel.selectedDate?.let { DayPlanner.plan(all, logs, rests, it, today, s.weekStart) },
                hasHabits = all.isNotEmpty(),
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    val log = LogController(habits, viewModelScope) { state.value.today }

    fun setMode(mode: HistoryMode) = selection.update { it.copy(mode = mode) }
    fun shiftYear(by: Int) = selection.update { it.copy(year = state.value.year + by) }
    fun shiftMonth(by: Long) = selection.update { it.copy(month = state.value.month.plusMonths(by)) }
    fun openDay(date: LocalDate) = selection.update { it.copy(selectedDate = date) }
    fun closeDay() = selection.update { it.copy(selectedDate = null) }

    fun planRest(start: LocalDate, end: LocalDate) = viewModelScope.launch { habits.planRest(null, start, end) }
    fun cancelRest(id: Long) = viewModelScope.launch { habits.cancelRest(id) }
}
