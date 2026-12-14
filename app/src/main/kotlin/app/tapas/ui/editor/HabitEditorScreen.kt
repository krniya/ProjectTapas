package app.tapas.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.InputChip
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import app.tapas.ui.formatMinuteOfDay
import app.tapas.ui.rememberNotificationPermission
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapas.R
import app.tapas.domain.GoalType
import app.tapas.ui.components.CompletionBead
import app.tapas.domain.abilities.Ability
import app.tapas.ui.abilities.abilityName
import app.tapas.ui.components.HabitRow
import app.tapas.ui.components.HabitSheet
import app.tapas.ui.components.ProgressBead
import app.tapas.ui.components.Stepper
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.tapasViewModel
import app.tapas.ui.theme.TapasTheme
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HabitEditorRoute(habitId: Long?, onDone: () -> Unit) {
    val vm = tapasViewModel(key = "editor-$habitId") { HabitEditorViewModel(habitId, it.habits) }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.finished) { if (state.finished) onDone() }
    HabitEditorScreen(
        state = state,
        onEdit = vm::edit,
        onToggleWeekday = vm::toggleWeekday,
        onAddReminder = vm::addReminder,
        onRemoveReminder = vm::removeReminder,
        onToggleAbility = vm::toggleAbility,
        onSave = vm::save,
        onClose = onDone,
        onArchive = vm::archive,
        onDelete = vm::delete,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HabitEditorScreen(
    state: EditorState,
    onEdit: ((EditorState) -> EditorState) -> Unit,
    onToggleWeekday: (DayOfWeek) -> Unit,
    onAddReminder: (Int) -> Unit = {},
    onRemoveReminder: (Int) -> Unit = {},
    onToggleAbility: (Ability) -> Unit = {},
    onSave: () -> Unit,
    onClose: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(if (state.isNew) R.string.editor_new_title else R.string.editor_edit_title), style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(TapasIcons.Back, contentDescription = stringResource(R.string.close)) }
                },
                actions = {
                    TextButton(onClick = onSave, enabled = !state.loading, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.save))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = state.name,
                onValueChange = { v -> onEdit { it.copy(name = v.take(60)) } },
                label = { Text(stringResource(R.string.field_name)) },
                singleLine = true,
                isError = state.showErrors && !state.nameValid,
                supportingText = if (state.showErrors && !state.nameValid) ({ Text(stringResource(R.string.field_name_error)) }) else null,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.description,
                onValueChange = { v -> onEdit { it.copy(description = v.take(140)) } },
                label = { Text(stringResource(R.string.field_why)) },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            SectionTitle(R.string.section_goal)
            val goals = listOf(GoalType.YES_NO to R.string.goal_yes_no, GoalType.COUNT to R.string.goal_count, GoalType.DURATION to R.string.goal_duration)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                goals.forEachIndexed { i, (type, label) ->
                    SegmentedButton(
                        selected = state.goalType == type,
                        onClick = { onEdit { it.copy(goalType = type) } },
                        enabled = state.isNew,
                        shape = SegmentedButtonDefaults.itemShape(i, goals.size),
                    ) { Text(stringResource(label)) }
                }
            }
            if (!state.isNew) {
                Text(stringResource(R.string.goal_locked), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            when (state.goalType) {
                GoalType.YES_NO -> Unit
                GoalType.COUNT -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    NumberField(state.targetText, R.string.field_target, state.showErrors && state.targetValue == null, Modifier.weight(1f)) { v ->
                        onEdit { it.copy(targetText = v) }
                    }
                    OutlinedTextField(
                        value = state.unit,
                        onValueChange = { v -> onEdit { it.copy(unit = v.take(20)) } },
                        label = { Text(stringResource(R.string.field_unit)) },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f),
                    )
                }
                GoalType.DURATION -> NumberField(state.minutesText, R.string.field_minutes, state.showErrors && state.targetValue == null, Modifier.fillMaxWidth()) { v ->
                    onEdit { it.copy(minutesText = v) }
                }
            }

            SectionTitle(R.string.section_frequency)
            val kinds = listOf(FrequencyKind.DAILY to R.string.freq_daily, FrequencyKind.WEEKDAYS to R.string.freq_weekdays, FrequencyKind.WEEKLY to R.string.freq_weekly)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                kinds.forEachIndexed { i, (kind, label) ->
                    SegmentedButton(
                        selected = state.frequencyKind == kind,
                        onClick = { onEdit { it.copy(frequencyKind = kind) } },
                        shape = SegmentedButtonDefaults.itemShape(i, kinds.size),
                    ) { Text(stringResource(label)) }
                }
            }
            AnimatedVisibility(state.frequencyKind == FrequencyKind.WEEKDAYS) {
                Column {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        DayOfWeek.entries.forEach { day ->
                            val full = day.getDisplayName(TextStyle.FULL, Locale.getDefault())
                            FilterChip(
                                selected = day in state.weekdays,
                                onClick = { onToggleWeekday(day) },
                                label = { Text(day.getDisplayName(TextStyle.SHORT, Locale.getDefault())) },
                                leadingIcon = if (day in state.weekdays) ({ Icon(TapasIcons.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }) else null,
                                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = full },
                            )
                        }
                    }
                    if (state.showErrors && !state.weekdaysValid) {
                        Text(stringResource(R.string.weekdays_error), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            AnimatedVisibility(state.frequencyKind == FrequencyKind.WEEKLY) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Stepper(
                        onDecrement = { onEdit { it.copy(timesPerWeek = (it.timesPerWeek - 1).coerceAtLeast(1)) } },
                        onIncrement = { onEdit { it.copy(timesPerWeek = (it.timesPerWeek + 1).coerceAtMost(7)) } },
                        decrementLabel = stringResource(R.string.fewer),
                        incrementLabel = stringResource(R.string.more),
                        decrementEnabled = state.timesPerWeek > 1,
                    )
                    Text(
                        if (state.timesPerWeek == 1) stringResource(R.string.once_a_week) else stringResource(R.string.times_per_week, state.timesPerWeek),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            if (!state.isNew) {
                Text(stringResource(R.string.schedule_change_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            RemindersSection(state.reminders, onAddReminder, onRemoveReminder)

            SectionTitle(R.string.editor_builds)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Ability.entries.forEach { a ->
                    FilterChip(
                        selected = a in state.abilities,
                        onClick = { onToggleAbility(a) },
                        label = { Text(abilityName(a)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            Text(stringResource(R.string.editor_builds_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            SectionTitle(R.string.preview_label)
            HabitSheet { PreviewRow(state) }

            if (!state.isNew) {
                Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = onArchive, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.archive))
                    }
                    Text(stringResource(R.string.archive_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    TextButton(onClick = { confirmDelete = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.delete), color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text(stringResource(R.string.delete_title, state.name)) },
            text = { Text(stringResource(R.string.delete_body)) },
            confirmButton = {
                TextButton(onClick = { confirmDelete = false; onDelete() }) {
                    Text(stringResource(R.string.delete_confirm), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RemindersSection(reminders: List<Int>, onAdd: (Int) -> Unit, onRemove: (Int) -> Unit) {
    val context = LocalContext.current
    val permission = rememberNotificationPermission()
    var picking by rememberSaveable { mutableStateOf(false) }
    SectionTitle(R.string.section_reminders)
    if (reminders.isEmpty()) {
        Text(stringResource(R.string.reminders_none), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    } else {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            reminders.forEach { minute ->
                val label = formatMinuteOfDay(context, minute)
                val remove = stringResource(R.string.remove_reminder, label)
                InputChip(
                    selected = false,
                    onClick = { onRemove(minute) },
                    label = { Text(label) },
                    trailingIcon = { Icon(TapasIcons.Plus, contentDescription = null, modifier = Modifier.size(16.dp).rotate(45f)) },
                    modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = remove },
                )
            }
        }
        Text(stringResource(R.string.reminder_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (reminders.isNotEmpty() && !permission.granted) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.notifications_off),
                Modifier.weight(1f),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            TextButton(onClick = permission.openSettings, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.open_notification_settings))
            }
        }
    }
    OutlinedButton(
        onClick = { permission.request(); picking = true },
        modifier = Modifier.heightIn(min = 48.dp),
    ) {
        Icon(TapasIcons.Plus, contentDescription = null, modifier = Modifier.size(18.dp))
        Text(stringResource(R.string.add_reminder), Modifier.padding(start = 8.dp))
    }
    if (picking) {
        TimeDialog(
            initialMinute = 8 * 60,
            onDismiss = { picking = false },
            onPick = { onAdd(it); picking = false },
        )
    }
}

/** A Material time picker in a dialog. Respects the device's 12/24-hour setting. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeDialog(initialMinute: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val context = LocalContext.current
    val state = rememberTimePickerState(
        initialHour = initialMinute / 60,
        initialMinute = initialMinute % 60,
        is24Hour = android.text.format.DateFormat.is24HourFormat(context),
    )
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.pick_time)) },
        text = { TimePicker(state = state) },
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun SectionTitle(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp).semantics { heading() },
    )
}

@Composable
private fun NumberField(value: String, label: Int, error: Boolean, modifier: Modifier, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { onChange(it.filter(Char::isDigit).take(4)) },
        label = { Text(stringResource(label)) },
        singleLine = true,
        isError = error,
        supportingText = if (error) ({ Text(stringResource(R.string.field_target_error)) }) else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier,
    )
}

@Composable
private fun PreviewRow(state: EditorState) {
    val name = state.name.ifBlank { stringResource(R.string.field_name) }
    val frequency = when (state.frequencyKind) {
        FrequencyKind.DAILY -> stringResource(R.string.freq_summary_daily)
        FrequencyKind.WEEKDAYS -> DayOfWeek.entries.filter { it in state.weekdays }
            .joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
        FrequencyKind.WEEKLY -> stringResource(R.string.freq_summary_weekly, state.timesPerWeek)
    }
    when (state.goalType) {
        GoalType.YES_NO -> HabitRow(name, frequency, leading = { CompletionBead(false, {}, name, enabled = false) })
        GoalType.COUNT -> HabitRow(
            name,
            stringResource(R.string.count_progress, 0, state.targetValue ?: 0, state.unit.ifBlank { stringResource(R.string.count_unit_default) }),
            leading = { ProgressBead(0f, "0") },
        )
        GoalType.DURATION -> HabitRow(
            name,
            stringResource(R.string.minutes_progress, 0, (state.targetValue ?: 0) / 60),
            leading = { ProgressBead(0f, "0") },
        )
    }
}

@ThemePreviews
@Composable
private fun EditorNewPreview() = TapasTheme {
    HabitEditorScreen(
        EditorState(loading = false, name = "Water", goalType = GoalType.COUNT, unit = "glasses", frequencyKind = FrequencyKind.WEEKDAYS),
        onEdit = {}, onToggleWeekday = {}, onSave = {}, onClose = {}, onArchive = {}, onDelete = {},
    )
}

@ThemePreviews
@Composable
private fun EditorEditPreview() = TapasTheme {
    HabitEditorScreen(
        EditorState(loading = false, isNew = false, name = "Run", frequencyKind = FrequencyKind.WEEKLY, timesPerWeek = 3),
        onEdit = {}, onToggleWeekday = {}, onSave = {}, onClose = {}, onArchive = {}, onDelete = {},
    )
}
