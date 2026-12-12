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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

data class TodayUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.MIN,
    val plan: DayPlan? = null,
    val hasHabits: Boolean = false,
) {
    val date: LocalDate get() = plan?.date ?: today
    val daysBack: Int get() = (today.toEpochDay() - date.toEpochDay()).toInt()
    val canGoBack: Boolean get() = date.isAfter(EditWindow.earliest(today))
    val canGoForward: Boolean get() = date.isBefore(today)
}

/** Seconds added or removed by one step of a duration stepper. */
const val DURATION_STEP_SECONDS = 5 * 60

class TodayViewModel(
    private val habits: HabitRepository,
    settings: SettingsRepository,
    today: Flow<LocalDate>,
) : ViewModel() {

    /** How many days back from today the user is looking (0..7). */
    private val daysBack = MutableStateFlow(0)

    private val context = combine(today, daysBack, settings.settings) { t, back, s -> Triple(t, back, s) }

    val state: StateFlow<TodayUiState> = combine(context, habits.activeHabits, habits.logs, habits.rests) { (today, back, s: Settings), list, logs, rests ->
        val date = today.minusDays(back.toLong().coerceIn(0, EditWindow.DAYS_BACK))
        TodayUiState(
            loading = false,
            today = today,
            plan = DayPlanner.plan(list, logs, rests, date, today, s.weekStart),
            hasHabits = list.isNotEmpty(),
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TodayUiState())

    fun previousDay() = daysBack.value.let { if (it < EditWindow.DAYS_BACK) daysBack.value = it + 1 }
    fun nextDay() = daysBack.value.let { if (it > 0) daysBack.value = it - 1 }
    fun goToToday() { daysBack.value = 0 }

    /** Every write re-checks the edit window against the live date, in case midnight just passed. */
    private fun write(date: LocalDate, block: suspend () -> Unit) {
        val today = state.value.today
        if (!EditWindow.isEditable(date, today)) return
        viewModelScope.launch { block() }
    }

    fun setChecked(habitId: Long, date: LocalDate, checked: Boolean) =
        write(date) { habits.setValue(habitId, date, if (checked) 1 else 0) }

    fun step(habitId: Long, goalType: GoalType, date: LocalDate, up: Boolean) {
        val unit = if (goalType == GoalType.DURATION) DURATION_STEP_SECONDS else 1
        write(date) { habits.adjust(habitId, date, if (up) unit else -unit) }
    }

    /** [amount] is in the goal's display unit: units for counts, minutes for durations. */
    fun setAmount(habitId: Long, goalType: GoalType, date: LocalDate, amount: Int) {
        val value = if (goalType == GoalType.DURATION) amount * 60 else amount
        write(date) { habits.setValue(habitId, date, value.coerceAtLeast(0)) }
    }
}
