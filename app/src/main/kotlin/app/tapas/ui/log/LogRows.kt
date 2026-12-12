package app.tapas.ui.log

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.tapas.R
import app.tapas.domain.DayItem
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import app.tapas.domain.StreakUnit
import app.tapas.ui.components.CompletionBead
import app.tapas.ui.components.HabitRow
import app.tapas.ui.components.ProgressBead
import app.tapas.ui.components.Stepper
import app.tapas.ui.components.InkPillButton
import app.tapas.ui.components.TapasIcons
import app.tapas.data.RunningTimer
import app.tapas.domain.TimerRules
import app.tapas.ui.formatClock
import app.tapas.ui.rememberTickingNow
import java.time.LocalDate

/** Callbacks for logging from any screen that shows habit rows. */
data class LogActions(
    val onChecked: (DayItem, Boolean) -> Unit = { _, _ -> },
    val onStep: (DayItem, Boolean) -> Unit = { _, _ -> },
    val onSetAmount: (DayItem, Int) -> Unit = { _, _ -> },
    val onOpenHabit: (Long) -> Unit = {},
    /** Start or pause this habit's timer; null where timers aren't offered. */
    val onTimer: ((DayItem) -> Unit)? = null,
)

/**
 * One habit's row with its logging control. [readOnly] (days outside the edit window) shows the
 * recorded value without any control that could change it.
 */
@Composable
fun HabitItemRow(
    item: DayItem,
    today: LocalDate,
    actions: LogActions,
    readOnly: Boolean = false,
    timer: RunningTimer? = null,
    onExactAmount: () -> Unit,
) {
    val habit = item.habit
    // A running timer for this row: show today's total live, without waiting for a save.
    val live = timer != null && timer.habitId == habit.id && timer.startedOn == item.date
    val now = rememberTickingNow(live)
    val liveSeconds = if (live) TimerRules.elapsedSeconds(timer!!.startedAt, now) else 0L
    val totalSeconds = item.value + liveSeconds
    val status = if (live) {
        stringResource(R.string.minutes_running, formatClock(totalSeconds), item.target / 60)
    } else {
        statusText(item, today)
    }
    when (habit.goalType) {
        GoalType.YES_NO -> HabitRow(
            title = habit.name,
            status = status,
            leading = {
                CompletionBead(
                    checked = item.complete,
                    onCheckedChange = { actions.onChecked(item, it) },
                    label = stringResource(R.string.habit_checkbox, habit.name, status),
                    enabled = !readOnly,
                )
            },
            onOpen = { actions.onOpenHabit(habit.id) },
            openLabel = stringResource(R.string.open_details),
        )
        GoalType.COUNT, GoalType.DURATION -> {
            val minutes = habit.goalType == GoalType.DURATION
            val shown = if (minutes) (totalSeconds / 60).toInt() else item.value
            val progress = if (live) (totalSeconds.toFloat() / item.target).coerceIn(0f, 1f) else item.progress
            val timerHere = minutes && !readOnly && item.date == today && actions.onTimer != null
            val step = if (minutes) stringResource(R.string.five_minutes) else stringResource(R.string.one_unit)
            HabitRow(
                title = habit.name,
                status = status,
                leading = {
                    if (readOnly || live) {
                        ProgressBead(progress, shown.toString(), running = live)
                    } else {
                        val exact = stringResource(R.string.set_exact_value) + ", " + habit.name + ", " + status
                        IconButton(onClick = onExactAmount, modifier = Modifier.size(48.dp).semantics(mergeDescendants = true) { contentDescription = exact }) {
                            ProgressBead(progress, shown.toString())
                        }
                    }
                },
                onOpen = { actions.onOpenHabit(habit.id) },
                openLabel = stringResource(R.string.open_details),
                statusHighlighted = live,
                trailing = if (readOnly) null else if (timerHere) ({
                    val spoken = stringResource(if (live) R.string.pause_timer_named else R.string.start_timer_named, habit.name)
                    InkPillButton(
                        text = stringResource(if (live) R.string.timer_pause else R.string.timer_start),
                        icon = if (live) TapasIcons.Pause else TapasIcons.Play,
                        onClick = { actions.onTimer?.invoke(item) },
                        modifier = Modifier.semantics { contentDescription = spoken },
                        stateLabel = stringResource(if (live) R.string.timer_running else R.string.timer_paused),
                    )
                }) else ({
                    Stepper(
                        onDecrement = { actions.onStep(item, false) },
                        onIncrement = { actions.onStep(item, true) },
                        decrementLabel = stringResource(R.string.remove_amount, step) + ", " + habit.name,
                        incrementLabel = stringResource(R.string.add_amount, step) + ", " + habit.name,
                        decrementEnabled = item.value > 0,
                    )
                }),
            )
        }
    }
}

@Composable
fun statusText(item: DayItem, today: LocalDate): String {
    val habit = item.habit
    if (item.resting) return stringResource(R.string.resting)
    val amount = when (habit.goalType) {
        GoalType.YES_NO -> null
        GoalType.COUNT -> stringResource(R.string.count_progress, item.value, item.target, habit.unit ?: stringResource(R.string.count_unit_default))
        GoalType.DURATION -> stringResource(R.string.minutes_progress, item.value / 60, item.target / 60)
    }
    val weekly = habit.scheduleFrequency() is Frequency.TimesPerWeek
    val base = when {
        weekly -> stringResource(R.string.week_progress, item.weekDone, item.weekTarget)
        amount != null -> amount
        item.complete -> stringResource(R.string.kept)
        item.date == today -> stringResource(R.string.not_yet)
        else -> stringResource(R.string.not_kept)
    }
    // Streaks describe now, so only today's rows mention them; past days just say what happened.
    val streak = if (item.date == today) item.streak.current else 0
    if (streak < 2) return if (weekly && amount != null) stringResource(R.string.with_streak, amount, base) else base
    val streakText = if (item.streak.unit == StreakUnit.WEEKS) {
        pluralStringResource(R.plurals.streak_weeks, streak, streak)
    } else {
        pluralStringResource(R.plurals.streak_days, streak, streak)
    }
    return if (habit.goalType == GoalType.YES_NO && !weekly) streakText else stringResource(R.string.with_streak, base, streakText)
}

private fun app.tapas.domain.Habit.scheduleFrequency() = currentSchedule.frequency

/** Type an exact amount for a count (units) or duration (minutes) habit. */
@Composable
fun AmountDialog(item: DayItem, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
    val minutes = item.habit.goalType == GoalType.DURATION
    var text by rememberSaveable { mutableStateOf((if (minutes) item.value / 60 else item.value).toString()) }
    val parsed = text.toIntOrNull()?.takeIf { it in 0..99_999 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(item.habit.name) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.filter(Char::isDigit).take(5) },
                label = { Text(stringResource(if (minutes) R.string.value_dialog_minutes else R.string.value_dialog_amount)) },
                singleLine = true,
                isError = parsed == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        },
        confirmButton = { TextButton(onClick = { parsed?.let(onSave) }, enabled = parsed != null) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

