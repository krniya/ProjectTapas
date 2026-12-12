package app.tapas.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tapas.data.HabitRepository
import app.tapas.data.Settings
import app.tapas.data.SettingsRepository
import app.tapas.domain.DayPlan
import app.tapas.domain.DayPlanner
import app.tapas.domain.EditWindow
import app.tapas.domain.GoalType
import app.tapas.domain.HeatWeek
import app.tapas.domain.Heatmap
import app.tapas.data.RunningTimer
import app.tapas.platform.TimerControls
import app.tapas.ui.LogController
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/** Weeks shown in the compact strip on Today. */
const val RECENT_WEEKS = 16

data class TodayUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.MIN,
    val plan: DayPlan? = null,
    val hasHabits: Boolean = false,
    val recent: List<HeatWeek> = emptyList(),
    val timer: RunningTimer? = null,
) {
    val date: LocalDate get() = plan?.date ?: today
    val daysBack: Int get() = (today.toEpochDay() - date.toEpochDay()).toInt()
    val canGoBack: Boolean get() = date.isAfter(EditWindow.earliest(today))
    val canGoForward: Boolean get() = date.isBefore(today)
}

class TodayViewModel(
    habits: HabitRepository,
    settings: SettingsRepository,
    today: Flow<LocalDate>,
    private val timer: TimerControls? = null,
) : ViewModel() {

    private data class Context(val today: LocalDate, val back: Int, val settings: Settings, val timer: RunningTimer?)

    /** One-off messages, e.g. "Study paused, 25 min saved". */
    private val _messages = MutableSharedFlow<TimerSaved>(extraBufferCapacity = 4)
    val messages: SharedFlow<TimerSaved> = _messages

    /** How many days back from today the user is looking (0..7). */
    private val daysBack = MutableStateFlow(0)

    private val context = combine(today, daysBack, settings.settings, timer?.running ?: flowOf(null)) { t, back, s, running -> Context(t, back, s, running) }

    val state: StateFlow<TodayUiState> =
        combine(context, habits.activeHabits, habits.allHabits, habits.logs, habits.rests) { (today, back, s, running), active, all, logs, rests ->
            val date = today.minusDays(back.toLong().coerceIn(0, EditWindow.DAYS_BACK))
            val (from, to) = Heatmap.recentRange(today, s.weekStart, RECENT_WEEKS)
            TodayUiState(
                loading = false,
                today = today,
                plan = DayPlanner.plan(active, logs, rests, date, today, s.weekStart),
                hasHabits = active.isNotEmpty(),
                recent = Heatmap.weeks(from, to, s.weekStart) { Heatmap.overallDay(all, logs, rests, it, today) },
                timer = running,
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    private val log = LogController(habits, viewModelScope) { state.value.today }

    fun previousDay() = daysBack.value.let { if (it < EditWindow.DAYS_BACK) daysBack.value = it + 1 }
    fun nextDay() = daysBack.value.let { if (it > 0) daysBack.value = it - 1 }
    fun goToToday() { daysBack.value = 0 }

    fun setChecked(habitId: Long, date: LocalDate, checked: Boolean) = log.setChecked(habitId, date, checked)
    fun step(habitId: Long, goalType: GoalType, date: LocalDate, up: Boolean) = log.step(habitId, goalType, date, up)
    fun setAmount(habitId: Long, goalType: GoalType, date: LocalDate, amount: Int) = log.setAmount(habitId, goalType, date, amount)

    /** Start this habit's timer, or pause (and save) it if it's the one running. */
    fun toggleTimer(habitId: Long, habitName: String) {
        val controls = timer ?: return
        val running = state.value.timer
        viewModelScope.launch {
            val previousName = running?.let { r -> state.value.plan?.let { p -> (p.due + p.other).firstOrNull { it.habit.id == r.habitId }?.habit?.name } }
            val saved = if (running?.habitId == habitId) controls.pause() else controls.start(habitId)
            if (saved > 0 && previousName != null) _messages.emit(TimerSaved(previousName, (saved / 60).toInt()))
        }
    }
}

data class TimerSaved(val habitName: String, val minutes: Int)
