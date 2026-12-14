package app.tapas.ui.train

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.tapas.R
import app.tapas.data.SettingsRepository
import app.tapas.data.TrainRepository
import app.tapas.domain.train.Catalogue
import app.tapas.domain.train.Exercise
import app.tapas.domain.train.Load
import app.tapas.domain.train.Measure
import app.tapas.domain.train.Routine
import app.tapas.domain.train.RoutineItem
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.tapasViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

// --- Routines list ------------------------------------------------------------------------

class RoutinesViewModel(private val repo: TrainRepository, settings: SettingsRepository, today: Flow<LocalDate>) : ViewModel() {
    val data: StateFlow<TrainData?> = trainData(repo, settings, today).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun installStarter() = viewModelScope.launch { repo.installStarter(Catalogue.homeCalisthenics) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoutinesRoute(onBack: () -> Unit, onEdit: (Long) -> Unit) {
    val vm = tapasViewModel { RoutinesViewModel(it.train, it.settings, it.dayTicker.today) }
    val data by vm.data.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    Scaffold(
        containerColor = scheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.train_routines), style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(TapasIcons.Back, contentDescription = stringResource(R.string.back)) } },
                actions = { TextButton(onClick = { onEdit(0) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.routines_new)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = scheme.background),
            )
        },
    ) { padding ->
        val d = data ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (d.routines.isEmpty()) {
                Text(stringResource(R.string.routine_none), Modifier.padding(12.dp), color = scheme.onSurfaceVariant)
                Button(onClick = vm::installStarter, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.train_use_starter)) }
            }
            d.routines.forEach { r ->
                CardColumn(onClick = { onEdit(r.id) }) {
                    Text(r.name, style = MaterialTheme.typography.titleLarge)
                    Text(daysLabel(r.days), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    Text(r.items.mapNotNull { d.byId[it.exerciseId]?.name }.joinToString(", "), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun daysLabel(days: Set<DayOfWeek>): String {
    if (days.isEmpty()) return stringResource(R.string.routine_any_day)
    return days.sorted().joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
}

// --- Routine editor -----------------------------------------------------------------------

data class RoutineDraft(val loaded: Boolean = false, val routine: Routine = Routine(0, "", emptySet(), emptyList()))

class RoutineEditorViewModel(
    private val routineId: Long,
    private val repo: TrainRepository,
    settings: SettingsRepository,
    today: Flow<LocalDate>,
) : ViewModel() {
    val data: StateFlow<TrainData?> = trainData(repo, settings, today).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    private val _draft = MutableStateFlow(RoutineDraft(loaded = routineId == 0L))
    val draft: StateFlow<RoutineDraft> = _draft.asStateFlow()

    init {
        if (routineId != 0L) {
            viewModelScope.launch {
                val r = repo.routines.first().firstOrNull { it.id == routineId }
                _draft.value = RoutineDraft(true, r ?: Routine(0, "", emptySet(), emptyList()))
            }
        }
    }

    private fun edit(block: (Routine) -> Routine) = _draft.update { it.copy(routine = block(it.routine)) }
    fun setName(name: String) = edit { it.copy(name = name.take(40)) }
    fun toggleDay(day: DayOfWeek) = edit { it.copy(days = if (day in it.days) it.days - day else it.days + day) }
    fun setItem(index: Int, item: RoutineItem) = edit { it.copy(items = it.items.toMutableList().also { l -> l[index] = item }) }
    fun removeItem(index: Int) = edit { it.copy(items = it.items.filterIndexed { i, _ -> i != index }) }
    fun move(index: Int, by: Int) = edit {
        val to = index + by
        if (to !in it.items.indices) it else it.copy(items = it.items.toMutableList().also { l -> l.add(to, l.removeAt(index)) })
    }

    fun add(exercise: Exercise) = edit {
        val item = RoutineItem(
            exerciseId = exercise.id,
            sets = 3,
            reps = if (exercise.measure == Measure.REPS) 10 else null,
            seconds = if (exercise.measure == Measure.TIME) 30 else null,
            load = exercise.defaultLoad,
            restSeconds = 90,
        )
        it.copy(items = it.items + item)
    }

    fun save(onDone: () -> Unit) = viewModelScope.launch {
        repo.saveRoutine(_draft.value.routine)
        onDone()
    }

    fun delete(onDone: () -> Unit) = viewModelScope.launch {
        if (routineId != 0L) repo.deleteRoutine(routineId)
        onDone()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun RoutineEditorRoute(routineId: Long, onDone: () -> Unit) {
    val vm = tapasViewModel(key = "routine-$routineId") { RoutineEditorViewModel(routineId, it.train, it.settings, it.dayTicker.today) }
    val data by vm.data.collectAsStateWithLifecycle()
    val draft by vm.draft.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    val routine = draft.routine
    Scaffold(
        containerColor = scheme.background,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = onDone) { Icon(TapasIcons.Back, contentDescription = stringResource(R.string.back)) } },
                actions = {
                    TextButton(onClick = { vm.save(onDone) }, enabled = routine.name.isNotBlank(), modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.save))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = scheme.background),
            )
        },
    ) { padding ->
        val d = data ?: return@Scaffold
        if (!draft.loaded) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            OutlinedTextField(
                value = routine.name,
                onValueChange = vm::setName,
                label = { Text(stringResource(R.string.routine_name)) },
                singleLine = true,
                isError = routine.name.isBlank(),
                supportingText = { if (routine.name.isBlank()) Text(stringResource(R.string.routine_needs_name)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Text(stringResource(R.string.routine_days), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                DayOfWeek.entries.forEach { day ->
                    FilterChip(
                        selected = day in routine.days,
                        onClick = { vm.toggleDay(day) },
                        label = { Text(day.getDisplayName(TextStyle.SHORT, Locale.getDefault())) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
            routine.items.forEachIndexed { i, item ->
                val e = d.byId[item.exerciseId]
                RoutineItemCard(
                    item = item,
                    exercise = e,
                    first = i == 0,
                    last = i == routine.items.lastIndex,
                    onChange = { vm.setItem(i, it) },
                    onUp = { vm.move(i, -1) },
                    onDown = { vm.move(i, 1) },
                    onRemove = { vm.removeItem(i) },
                )
            }
            OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.workout_add_exercise)) }
            if (routineId != 0L) {
                TextButton(onClick = { deleting = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.delete), color = scheme.error) }
            }
        }
        if (picking) ExercisePickerSheet(d.exercises, d.train.equipment, onPick = vm::add, onDismiss = { picking = false })
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            text = { Text(stringResource(R.string.routine_delete_body)) },
            confirmButton = { TextButton(onClick = { deleting = false; vm.delete(onDone) }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun RoutineItemCard(
    item: RoutineItem,
    exercise: Exercise?,
    first: Boolean,
    last: Boolean,
    onChange: (RoutineItem) -> Unit,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onRemove: () -> Unit,
) {
    val name = exercise?.name.orEmpty()
    val timed = exercise?.measure == Measure.TIME
    CardColumn {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            IconButton(onClick = onUp, enabled = !first) { Icon(TapasIcons.Up, contentDescription = stringResource(R.string.routine_move_up, name)) }
            IconButton(onClick = onDown, enabled = !last) { Icon(TapasIcons.Down, contentDescription = stringResource(R.string.routine_move_down, name)) }
            IconButton(onClick = onRemove) { Icon(TapasIcons.Minus, contentDescription = stringResource(R.string.routine_remove, name)) }
        }
        if (exercise?.usesBodyweight == true && !timed) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Load.BODYWEIGHT to R.string.workout_load_bodyweight, Load.ADDED to R.string.workout_load_added, Load.ASSISTED to R.string.workout_load_assisted).forEach { (l, label) ->
                    FilterChip(selected = item.load == l, onClick = { onChange(item.copy(load = l)) }, label = { Text(stringResource(label)) }, modifier = Modifier.heightIn(min = 48.dp))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(stringResource(R.string.routine_sets), item.sets.toString(), Modifier.weight(1f)) { onChange(item.copy(sets = it.toIntOrNull()?.coerceIn(1, 20) ?: item.sets)) }
            if (timed) {
                Field(stringResource(R.string.routine_secs), item.seconds?.toString().orEmpty(), Modifier.weight(1f)) { onChange(item.copy(seconds = it.toIntOrNull())) }
            } else {
                Field(stringResource(R.string.routine_reps), item.reps?.toString().orEmpty(), Modifier.weight(1f)) { onChange(item.copy(reps = it.toIntOrNull())) }
            }
            if (item.load != Load.BODYWEIGHT) {
                Field(stringResource(R.string.routine_weight), if (item.weightKg > 0) kg(item.weightKg) else "", Modifier.weight(1f), decimal = true) {
                    onChange(item.copy(weightKg = it.toDoubleOrNull() ?: 0.0))
                }
            }
            Field(stringResource(R.string.routine_rest), item.restSeconds.toString(), Modifier.weight(1f)) { onChange(item.copy(restSeconds = it.toIntOrNull()?.coerceIn(0, 600) ?: item.restSeconds)) }
        }
    }
}

@Composable
private fun Field(label: String, value: String, modifier: Modifier, decimal: Boolean = false, onValue: (String) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        NumberCell(value, onValue, label, Modifier.width(80.dp).fillMaxWidth(), decimal = decimal)
    }
}
