package app.tapas.ui.train

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapas.R
import app.tapas.domain.train.Catalogue
import app.tapas.domain.train.Load
import app.tapas.domain.train.Measure
import app.tapas.domain.train.Routine
import app.tapas.ui.Dates
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.tapasViewModel
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular

data class TrainActions(
    val onStart: (Routine?) -> Unit = {},
    val onResume: (Long) -> Unit = {},
    val onUseStarter: () -> Unit = {},
    val onNewRoutine: () -> Unit = {},
    val onRoutines: () -> Unit = {},
    val onExercises: () -> Unit = {},
    val onBodyweight: (Double?) -> Unit = {},
)

@Composable
fun TrainRoute(
    onOpenWorkout: (Long) -> Unit,
    onRoutines: () -> Unit,
    onNewRoutine: () -> Unit,
    onExercises: () -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val vm = tapasViewModel { TrainViewModel(it.train, it.settings, it.food, it.dayTicker.today) }
    val state by vm.state.collectAsStateWithLifecycle()
    val emptyName = stringResource(R.string.workout_empty_name)
    TrainScreen(
        state,
        TrainActions(
            onStart = { routine -> vm.start(routine, emptyName, onOpenWorkout) },
            onResume = onOpenWorkout,
            onUseStarter = vm::installStarter,
            onNewRoutine = onNewRoutine,
            onRoutines = onRoutines,
            onExercises = onExercises,
            onBodyweight = { vm.setBodyweight(it) },
        ),
        bottomBar,
    )
}

@Composable
fun TrainScreen(state: TrainUiState, actions: TrainActions, bottomBar: @Composable () -> Unit = {}) {
    var editingWeight by rememberSaveable { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Scaffold(containerColor = scheme.background, bottomBar = bottomBar) { padding ->
        if (state.loading) return@Scaffold
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.train_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                Text(Dates.weekdayDayMonth(state.today), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            }

            state.active?.let { active ->
                Button(
                    onClick = { actions.onResume(active.id) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = TapasTheme.colors.guru, contentColor = TapasTheme.colors.onGuru),
                ) { Text(stringResource(R.string.train_resume) + ": " + active.name) }
            }

            if (state.routines.isEmpty()) {
                CardColumn {
                    Text(stringResource(R.string.train_empty_title), style = MaterialTheme.typography.headlineSmall)
                    Text(stringResource(R.string.train_empty_body), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    Button(onClick = actions.onUseStarter, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.train_use_starter)) }
                    OutlinedButton(onClick = actions.onNewRoutine, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.train_make_routine)) }
                    TextButton(onClick = { actions.onStart(null) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.train_start_empty)) }
                }
            } else {
                WeekStrip(state.week, state.routines, Modifier.padding(horizontal = 6.dp))
                state.next?.let { routine -> NextRoutineCard(routine, state, actions) }
            }

            if (state.monthWorkouts > 0) {
                Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.train_this_month), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Stat(state.monthWorkouts.toString(), stringResource(R.string.train_stat_workouts))
                        Stat(state.monthSets.toString(), stringResource(R.string.train_stat_sets))
                        Stat(state.monthReps.toString(), stringResource(R.string.train_stat_reps))
                    }
                }
            }

            if (state.records.isNotEmpty()) {
                CardColumn {
                    Text(stringResource(R.string.train_records), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                    state.records.forEach { r ->
                        val what = when {
                            r.exercise.measure == Measure.TIME -> stringResource(R.string.seconds_short, r.set.seconds ?: 0)
                            r.set.load == Load.BODYWEIGHT -> stringResource(R.string.train_stat_reps).let { "${r.set.reps} $it" }
                            else -> "${loadLabel(r.set.load, r.set.weightKg, r.exercise.perHand)} × ${r.set.reps}"
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.train_record_line, r.exercise.name, what), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Text(Dates.short(r.date), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        }
                    }
                }
            }

            if (state.muscles.isNotEmpty()) {
                CardColumn {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                        Text(stringResource(R.string.train_muscles_week), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.train_muscles_aim), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                    }
                    MuscleBars(state.muscles)
                }
            }

            CardColumn {
                Text(stringResource(R.string.train_skills), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                state.skills.forEach { SkillRow(it, state) }
            }

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = actions.onRoutines, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(stringResource(R.string.train_routines)) }
                OutlinedButton(onClick = actions.onExercises, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) { Text(stringResource(R.string.train_exercises)) }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 56.dp)
                    .clickable { editingWeight = true }
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.train_bodyweight), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(
                    state.train.bodyweightKg?.let { stringResource(R.string.kg, kg(it)) } ?: stringResource(R.string.train_bodyweight_unset),
                    style = MaterialTheme.typography.bodyLarge,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
    if (editingWeight) {
        BodyweightDialog(state.train.bodyweightKg, onDismiss = { editingWeight = false }) {
            actions.onBodyweight(it)
            editingWeight = false
        }
    }
}

@Composable
private fun Stat(value: String, label: String) {
    Column {
        Text(value, style = MaterialTheme.typography.headlineMedium.tabular)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun NextRoutineCard(routine: Routine, state: TrainUiState, actions: TrainActions) {
    val scheme = MaterialTheme.colorScheme
    CardColumn {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Column {
                state.nextDate?.let { date ->
                    Text(
                        if (date == state.today) stringResource(R.string.train_state_today).replaceFirstChar { it.uppercase() } else Dates.weekday(date),
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.primary,
                    )
                }
                Text(routine.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            }
            Text(pluralStringResource(R.plurals.train_exercises_count, routine.items.size, routine.items.size), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        routine.items.forEach { item ->
            val exercise = state.exercises[item.exerciseId]
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(exercise?.name.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Text(planLabel(item, exercise), style = MaterialTheme.typography.bodyMedium.tabular, color = scheme.onSurfaceVariant)
            }
        }
        if (state.active == null) {
            Button(onClick = { actions.onStart(routine) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.train_start)) }
            TextButton(onClick = { actions.onStart(null) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.train_start_empty)) }
        }
    }
}

@Composable
private fun SkillRow(item: SkillItem, state: TrainUiState) {
    val scheme = MaterialTheme.colorScheme
    val steps = item.path.steps
    val total = steps.size
    val next = steps.getOrNull(item.reached)
    val nextName = next?.let { s -> state.exercises.values.firstOrNull { it.key == s.key }?.name ?: Catalogue.byKey[s.key]?.name }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(item.path.name, style = MaterialTheme.typography.bodyLarge)
            Text(
                if (next == null) stringResource(R.string.train_skill_done) else stringResource(R.string.train_skill_step, item.reached + 1, total),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        SkillBeads(total, item.reached)
        if (next != null && nextName != null) {
            val goal = when {
                next.seconds != null -> stringResource(R.string.seconds_short, next.seconds)
                next.reps != null && next.sets > 1 -> stringResource(R.string.sets_reps, next.sets, next.reps)
                else -> next.reps?.toString().orEmpty()
            }
            val added = if (next.addedKg > 0) " " + stringResource(R.string.kg_added, kg(next.addedKg)) else ""
            Text(stringResource(R.string.train_skill_next, "$nextName, $goal$added"), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
fun BodyweightDialog(current: Double?, onDismiss: () -> Unit, onSave: (Double?) -> Unit) {
    var text by rememberSaveable { mutableStateOf(current?.let(::kg).orEmpty()) }
    val value = text.replace(',', '.').toDoubleOrNull()
    val valid = text.isBlank() || (value != null && value in 20.0..400.0)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.train_bodyweight)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.train_bodyweight_hint), style = MaterialTheme.typography.bodyMedium)
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(6) },
                    label = { Text(stringResource(R.string.workout_col_kg)) },
                    singleLine = true,
                    isError = !valid,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onSave(value) }, enabled = valid) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@ThemePreviews
@Composable
private fun TrainEmptyPreview() = TapasTheme {
    TrainScreen(TrainUiState(loading = false, today = java.time.LocalDate.of(2026, 12, 12), skills = Catalogue.skillPaths.map { SkillItem(it, 1) }), TrainActions())
}
