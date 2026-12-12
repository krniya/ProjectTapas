package app.tapas.ui.today

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapas.R
import app.tapas.domain.DayItem
import app.tapas.domain.DayPlan
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import app.tapas.domain.StreakUnit
import app.tapas.ui.components.CompletionBead
import app.tapas.ui.components.DayHeader
import app.tapas.ui.components.HabitDivider
import app.tapas.ui.components.HabitRow
import app.tapas.ui.components.HabitSheet
import app.tapas.ui.components.MalaStrand
import app.tapas.ui.components.ProgressBead
import app.tapas.ui.components.Stepper
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.TapasMark
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.tapasViewModel
import app.tapas.ui.theme.TapasTheme
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun TodayRoute(
    onAddHabit: () -> Unit,
    onOpenHabit: (Long) -> Unit,
    onManage: () -> Unit,
) {
    val vm = tapasViewModel { TodayViewModel(it.habits, it.settings, it.dayTicker.today) }
    val state by vm.state.collectAsStateWithLifecycle()
    TodayScreen(
        state = state,
        actions = TodayActions(
            onPrevious = vm::previousDay,
            onNext = vm::nextDay,
            onToday = vm::goToToday,
            onChecked = { item, checked -> vm.setChecked(item.habit.id, item.date, checked) },
            onStep = { item, up -> vm.step(item.habit.id, item.habit.goalType, item.date, up) },
            onSetAmount = { item, amount -> vm.setAmount(item.habit.id, item.habit.goalType, item.date, amount) },
            onAddHabit = onAddHabit,
            onOpenHabit = onOpenHabit,
            onManage = onManage,
        ),
    )
}

data class TodayActions(
    val onPrevious: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onToday: () -> Unit = {},
    val onChecked: (DayItem, Boolean) -> Unit = { _, _ -> },
    val onStep: (DayItem, Boolean) -> Unit = { _, _ -> },
    val onSetAmount: (DayItem, Int) -> Unit = { _, _ -> },
    val onAddHabit: () -> Unit = {},
    val onOpenHabit: (Long) -> Unit = {},
    val onManage: () -> Unit = {},
)

@Composable
fun TodayScreen(state: TodayUiState, actions: TodayActions) {
    var amountFor by rememberSaveable { mutableStateOf<Long?>(null) }
    var showOther by rememberSaveable { mutableStateOf(false) }
    val plan = state.plan

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (state.hasHabits) {
                val label = stringResource(R.string.new_habit)
                ExtendedFloatingActionButton(
                    onClick = actions.onAddHabit,
                    // The FAB's text isn't exposed to accessibility services on its own (seen on API 36).
                    modifier = Modifier.semantics { contentDescription = label },
                    icon = { Icon(TapasIcons.Plus, contentDescription = null) },
                    text = { Text(stringResource(R.string.new_habit)) },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                )
            }
        },
    ) { padding ->
        if (state.loading || plan == null) return@Scaffold
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 96.dp,
            ),
        ) {
            item(key = "top") {
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    TapasMark(Modifier.weight(1f))
                    if (state.hasHabits) {
                        FilledTonalIconButton(
                            onClick = actions.onManage,
                            modifier = Modifier.size(48.dp),
                            colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = TapasTheme.colors.beadTrack),
                        ) { Icon(TapasIcons.Settings, contentDescription = stringResource(R.string.manage_habits)) }
                    }
                }
            }
            item(key = "header") { DateBar(state, actions, showArrows = state.hasHabits) }
            if (!state.hasHabits) {
                item(key = "empty") { EmptyState(actions.onAddHabit) }
                return@LazyColumn
            }
            if (plan.due.isNotEmpty()) {
                item(key = "mala") {
                    Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        MalaStrand(plan.beads, Modifier.weight(1f))
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(R.string.kept_of, plan.kept, plan.due.size), style = MaterialTheme.typography.titleSmall)
                    }
                }
                item(key = "due") {
                    HabitSheet(Modifier.padding(top = 20.dp).animateContentSize()) {
                        plan.due.forEachIndexed { i, item ->
                            if (i > 0) HabitDivider()
                            HabitItemRow(item, state.today, actions) { amountFor = item.habit.id }
                        }
                    }
                }
            } else {
                item(key = "nothing") {
                    Text(
                        stringResource(R.string.nothing_due),
                        Modifier.padding(horizontal = 12.dp, vertical = 24.dp),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (plan.other.isNotEmpty()) {
                item(key = "other-toggle") {
                    TextButton(onClick = { showOther = !showOther }, modifier = Modifier.padding(top = 12.dp)) {
                        Text(stringResource(R.string.not_due_section, plan.other.size))
                        Icon(
                            if (showOther) TapasIcons.Back else TapasIcons.Forward,
                            contentDescription = null,
                            modifier = Modifier.padding(start = 4.dp).size(16.dp),
                        )
                    }
                }
                item(key = "other") {
                    AnimatedVisibility(showOther) {
                        HabitSheet {
                            plan.other.forEachIndexed { i, item ->
                                if (i > 0) HabitDivider()
                                HabitItemRow(item, state.today, actions) { amountFor = item.habit.id }
                            }
                        }
                    }
                }
            }
        }
    }

    val editing = (plan?.due.orEmpty() + plan?.other.orEmpty()).firstOrNull { it.habit.id == amountFor }
    if (editing != null) {
        AmountDialog(editing, onDismiss = { amountFor = null }) { amount ->
            actions.onSetAmount(editing, amount)
            amountFor = null
        }
    }
}

@Composable
private fun DateBar(state: TodayUiState, actions: TodayActions, showArrows: Boolean) {
    val date = state.date
    val weekday = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    val relative = when (state.daysBack) {
        0 -> stringResource(R.string.today_label)
        1 -> stringResource(R.string.yesterday_label)
        else -> pluralStringResource(R.plurals.days_ago, state.daysBack, state.daysBack)
    }
    val formatted = date.format(DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault()))
    Column(Modifier.padding(start = 12.dp, top = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            DayHeader(weekday, "$formatted, ${relative.lowercase()}", Modifier.weight(1f).semantics { heading() })
            if (showArrows) {
                IconButton(onClick = actions.onPrevious, enabled = state.canGoBack, modifier = Modifier.size(48.dp)) {
                    Icon(TapasIcons.Back, contentDescription = stringResource(R.string.previous_day))
                }
                IconButton(onClick = actions.onNext, enabled = state.canGoForward, modifier = Modifier.size(48.dp)) {
                    Icon(TapasIcons.Forward, contentDescription = stringResource(R.string.next_day))
                }
            }
        }
        if (state.daysBack > 0) {
            TextButton(onClick = actions.onToday, contentPadding = PaddingValues(horizontal = 0.dp)) {
                Text(stringResource(R.string.back_to_today))
            }
        }
    }
}

@Composable
private fun HabitItemRow(item: DayItem, today: LocalDate, actions: TodayActions, onExactAmount: () -> Unit) {
    val habit = item.habit
    val status = statusText(item, today)
    when (habit.goalType) {
        GoalType.YES_NO -> HabitRow(
            title = habit.name,
            status = status,
            leading = {
                CompletionBead(
                    checked = item.complete,
                    onCheckedChange = { actions.onChecked(item, it) },
                    label = stringResource(R.string.habit_checkbox, habit.name, status),
                )
            },
            onOpen = { actions.onOpenHabit(habit.id) },
            openLabel = stringResource(R.string.open_details),
        )
        GoalType.COUNT, GoalType.DURATION -> {
            val minutes = habit.goalType == GoalType.DURATION
            val shown = if (minutes) item.value / 60 else item.value
            val step = if (minutes) stringResource(R.string.five_minutes) else stringResource(R.string.one_unit)
            HabitRow(
                title = habit.name,
                status = status,
                leading = {
                    val exact = stringResource(R.string.set_exact_value) + ", " + habit.name + ", " + status
                    IconButton(onClick = onExactAmount, modifier = Modifier.size(48.dp).semantics(mergeDescendants = true) { contentDescription = exact }) {
                        ProgressBead(item.progress, shown.toString())
                    }
                },
                onOpen = { actions.onOpenHabit(habit.id) },
                openLabel = stringResource(R.string.open_details),
                trailing = {
                    Stepper(
                        onDecrement = { actions.onStep(item, false) },
                        onIncrement = { actions.onStep(item, true) },
                        decrementLabel = stringResource(R.string.remove_amount, step) + ", " + habit.name,
                        incrementLabel = stringResource(R.string.add_amount, step) + ", " + habit.name,
                        decrementEnabled = item.value > 0,
                    )
                },
            )
        }
    }
}

@Composable
private fun statusText(item: DayItem, today: LocalDate): String {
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
    val streak = item.streak.current
    if (streak < 2) return if (weekly && amount != null) stringResource(R.string.with_streak, amount, base) else base
    val streakText = if (item.streak.unit == StreakUnit.WEEKS) {
        pluralStringResource(R.plurals.streak_weeks, streak, streak)
    } else {
        pluralStringResource(R.plurals.streak_days, streak, streak)
    }
    return if (habit.goalType == GoalType.YES_NO && !weekly) streakText else stringResource(R.string.with_streak, base, streakText)
}

private fun app.tapas.domain.Habit.scheduleFrequency() = currentSchedule.frequency

@Composable
private fun EmptyState(onAdd: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Decorative only: hidden from TalkBack so it doesn't announce "0 of 3 habits kept".
        MalaStrand(listOf(0f, 0f, 0f), Modifier.width(180.dp).clearAndSetSemantics {})
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Text(
            stringResource(R.string.empty_body),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(4.dp))
        Button(onClick = onAdd, modifier = Modifier.height(48.dp)) {
            Icon(TapasIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
            Box(Modifier.width(8.dp))
            Text(stringResource(R.string.empty_action))
        }
    }
}

@Composable
private fun AmountDialog(item: DayItem, onDismiss: () -> Unit, onSave: (Int) -> Unit) {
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

// --- Previews ----------------------------------------------------------------------------

internal fun previewState(): TodayUiState {
    val today = LocalDate.of(2026, 12, 12)
    val habits = listOf(
        previewHabit(1, "Meditate", GoalType.YES_NO, Frequency.Daily, 1),
        previewHabit(2, "Water", GoalType.COUNT, Frequency.Daily, 8, unit = "glasses"),
        previewHabit(3, "Study", GoalType.DURATION, Frequency.Daily, 3600),
        previewHabit(4, "Run", GoalType.YES_NO, Frequency.TimesPerWeek(3), 1),
    )
    val logs = mapOf(
        1L to (0L..21L).associate { today.minusDays(it) to 1 },
        2L to mapOf(today to 5),
        3L to mapOf(today to 2280),
        4L to mapOf(today.minusDays(2) to 1),
    )
    val plan = app.tapas.domain.DayPlanner.plan(habits, logs, emptyList(), today, today, java.time.DayOfWeek.MONDAY)
    return TodayUiState(loading = false, today = today, plan = plan, hasHabits = true)
}

private fun previewHabit(id: Long, name: String, type: GoalType, f: Frequency, target: Int, unit: String? = null) =
    app.tapas.domain.Habit(
        id, name, null, type, unit, id.toInt(), LocalDate.of(2026, 11, 1), null,
        listOf(app.tapas.domain.Schedule(LocalDate.of(2026, 11, 1), f, target)),
    )

@ThemePreviews
@Composable
private fun TodayPreview() = TapasTheme { TodayScreen(previewState(), TodayActions()) }

@Preview(name = "Empty", showBackground = true)
@Composable
private fun TodayEmptyPreview() = TapasTheme {
    TodayScreen(TodayUiState(loading = false, today = LocalDate.of(2026, 12, 12), plan = DayPlan(LocalDate.of(2026, 12, 12), emptyList(), emptyList())), TodayActions())
}
