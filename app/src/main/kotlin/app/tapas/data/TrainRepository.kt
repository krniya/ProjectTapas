package app.tapas.data

import androidx.room.withTransaction
import app.tapas.core.time.TimeSource
import app.tapas.data.db.ExerciseEntity
import app.tapas.data.db.RoutineEntity
import app.tapas.data.db.RoutineItemEntity
import app.tapas.data.db.RoutineWithItems
import app.tapas.data.db.TapasDatabase
import app.tapas.data.db.WorkoutEntity
import app.tapas.data.db.WorkoutSetEntity
import app.tapas.data.db.WorkoutWithSets
import app.tapas.domain.train.Catalogue
import app.tapas.domain.train.Equipment
import app.tapas.domain.train.Exercise
import app.tapas.domain.train.Load
import app.tapas.domain.train.Measure
import app.tapas.domain.train.Muscle
import app.tapas.domain.train.Routine
import app.tapas.domain.train.RoutineItem
import app.tapas.domain.train.Workout
import app.tapas.domain.train.WorkoutPlanner
import app.tapas.domain.train.WorkoutSet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

// --- Mapping ------------------------------------------------------------------------------

private fun muscles(text: String): List<Muscle> =
    text.split(',').filter { it.isNotBlank() }.mapNotNull { name -> Muscle.entries.firstOrNull { it.name == name } }

private fun List<Muscle>.csv() = joinToString(",") { it.name }

fun ExerciseEntity.toDomain() = Exercise(
    id = id,
    key = key,
    name = name,
    equipment = runCatching { Equipment.valueOf(equipment) }.getOrDefault(Equipment.BODYWEIGHT),
    primary = muscles(primaryMuscles),
    secondary = muscles(secondaryMuscles),
    measure = runCatching { Measure.valueOf(measure) }.getOrDefault(Measure.REPS),
    bodyweightShare = bodyweightShare,
    perHand = perHand,
    archived = archived,
)

fun Exercise.toEntity() = ExerciseEntity(
    id = id, key = key, name = name, equipment = equipment.name,
    primaryMuscles = primary.csv(), secondaryMuscles = secondary.csv(), measure = measure.name,
    bodyweightShare = bodyweightShare, perHand = perHand, archived = archived,
)

internal fun dayMask(days: Set<DayOfWeek>) = days.fold(0) { m, d -> m or (1 shl (d.value - 1)) }
internal fun daysOf(mask: Int) = DayOfWeek.entries.filter { mask and (1 shl (it.value - 1)) != 0 }.toSet()
private fun load(text: String) = runCatching { Load.valueOf(text) }.getOrDefault(Load.WEIGHT)

fun RoutineWithItems.toDomain() = Routine(
    id = routine.id,
    name = routine.name,
    days = daysOf(routine.dayMask),
    items = items.sortedBy { it.position }.map {
        RoutineItem(it.exerciseId, it.sets, it.reps, it.seconds, load(it.load), it.weightKg, it.restSeconds)
    },
    sortOrder = routine.sortOrder,
)

fun WorkoutSetEntity.toDomain() = WorkoutSet(id, exerciseId, position, warmup, load(load), weightKg, reps, seconds, rir, done)

fun WorkoutSet.toEntity(workoutId: Long) = WorkoutSetEntity(id, workoutId, exerciseId, position, warmup, load.name, weightKg, reps, seconds, rir, done)

fun WorkoutWithSets.toDomain() = Workout(
    id = workout.id,
    routineId = workout.routineId,
    name = workout.name,
    date = LocalDate.ofEpochDay(workout.date.toLong()),
    startedAt = Instant.ofEpochMilli(workout.startedAt),
    endedAt = workout.endedAt?.let(Instant::ofEpochMilli),
    sets = sets.sortedBy { it.position }.map { it.toDomain() },
)

/** Train data (SPEC §9.2): the exercise library, routines and workouts. */
class TrainRepository(private val db: TapasDatabase, private val time: TimeSource) {
    private val dao = db.trainDao()

    val exercises: Flow<List<Exercise>> = dao.observeExercises().map { list -> list.map { it.toDomain() } }
    val routines: Flow<List<Routine>> = dao.observeRoutines().map { list -> list.map { it.toDomain() } }
    val workouts: Flow<List<Workout>> = dao.observeWorkouts().map { list -> list.map { it.toDomain() } }

    /** Adds any built-in exercise that's missing; existing rows (and their history) are left alone. */
    suspend fun ensureCatalogue() = dao.insertExercises(Catalogue.exercises.map { it.toEntity() })

    suspend fun addExercise(exercise: Exercise): Long = dao.insertExercise(exercise.copy(id = 0, key = null).toEntity())

    suspend fun setArchived(exercise: Exercise, archived: Boolean) = dao.updateExercise(exercise.copy(archived = archived).toEntity())

    /** Saves a routine and its items; returns its id. */
    suspend fun saveRoutine(routine: Routine): Long = db.withTransaction {
        val entity = RoutineEntity(routine.id, routine.name.trim(), dayMask(routine.days), routine.sortOrder)
        val id = if (routine.id == 0L) {
            dao.insertRoutine(entity.copy(sortOrder = dao.nextRoutineOrder()))
        } else {
            dao.updateRoutine(entity)
            routine.id
        }
        dao.clearRoutineItems(id)
        dao.insertRoutineItems(
            routine.items.mapIndexed { i, it ->
                RoutineItemEntity(0, id, it.exerciseId, i, it.sets, it.reps, it.seconds, it.load.name, it.weightKg, it.restSeconds)
            },
        )
        id
    }

    suspend fun deleteRoutine(id: Long) = dao.deleteRoutine(id)

    /** Creates the routines of a starter program, using the built-in exercises. */
    suspend fun installStarter(program: List<Catalogue.StarterRoutine>) {
        ensureCatalogue()
        val ids = dao.exercises().filter { it.key != null }.associate { it.key!! to it.id }
        for (r in program) {
            saveRoutine(
                Routine(
                    id = 0,
                    name = r.name,
                    days = r.days,
                    items = r.items.mapNotNull { item ->
                        ids[item.key]?.let { RoutineItem(it, item.sets, item.reps, item.seconds, item.load, item.weightKg, item.rest) }
                    },
                ),
            )
        }
    }

    /** Starts a session, from a routine or empty, and returns its id. */
    suspend fun startWorkout(routine: Routine?, name: String, date: LocalDate, history: List<Workout>, exercises: Map<Long, Exercise>): Long =
        db.withTransaction {
            val id = dao.insertWorkout(WorkoutEntity(0, routine?.id, name, date.toEpochDay().toInt(), time.now().toEpochMilli(), null))
            routine?.let { r -> dao.insertSets(WorkoutPlanner.sets(r, history, exercises).map { it.toEntity(id) }) }
            id
        }

    suspend fun updateSet(workoutId: Long, set: WorkoutSet) = dao.updateSet(set.toEntity(workoutId))

    suspend fun addSet(workoutId: Long, set: WorkoutSet): Long = dao.insertSet(set.copy(id = 0).toEntity(workoutId))

    suspend fun deleteSet(id: Long) = dao.deleteSet(id)

    /** Ends a session. Sets that were never ticked are dropped; an empty session is deleted. */
    suspend fun finishWorkout(workout: Workout) = db.withTransaction {
        dao.dropUnfinishedSets(workout.id)
        if (workout.sets.none { it.done }) dao.deleteWorkout(workout.id) else dao.finishWorkout(workout.id, time.now().toEpochMilli())
    }

    suspend fun deleteWorkout(id: Long) = dao.deleteWorkout(id)
}
