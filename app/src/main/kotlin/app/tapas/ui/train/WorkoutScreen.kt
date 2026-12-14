package app.tapas.ui.train

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapas.R
import app.tapas.domain.train.Load
import app.tapas.domain.train.Measure
import app.tapas.domain.train.WorkoutSet
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.tapasViewModel
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import kotlinx.coroutines.delay

data class WorkoutActions(
    val onMinimise: () -> Unit = {},
    val onFinish: () -> Unit = {},
    val onDiscard: () -> Unit = {},
    val onWeight: (WorkoutSet, String) -> Unit = { _, _ -> },
    val onReps: (WorkoutSet, String) -> Unit = { _, _ -> },
    val onSeconds: (WorkoutSet, String) -> Unit = { _, _ -> },
    val onRir: (WorkoutSet, String) -> Unit = { _, _ -> },
    val onToggle: (WorkoutSet, ExerciseBlock) -> Unit = { _, _ -> },
    val onLoad: (ExerciseBlock, Load) -> Unit = { _, _ -> },
    val onAddSet: (ExerciseBlock) -> Unit = {},
    val onRemoveSet: (ExerciseBlock) -> Unit = {},
    val onAddExercise: () -> Unit = {},
    val onRestAdjust: (Int) -> Unit = {},
    val onRestEnd: () -> Unit = {},
)

@Composable
fun WorkoutRoute(workoutId: Long, onClose: () -> Unit) {
    val vm = tapasViewModel(key = "workout-$workoutId") { WorkoutViewModel(workoutId, it.train, it.settings, it.dayTicker.today, it.time) }
    val state by vm.state.collectAsStateWithLifecycle()
    val rest by vm.rest.collectAsStateWithLifecycle()
    var picking by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.missing) { if (state.missing) onClose() }
    WorkoutScreen(
        state = state,
        rest = rest,
        now = vm::now,
        actions = WorkoutActions(
            onMinimise = onClose,
            onFinish = { vm.finish(onClose) },
            onDiscard = { vm.discard(onClose) },
            onWeight = vm::setWeight,
            onReps = vm::setReps,
            onSeconds = vm::setSeconds,
            onRir = vm::setRir,
            onToggle = vm::toggle,
            onLoad = vm::setLoad,
            onAddSet = vm::addSet,
            onRemoveSet = vm::removeLastSet,
            onAddExercise = { picking = true },
            onRestAdjust = { vm.adjustRest(it) },
            onRestEnd = vm::endRest,
        ),
    )
    if (picking) {
        ExercisePickerSheet(state.exercises, state.equipment, onPick = vm::addExercise, onDismiss = { picking = false })
    }
}

private fun clock(seconds: Long): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
fun WorkoutScreen(state: WorkoutUiState, rest: RestTimer?, now: () -> Long, actions: WorkoutActions) {
    val workout = state.workout ?: return
    var confirmFinish by rememberSaveable { mutableStateOf(false) }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    var tick by androidx.compose.runtime.remember { mutableLongStateOf(now()) }
    LaunchedEffect(Unit) {
        while (true) {
            tick = now()
            delay(1_000)
        }
    }
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxSize().background(scheme.background)) {
        LazyColumn(
            Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 140.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    IconButton(onClick = actions.onMinimise) { Icon(TapasIcons.Back, contentDescription = stringResource(R.string.workout_minimise)) }
                    Column(Modifier.weight(1f)) {
                        Text(workout.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                        val elapsed = clock(((tick - workout.startedAt.toEpochMilli()) / 1000).coerceAtLeast(0))
                        // Weight moved means little for bodyweight work, so it's shown only once something is lifted.
                        val lifted = workout.sets.any { it.done && it.load == Load.WEIGHT }
                        val sofar = if (lifted) stringResource(R.string.workout_volume, kg(state.volumeKg.toInt().toDouble()))
                        else pluralStringResource(R.plurals.workout_reps_so_far, state.reps, state.reps)
                        Text(stringResource(R.string.workout_elapsed, elapsed, sofar), style = MaterialTheme.typography.bodySmall.tabular, color = scheme.onSurfaceVariant)
                    }
                    Button(
                        onClick = { if (workout.sets.none { it.done }) confirmFinish = true else actions.onFinish() },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = scheme.onBackground, contentColor = scheme.background),
                    ) { Text(stringResource(R.string.workout_finish)) }
                }
            }
            if (state.blocks.isEmpty()) {
                item { Text(stringResource(R.string.workout_empty), Modifier.padding(12.dp), color = scheme.onSurfaceVariant) }
            }
            items(state.blocks, key = { it.exercise.id }) { block -> ExerciseCard(block, actions) }
            item {
                OutlinedButton(onClick = actions.onAddExercise, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                    Icon(TapasIcons.Plus, contentDescription = null, Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.workout_add_exercise))
                }
            }
            item {
                Text(stringResource(R.string.workout_rir_hint), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            item {
                TextButton(onClick = { confirmDiscard = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.workout_discard), color = scheme.error)
                }
            }
        }
        rest?.let { r ->
            RestBar(r, tick, actions, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(12.dp))
        }
    }
    if (confirmFinish) {
        AlertDialog(
            onDismissRequest = { confirmFinish = false },
            text = { Text(stringResource(R.string.workout_finish_empty)) },
            confirmButton = { TextButton(onClick = { confirmFinish = false; actions.onFinish() }) { Text(stringResource(R.string.workout_finish)) } },
            dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text(stringResource(R.string.workout_discard)) },
            text = { Text(stringResource(R.string.workout_discard_body)) },
            confirmButton = { TextButton(onClick = { confirmDiscard = false; actions.onDiscard() }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { confirmDiscard = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

private val SetCol = 34.dp
private val KgCol = 64.dp
private val RepsCol = 56.dp
private val RirCol = 46.dp
private val CheckCol = 48.dp

@Composable
private fun ExerciseCard(block: ExerciseBlock, actions: WorkoutActions) {
    val scheme = MaterialTheme.colorScheme
    val colors = TapasTheme.colors
    val e = block.exercise
    val timed = e.measure == Measure.TIME
    val load = block.sets.firstOrNull { !it.done }?.load ?: block.sets.firstOrNull()?.load ?: e.defaultLoad
    val showKg = load != Load.BODYWEIGHT
    CardColumn {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(e.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
                Text(muscleList(e), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            if (block.records.isNotEmpty()) {
                Text(
                    stringResource(R.string.workout_new_record),
                    Modifier.clip(RoundedCornerShape(10.dp)).background(colors.guru.copy(alpha = 0.35f)).padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium,
                )
            }
        }
        if (e.usesBodyweight && !timed) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(Load.BODYWEIGHT to R.string.workout_load_bodyweight, Load.ADDED to R.string.workout_load_added, Load.ASSISTED to R.string.workout_load_assisted)
                    .forEach { (l, label) ->
                        FilterChip(selected = load == l, onClick = { actions.onLoad(block, l) }, label = { Text(stringResource(label)) }, modifier = Modifier.heightIn(min = 48.dp))
                    }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Header(stringResource(R.string.workout_col_set), Modifier.width(SetCol))
            Header(stringResource(R.string.workout_col_last), Modifier.weight(1f))
            if (showKg) {
                Header(
                    stringResource(
                        when (load) {
                            Load.ADDED -> R.string.workout_col_added
                            Load.ASSISTED -> R.string.workout_col_assist
                            else -> R.string.workout_col_kg
                        },
                    ),
                    Modifier.width(KgCol),
                )
            }
            Header(stringResource(if (timed) R.string.workout_col_secs else R.string.workout_col_reps), Modifier.width(RepsCol))
            Header(stringResource(R.string.workout_col_rir), Modifier.width(RirCol))
            Spacer(Modifier.width(CheckCol))
        }
        var number = 0
        block.sets.forEachIndexed { i, set ->
            val label = if (set.warmup) stringResource(R.string.workout_warmup) else (++number).toString()
            SetRow(set, label, block.last.getOrNull(i), block, showKg, timed, actions)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { actions.onAddSet(block) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.workout_add_set)) }
            if (block.sets.size > 1) {
                TextButton(onClick = { actions.onRemoveSet(block) }, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.workout_remove_set), color = scheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun Header(text: String, modifier: Modifier) {
    Text(text, modifier, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
}

@Composable
private fun lastLabel(set: WorkoutSet?, timed: Boolean): String {
    if (set == null) return "–"
    val amount = if (timed) "${set.seconds ?: 0} s" else "${set.reps ?: 0}"
    return when (set.load) {
        Load.BODYWEIGHT -> if (timed) amount else "BW × $amount"
        Load.WEIGHT -> "${kg(set.weightKg)} × $amount"
        Load.ADDED -> "+${kg(set.weightKg)} × $amount"
        Load.ASSISTED -> "−${kg(set.weightKg)} × $amount"
    }
}

@Composable
private fun SetRow(set: WorkoutSet, label: String, last: WorkoutSet?, block: ExerciseBlock, showKg: Boolean, timed: Boolean, actions: WorkoutActions) {
    val scheme = MaterialTheme.colorScheme
    val colors = TapasTheme.colors
    val name = block.exercise.name
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (set.done) colors.beadTrack.copy(alpha = 0.5f) else scheme.surface.copy(alpha = 0f))
            .heightIn(min = 52.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.width(SetCol), style = MaterialTheme.typography.titleSmall, color = if (set.warmup) colors.rest else scheme.onSurface)
        Text(lastLabel(last, timed), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall.tabular, color = scheme.onSurfaceVariant, maxLines = 1)
        if (showKg) {
            NumberCell(kg(set.weightKg).takeIf { set.weightKg > 0 }.orEmpty(), { actions.onWeight(set, it) }, "$name, set $label, kg", Modifier.width(KgCol), decimal = true, done = set.done)
        }
        if (timed) {
            NumberCell(set.seconds?.toString().orEmpty(), { actions.onSeconds(set, it) }, "$name, set $label, seconds", Modifier.width(RepsCol), done = set.done)
        } else {
            NumberCell(set.reps?.toString().orEmpty(), { actions.onReps(set, it) }, "$name, set $label, reps", Modifier.width(RepsCol), done = set.done)
        }
        NumberCell(set.rir?.toString().orEmpty(), { actions.onRir(set, it) }, "$name, set $label, reps in reserve", Modifier.width(RirCol), done = set.done)
        val doneLabel = if (set.done) stringResource(R.string.workout_set_done, label) else stringResource(R.string.workout_mark_done, label)
        IconButton(
            onClick = { actions.onToggle(set, block) },
            modifier = Modifier.size(CheckCol).semantics { contentDescription = "$name, $doneLabel" },
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(if (set.done) colors.heat[4] else scheme.surface)
                    .border(2.dp, if (set.done) colors.heat[4] else colors.heat[1], CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                if (set.done) Icon(TapasIcons.Check, contentDescription = null, tint = scheme.surface, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun RestBar(rest: RestTimer, now: Long, actions: WorkoutActions, modifier: Modifier) {
    val left = ((rest.endsAt - now) / 1000).coerceAtLeast(0)
    val context = LocalContext.current
    LaunchedEffect(left == 0L) {
        if (left == 0L) {
            buzz(context)
            actions.onRestEnd()
        }
    }
    val colors = TapasTheme.colors
    val time = clock(left)
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(colors.guru)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val label = stringResource(R.string.workout_rest_left, time)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = label }, verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.workout_rest), style = MaterialTheme.typography.labelLarge, color = colors.onGuru)
                Spacer(Modifier.width(8.dp))
                Text(time, style = MaterialTheme.typography.headlineSmall.tabular, color = colors.onGuru)
            }
            RestButton(stringResource(R.string.workout_rest_less)) { actions.onRestAdjust(-15) }
            RestButton(stringResource(R.string.workout_rest_more)) { actions.onRestAdjust(15) }
            TextButton(onClick = actions.onRestEnd, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(stringResource(R.string.workout_rest_skip), color = colors.onGuru)
            }
        }
        LinearProgressIndicator(
            progress = { 1f - left.toFloat() / rest.total.coerceAtLeast(1) },
            modifier = Modifier.fillMaxWidth().height(6.dp).clip(CircleShape),
            color = colors.onGuru,
            trackColor = colors.onGuru.copy(alpha = 0.2f),
        )
    }
}

@Composable
private fun RestButton(text: String, onClick: () -> Unit) {
    val colors = TapasTheme.colors
    TextButton(onClick = onClick, modifier = Modifier.heightIn(min = 48.dp)) { Text(text, color = colors.onGuru) }
}

/** A short buzz when rest ends, so the phone can stay in a pocket. */
private fun buzz(context: Context) {
    runCatching {
        val vm = context.getSystemService(VibratorManager::class.java)
        vm?.defaultVibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 180, 120, 180), -1))
    }
}

@ThemePreviews
@Composable
private fun WorkoutPreview() = TapasTheme {
    val pull = app.tapas.domain.train.Catalogue.byKey.getValue("pull_up").copy(id = 1)
    val sets = listOf(
        WorkoutSet(1, 1, 0, warmup = true, load = Load.BODYWEIGHT, reps = 5, done = true),
        WorkoutSet(2, 1, 1, load = Load.ADDED, weightKg = 5.0, reps = 8, rir = 2, done = true),
        WorkoutSet(3, 1, 2, load = Load.ADDED, weightKg = 5.0, reps = 8),
    )
    val w = app.tapas.domain.train.Workout(1, null, "Pull A", java.time.LocalDate.of(2026, 12, 12), java.time.Instant.EPOCH, null, sets)
    WorkoutScreen(
        WorkoutUiState(loading = false, workout = w, blocks = listOf(ExerciseBlock(pull, sets, emptyList(), setOf(2L), 120)), reps = 13),
        RestTimer(84_000, 120),
        now = { 0L },
        actions = WorkoutActions(),
    )
}
