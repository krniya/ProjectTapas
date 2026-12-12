package app.tapas.ui

import app.tapas.data.HabitRepository
import app.tapas.domain.EditWindow
import app.tapas.domain.GoalType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Seconds added or removed by one step of a duration stepper. */
const val DURATION_STEP_SECONDS = 5 * 60

/**
 * Logging used by every screen that edits entries (Today, the day sheet, habit detail).
 * Each write re-checks the edit window against the live date, in case midnight just passed.
 */
class LogController(
    private val habits: HabitRepository,
    private val scope: CoroutineScope,
    private val today: () -> LocalDate,
) {
    private fun write(date: LocalDate, block: suspend () -> Unit) {
        if (!EditWindow.isEditable(date, today())) return
        scope.launch { block() }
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
