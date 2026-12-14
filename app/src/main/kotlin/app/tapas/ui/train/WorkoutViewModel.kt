package app.tapas.ui.train

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tapas.core.time.TimeSource
import app.tapas.data.SettingsRepository
import app.tapas.data.TrainRepository
import app.tapas.domain.train.Exercise
import app.tapas.domain.train.Load
import app.tapas.domain.train.Measure
import app.tapas.domain.train.TrainStats
import app.tapas.domain.train.Workout
import app.tapas.domain.train.WorkoutPlanner
import app.tapas.domain.train.WorkoutSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate

/** One exercise's block in the session. */
data class ExerciseBlock(
    val exercise: Exercise,
    val sets: List<WorkoutSet>,
    val last: List<WorkoutSet>,
    val records: Set<Long>,
    val restSeconds: Int,
)

data class WorkoutUiState(
    val loading: Boolean = true,
    val missing: Boolean = false,
    val workout: Workout? = null,
    val blocks: List<ExerciseBlock> = emptyList(),
    val exercises: List<Exercise> = emptyList(),
    val equipment: Set<app.tapas.domain.train.Equipment> = emptySet(),
    val volumeKg: Double = 0.0,
    val reps: Int = 0,
    /** Finished workouts other than this one. */
    val history: List<Workout> = emptyList(),
)

/** A running rest: it ends at [endsAt] (epoch ms) and lasted [total] seconds in all. */
data class RestTimer(val endsAt: Long, val total: Int)

class WorkoutViewModel(
    private val workoutId: Long,
    private val repo: TrainRepository,
    settings: SettingsRepository,
    today: Flow<LocalDate>,
    private val time: TimeSource,
) : ViewModel() {

    val state: StateFlow<WorkoutUiState> = trainData(repo, settings, today)
        .map { d -> build(d) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), WorkoutUiState())

    private val _rest = MutableStateFlow<RestTimer?>(null)
    val rest: StateFlow<RestTimer?> = _rest.asStateFlow()

    private fun build(d: TrainData): WorkoutUiState {
        val w = d.workouts.firstOrNull { it.id == workoutId } ?: return WorkoutUiState(loading = false, missing = true)
        val history = d.finished.filter { it.id != w.id }
        val routine = d.routines.firstOrNull { it.id == w.routineId }
        val blocks = w.exerciseOrder.mapNotNull { id ->
            val e = d.byId[id] ?: return@mapNotNull null
            val sets = w.sets.filter { it.exerciseId == id }.sortedBy { it.position }
            ExerciseBlock(
                exercise = e,
                sets = sets,
                last = TrainStats.lastTime(id, history),
                records = sets.filter { TrainStats.isRecord(it, e, w, d.finished + w, d.bodyweight) }.map { it.id }.toSet(),
                restSeconds = routine?.items?.firstOrNull { it.exerciseId == id }?.restSeconds ?: d.train.restSeconds,
            )
        }
        val working = TrainStats.working(w)
        return WorkoutUiState(
            loading = false,
            workout = w,
            blocks = blocks,
            exercises = d.exercises.filter { !it.archived },
            equipment = d.train.equipment,
            volumeKg = working.sumOf { s -> d.byId[s.exerciseId]?.let { TrainStats.volumeKg(s, it, d.bodyweight) } ?: 0.0 },
            reps = working.sumOf { it.reps ?: 0 },
            history = history,
        )
    }

    private fun update(set: WorkoutSet) = viewModelScope.launch { repo.updateSet(workoutId, set) }

    /** Applies a typed value; blank clears it. */
    fun setWeight(set: WorkoutSet, text: String) = update(set.copy(weightKg = text.toDoubleOrNull() ?: 0.0))
    fun setReps(set: WorkoutSet, text: String) = update(set.copy(reps = text.toIntOrNull()))
    fun setSeconds(set: WorkoutSet, text: String) = update(set.copy(seconds = text.toIntOrNull()))
    fun setRir(set: WorkoutSet, text: String) = update(set.copy(rir = text.toIntOrNull()?.coerceIn(0, 10)))

    /** Ticks or unticks a set. Ticking a working set starts the rest timer. */
    fun toggle(set: WorkoutSet, block: ExerciseBlock) {
        val done = !set.done
        // A ticked set with nothing typed takes the target shown, so one tap logs it.
        val filled = if (done && block.exercise.measure == Measure.REPS && set.reps == null) set.copy(reps = block.last.firstOrNull()?.reps) else set
        update(filled.copy(done = done))
        if (done && !set.warmup) startRest(block.restSeconds)
    }

    /** Switches every set not yet done to [load] (bodyweight, added or assisted). */
    fun setLoad(block: ExerciseBlock, load: Load) = viewModelScope.launch {
        block.sets.filter { !it.done }.forEach { repo.updateSet(workoutId, it.copy(load = load, weightKg = if (load == Load.BODYWEIGHT) 0.0 else it.weightKg)) }
    }

    fun addSet(block: ExerciseBlock) = viewModelScope.launch {
        WorkoutPlanner.nextSet(block.exercise.id, block.sets)?.let { repo.addSet(workoutId, it) }
    }

    fun removeLastSet(block: ExerciseBlock) = viewModelScope.launch {
        block.sets.lastOrNull()?.let { repo.deleteSet(it.id) }
    }

    /** Adds an exercise at the end, starting from last time's numbers when there are any. */
    fun addExercise(exercise: Exercise) = viewModelScope.launch {
        val s = state.value
        val w = s.workout ?: return@launch
        repo.addSet(workoutId, WorkoutPlanner.firstSet(exercise, w.sets, s.history))
    }

    fun finish(onDone: () -> Unit) = viewModelScope.launch {
        state.value.workout?.let { repo.finishWorkout(it) }
        _rest.value = null
        onDone()
    }

    fun discard(onDone: () -> Unit) = viewModelScope.launch {
        repo.deleteWorkout(workoutId)
        _rest.value = null
        onDone()
    }

    // --- Rest timer ---------------------------------------------------------------------

    fun startRest(seconds: Int) {
        _rest.value = RestTimer(time.now().toEpochMilli() + seconds * 1000L, seconds)
    }

    fun adjustRest(bySeconds: Int) = _rest.update { r ->
        r?.let {
            val ends = it.endsAt + bySeconds * 1000L
            if (ends <= time.now().toEpochMilli()) null else it.copy(endsAt = ends, total = (it.total + bySeconds).coerceAtLeast(1))
        }
    }

    fun endRest() {
        _rest.value = null
    }

    fun now(): Long = time.now().toEpochMilli()
}
