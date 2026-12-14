package app.tapas.domain.train

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** Kit an exercise needs. People pick what they have; the library shows those first. */
enum class Equipment { BODYWEIGHT, PULLUP_BAR, DUMBBELL, BARBELL, MACHINE }

/** Muscle groups, named to match the body map's regions ([slug]). */
enum class Muscle(val slug: String) {
    CHEST("chest"),
    SHOULDERS("deltoids"),
    BICEPS("biceps"),
    TRICEPS("triceps"),
    FOREARMS("forearm"),
    ABS("abs"),
    OBLIQUES("obliques"),
    QUADS("quadriceps"),
    ADDUCTORS("adductors"),
    SHINS("tibialis"),
    CALVES("calves"),
    TRAPS("trapezius"),
    UPPER_BACK("upper-back"),
    LOWER_BACK("lower-back"),
    GLUTES("gluteal"),
    HAMSTRINGS("hamstring"),
}

/** Reps (push-ups) or time held (dead hang, plank). */
enum class Measure { REPS, TIME }

/**
 * How a set was loaded.
 * - WEIGHT: the weight lifted (dumbbells per hand, barbells in total).
 * - BODYWEIGHT: bodyweight only.
 * - ADDED: bodyweight plus [WorkoutSet.weightKg] on a belt, vest or between the feet.
 * - ASSISTED: bodyweight minus [WorkoutSet.weightKg] of band or machine help.
 */
enum class Load { WEIGHT, BODYWEIGHT, ADDED, ASSISTED }

/**
 * @property key Stable id of a built-in exercise, so backups and skill paths can refer to it.
 *   Null for exercises the person added.
 * @property bodyweightShare Share of bodyweight a bodyweight exercise moves (a push-up is about
 *   0.65); 0 for weighted exercises.
 * @property perHand Weight is entered per hand (dumbbells), so volume counts both.
 */
data class Exercise(
    val id: Long,
    val key: String?,
    val name: String,
    val equipment: Equipment,
    val primary: List<Muscle>,
    val secondary: List<Muscle> = emptyList(),
    val measure: Measure = Measure.REPS,
    val bodyweightShare: Float = 0f,
    val perHand: Boolean = false,
    val archived: Boolean = false,
) {
    val usesBodyweight: Boolean get() = bodyweightShare > 0f
    val defaultLoad: Load get() = if (usesBodyweight) Load.BODYWEIGHT else Load.WEIGHT
}

data class WorkoutSet(
    val id: Long = 0,
    val exerciseId: Long,
    /** Order within the workout; exercises are grouped by their first set's position. */
    val position: Int,
    val warmup: Boolean = false,
    val load: Load,
    val weightKg: Double = 0.0,
    val reps: Int? = null,
    val seconds: Int? = null,
    /** Reps in reserve: how many more reps were left. Optional. */
    val rir: Int? = null,
    val done: Boolean = false,
)

data class Workout(
    val id: Long,
    val routineId: Long?,
    val name: String,
    val date: LocalDate,
    val startedAt: Instant,
    val endedAt: Instant?,
    val sets: List<WorkoutSet>,
) {
    val active: Boolean get() = endedAt == null

    /** Exercise ids in the order they were done. */
    val exerciseOrder: List<Long> get() = sets.sortedBy { it.position }.map { it.exerciseId }.distinct()
}

/** One exercise in a routine, with the plan for a session. */
data class RoutineItem(
    val exerciseId: Long,
    val sets: Int,
    val reps: Int? = null,
    val seconds: Int? = null,
    val load: Load,
    val weightKg: Double = 0.0,
    val restSeconds: Int = 90,
)

/** A named session (Push A) and the weekdays it's planned for. Empty [days] means any day. */
data class Routine(
    val id: Long,
    val name: String,
    val days: Set<DayOfWeek>,
    val items: List<RoutineItem>,
    val sortOrder: Int = 0,
)
