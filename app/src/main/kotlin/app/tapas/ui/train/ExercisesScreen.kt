package app.tapas.ui.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.tapas.R
import app.tapas.data.SettingsRepository
import app.tapas.data.TrainRepository
import app.tapas.domain.train.Equipment
import app.tapas.domain.train.Exercise
import app.tapas.domain.train.Measure
import app.tapas.domain.train.Muscle
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.tapasViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class ExercisesViewModel(
    private val repo: TrainRepository,
    private val settings: SettingsRepository,
    today: Flow<LocalDate>,
) : ViewModel() {
    val data: StateFlow<TrainData?> = trainData(repo, settings, today).map { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun setKit(kit: Set<Equipment>) = viewModelScope.launch { settings.setEquipment(kit) }
    fun add(exercise: Exercise) = viewModelScope.launch { repo.addExercise(exercise) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisesRoute(onBack: () -> Unit, onOpen: (Long) -> Unit) {
    val vm = tapasViewModel { ExercisesViewModel(it.train, it.settings, it.dayTicker.today) }
    val data by vm.data.collectAsStateWithLifecycle()
    var creating by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.train_exercises), style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(TapasIcons.Back, contentDescription = stringResource(R.string.back)) } },
                actions = { TextButton(onClick = { creating = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.exercises_new)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        val d = data ?: return@Scaffold
        ExerciseList(
            exercises = d.exercises,
            kit = d.train.equipment,
            onPick = { onOpen(it.id) },
            onKit = vm::setKit,
            modifier = Modifier.fillMaxSize().padding(padding),
        )
    }
    if (creating) {
        NewExerciseDialog(onDismiss = { creating = false }) {
            vm.add(it)
            creating = false
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NewExerciseDialog(onDismiss: () -> Unit, onSave: (Exercise) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var equipment by rememberSaveable { mutableStateOf(Equipment.BODYWEIGHT) }
    var muscle by rememberSaveable { mutableStateOf(Muscle.CHEST) }
    var timed by rememberSaveable { mutableStateOf(false) }
    var bodyweight by rememberSaveable { mutableStateOf(true) }
    var muscleMenu by rememberSaveable { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.exercises_new)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it.take(60) }, label = { Text(stringResource(R.string.exercise_name)) }, singleLine = true)
                Text(stringResource(R.string.exercise_equipment), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Equipment.entries.forEach { e ->
                        FilterChip(
                            selected = equipment == e,
                            onClick = {
                                equipment = e
                                bodyweight = e == Equipment.BODYWEIGHT || e == Equipment.PULLUP_BAR
                            },
                            label = { Text(equipmentName(e)) },
                        )
                    }
                }
                Text(stringResource(R.string.exercise_main_muscle), style = MaterialTheme.typography.labelLarge)
                Box {
                    OutlinedButton(onClick = { muscleMenu = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(muscleName(muscle)) }
                    DropdownMenu(muscleMenu, onDismissRequest = { muscleMenu = false }) {
                        Muscle.entries.forEach { m -> DropdownMenuItem(text = { Text(muscleName(m)) }, onClick = { muscle = m; muscleMenu = false }) }
                    }
                }
                SwitchRow(stringResource(R.string.exercise_measure_time), timed) { timed = it }
                SwitchRow(stringResource(R.string.exercise_uses_bodyweight), bodyweight) { bodyweight = it }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank(),
                onClick = {
                    onSave(
                        Exercise(
                            id = 0, key = null, name = name.trim(), equipment = equipment, primary = listOf(muscle),
                            measure = if (timed) Measure.TIME else Measure.REPS,
                            bodyweightShare = if (bodyweight) 0.7f else 0f,
                            perHand = equipment == Equipment.DUMBBELL && !bodyweight,
                        ),
                    )
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
    }
}
