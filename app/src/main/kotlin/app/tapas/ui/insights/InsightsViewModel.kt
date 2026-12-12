package app.tapas.ui.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tapas.data.HabitRepository
import app.tapas.data.SettingsRepository
import app.tapas.domain.GoalType
import app.tapas.domain.Habit
import app.tapas.domain.PeriodReview
import app.tapas.domain.Review
import app.tapas.domain.TrendPoint
import app.tapas.domain.weekStartOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

enum class ReviewMode { WEEK, MONTH }

/** How many weeks or months a trend chart shows. */
const val TREND_PERIODS = 12

data class InsightsSelection(
    val mode: ReviewMode = ReviewMode.WEEK,
    /** Periods back from the current one (0 = this week / this month). */
    val back: Int = 0,
    /** The habit whose trend is shown; null = all habits (the overall score). */
    val trendHabitId: Long? = null,
    val trendMonths: Boolean = false,
)

data class InsightsUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.MIN,
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val selection: InsightsSelection = InsightsSelection(),
    val review: PeriodReview? = null,
    val maxBack: Int = 0,
    val habits: List<Habit> = emptyList(),
    val trendHabit: Habit? = null,
    /** Totals (units/seconds) for counts and durations; otherwise completion rates 0–1. */
    val trendIsTotals: Boolean = false,
    val trend: List<TrendPoint> = emptyList(),
) {
    val canPrevious get() = selection.back < maxBack
    val canNext get() = selection.back > 0
}

class InsightsViewModel(
    habits: HabitRepository,
    settings: SettingsRepository,
    today: Flow<LocalDate>,
) : ViewModel() {

    private val selection = MutableStateFlow(InsightsSelection())
    private val context = combine(today, settings.settings, selection) { t, s, sel -> Triple(t, s, sel) }

    val state: StateFlow<InsightsUiState> =
        combine(context, habits.allHabits, habits.activeHabits, habits.logs, habits.rests) { (today, s, sel), all, active, logs, rests ->
            val first = all.minOfOrNull { it.createdOn } ?: today
            val maxBack = when (sel.mode) {
                ReviewMode.WEEK -> ((weekStartOf(today, s.weekStart).toEpochDay() - weekStartOf(first, s.weekStart).toEpochDay()) / 7).toInt()
                ReviewMode.MONTH -> (YearMonth.from(today).let { it.year * 12 + it.monthValue } - YearMonth.from(first).let { it.year * 12 + it.monthValue })
            }.coerceAtLeast(0)
            val back = sel.back.coerceIn(0, maxBack)
            val review = when (sel.mode) {
                ReviewMode.WEEK -> Review.week(all, logs, rests, today.minusWeeks(back.toLong()), today, s.weekStart)
                ReviewMode.MONTH -> Review.month(all, logs, rests, YearMonth.from(today).minusMonths(back.toLong()), today, s.weekStart)
            }
            val trendHabit = sel.trendHabitId?.let { id -> all.firstOrNull { it.id == id } }
            val totals = trendHabit != null && trendHabit.goalType != GoalType.YES_NO
            InsightsUiState(
                loading = false,
                today = today,
                weekStart = s.weekStart,
                selection = sel.copy(back = back),
                review = review,
                maxBack = maxBack,
                habits = active,
                trendHabit = trendHabit,
                trendIsTotals = totals,
                trend = Review.trend(all, logs, rests, today, s.weekStart, TREND_PERIODS, sel.trendMonths, trendHabit, totals),
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState())

    fun setMode(mode: ReviewMode) = selection.update { it.copy(mode = mode, back = 0) }
    fun shift(by: Int) = selection.update { it.copy(back = (it.back - by).coerceAtLeast(0)) }
    fun setTrendHabit(id: Long?) = selection.update { it.copy(trendHabitId = id) }
    fun setTrendMonths(months: Boolean) = selection.update { it.copy(trendMonths = months) }
}
