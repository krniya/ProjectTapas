package app.tapas.domain.train

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.max

/** A best value and the day it happened. */
data class Best(val value: Double, val date: LocalDate, val set: WorkoutSet? = null)

data class ExerciseRecords(
    /** Most reps in one working set at bodyweight or with weight added. */
    val mostReps: Best? = null,
    /** Longest hold, in seconds. */
    val longestHold: Best? = null,
    /** Heaviest weight used: lifted for weights, added for bodyweight work. */
    val heaviest: Best? = null,
    /** Best estimated one-rep max, in kg moved. */
    val bestE1rm: Best? = null,
    /** Most volume in one session, in kg. */
    val mostVolume: Best? = null,
    /** Most reps in one session. */
    val mostSessionReps: Best? = null,
)

enum class PlanState { DONE, MISSED, TODAY, PLANNED, REST }

data class PlanDay(val date: LocalDate, val routine: Routine?, val workout: Workout?, val state: PlanState)

/**
 * Training calculations (SPEC §9.2). Pure functions over workouts, so they're easy to test.
 * Bodyweight work counts the share of bodyweight it moves; weights entered per hand count
 * both hands in volume but not in a one-rep max.
 */
object TrainStats {

    /** Weight moved by one rep, per hand for dumbbells. */
    fun effectiveKg(set: WorkoutSet, exercise: Exercise, bodyweightKg: Double): Double {
        val body = bodyweightKg * exercise.bodyweightShare
        return when (set.load) {
            Load.WEIGHT -> set.weightKg
            Load.BODYWEIGHT -> body
            Load.ADDED -> body + set.weightKg
            Load.ASSISTED -> max(0.0, body - set.weightKg)
        }
    }

    fun volumeKg(set: WorkoutSet, exercise: Exercise, bodyweightKg: Double): Double {
        if (exercise.measure == Measure.TIME) return 0.0
        val hands = if (exercise.perHand && set.load == Load.WEIGHT) 2 else 1
        return effectiveKg(set, exercise, bodyweightKg) * (set.reps ?: 0) * hands
    }

    /** Epley estimate, trusted only up to 12 reps. Null for holds and empty sets. */
    fun e1rm(set: WorkoutSet, exercise: Exercise, bodyweightKg: Double): Double? {
        val reps = set.reps ?: return null
        if (exercise.measure == Measure.TIME || reps !in 1..12) return null
        val kg = effectiveKg(set, exercise, bodyweightKg)
        if (kg <= 0.0) return null
        return if (reps == 1) kg else kg * (1 + reps / 30.0)
    }

    /** Sets that count: ticked and not warm-ups. */
    fun working(workout: Workout): List<WorkoutSet> = workout.sets.filter { it.done && !it.warmup }

    fun records(exercise: Exercise, workouts: List<Workout>, bodyweightKg: Double): ExerciseRecords {
        var mostReps: Best? = null
        var hold: Best? = null
        var heavy: Best? = null
        var e1: Best? = null
        var volume: Best? = null
        var sessionReps: Best? = null
        fun better(current: Best?, value: Double) = value > 0 && (current == null || value > current.value)
        for (w in workouts.sortedBy { it.startedAt }) {
            val sets = working(w).filter { it.exerciseId == exercise.id }
            if (sets.isEmpty()) continue
            for (s in sets) {
                val reps = (s.reps ?: 0).toDouble()
                if (s.load != Load.ASSISTED && better(mostReps, reps)) mostReps = Best(reps, w.date, s)
                s.seconds?.let { if (better(hold, it.toDouble())) hold = Best(it.toDouble(), w.date, s) }
                if ((s.load == Load.WEIGHT || s.load == Load.ADDED) && better(heavy, s.weightKg)) heavy = Best(s.weightKg, w.date, s)
                e1rm(s, exercise, bodyweightKg)?.let { if (better(e1, it)) e1 = Best(it, w.date, s) }
            }
            val v = sets.sumOf { volumeKg(it, exercise, bodyweightKg) }
            if (better(volume, v)) volume = Best(v, w.date)
            val r = sets.sumOf { it.reps ?: 0 }.toDouble()
            if (better(sessionReps, r)) sessionReps = Best(r, w.date)
        }
        return ExerciseRecords(mostReps, hold, heavy, e1, volume, sessionReps)
    }

    /**
     * Whether [set] beats everything before [workout] on this exercise: a higher estimated
     * one-rep max, more reps without help, or a longer hold.
     */
    fun isRecord(set: WorkoutSet, exercise: Exercise, workout: Workout, history: List<Workout>, bodyweightKg: Double): Boolean {
        if (!set.done || set.warmup) return false
        val before = history.filter { it.id != workout.id && it.startedAt < workout.startedAt }
        if (before.none { w -> working(w).any { it.exerciseId == exercise.id } }) return false
        val prior = records(exercise, before, bodyweightKg)
        return when {
            exercise.measure == Measure.TIME -> (set.seconds ?: 0) > (prior.longestHold?.value ?: 0.0)
            else -> {
                val e1 = e1rm(set, exercise, bodyweightKg)
                val reps = (set.reps ?: 0).toDouble()
                (e1 != null && e1 > (prior.bestE1rm?.value ?: 0.0) + 1e-9) ||
                    (set.load != Load.ASSISTED && set.load != Load.WEIGHT && reps > (prior.mostReps?.value ?: 0.0))
            }
        }
    }

    /** The working sets from the latest other workout that had this exercise: "last time". */
    fun lastTime(exerciseId: Long, workouts: List<Workout>, excluding: Long? = null): List<WorkoutSet> =
        workouts.filter { it.id != excluding }
            .sortedByDescending { it.startedAt }
            .firstNotNullOfOrNull { w -> working(w).filter { it.exerciseId == exerciseId }.sortedBy { it.position }.takeIf { it.isNotEmpty() } }
            .orEmpty()

    /** Working sets per muscle between [from] and [to]: 1 for a main muscle, ½ for a helper. */
    fun setsPerMuscle(workouts: List<Workout>, exercises: Map<Long, Exercise>, from: LocalDate, to: LocalDate): Map<Muscle, Double> {
        val out = HashMap<Muscle, Double>()
        for (w in workouts) {
            if (w.date.isBefore(from) || w.date.isAfter(to)) continue
            for (s in working(w)) {
                val e = exercises[s.exerciseId] ?: continue
                e.primary.forEach { out[it] = (out[it] ?: 0.0) + 1.0 }
                e.secondary.forEach { out[it] = (out[it] ?: 0.0) + 0.5 }
            }
        }
        return out
    }

    /**
     * One point per workout for the progress chart: reps for bodyweight work, seconds for
     * holds, otherwise the best estimated one-rep max.
     */
    fun progress(exercise: Exercise, workouts: List<Workout>, bodyweightKg: Double): List<Pair<LocalDate, Double>> =
        workouts.sortedBy { it.startedAt }.mapNotNull { w ->
            val sets = working(w).filter { it.exerciseId == exercise.id }
            if (sets.isEmpty()) return@mapNotNull null
            val value = when {
                exercise.measure == Measure.TIME -> sets.maxOf { (it.seconds ?: 0).toDouble() }
                exercise.usesBodyweight -> sets.filter { it.load != Load.ASSISTED }.maxOfOrNull { (it.reps ?: 0).toDouble() } ?: return@mapNotNull null
                else -> sets.mapNotNull { e1rm(it, exercise, bodyweightKg) }.maxOrNull() ?: return@mapNotNull null
            }
            w.date to value
        }

    /** The week of [today]: which routine each day holds and whether it happened. */
    fun week(routines: List<Routine>, workouts: List<Workout>, today: LocalDate, weekStart: DayOfWeek): List<PlanDay> {
        val start = today.with(TemporalAdjusters.previousOrSame(weekStart))
        return (0L until 7L).map { i ->
            val date = start.plusDays(i)
            val planned = routines.firstOrNull { date.dayOfWeek in it.days }
            val done = workouts.firstOrNull { it.date == date && !it.active }
            val state = when {
                done != null -> PlanState.DONE
                date == today -> if (planned != null) PlanState.TODAY else PlanState.REST
                planned == null -> PlanState.REST
                date.isBefore(today) -> PlanState.MISSED
                else -> PlanState.PLANNED
            }
            PlanDay(date, done?.routineId?.let { id -> routines.firstOrNull { it.id == id } } ?: planned, done, state)
        }
    }

    /** What to offer on the Train tab: today's routine if not done yet, else the next planned one. */
    fun nextRoutine(routines: List<Routine>, workouts: List<Workout>, today: LocalDate): Routine? {
        if (routines.isEmpty()) return null
        val doneToday = workouts.filter { it.date == today && !it.active }.mapNotNull { it.routineId }.toSet()
        for (offset in 0L..6L) {
            val date = today.plusDays(offset)
            routines.firstOrNull { date.dayOfWeek in it.days && !(offset == 0L && it.id in doneToday) }?.let { return it }
        }
        return routines.firstOrNull { it.id !in doneToday } ?: routines.first()
    }

    /**
     * The step being worked on: the one after the furthest step met (steps.size when the path
     * is complete). Earlier steps count as passed, since someone doing full pull-ups is past
     * negatives whether or not they logged them.
     */
    fun skillStep(path: Catalogue.SkillPath, workouts: List<Workout>, idsByKey: Map<String, Long>): Int {
        val sets = workouts.flatMap { w -> working(w).map { w.id to it } }
        return path.steps.indexOfLast { step -> met(step, sets, idsByKey) } + 1
    }

    private fun met(step: Catalogue.SkillStep, sets: List<Pair<Long, WorkoutSet>>, idsByKey: Map<String, Long>): Boolean {
        val id = idsByKey[step.key] ?: return false
        val good = sets.filter { (_, s) ->
            s.exerciseId == id && s.load != Load.ASSISTED &&
                (step.reps == null || (s.reps ?: 0) >= step.reps) &&
                (step.seconds == null || (s.seconds ?: 0) >= step.seconds) &&
                (step.addedKg <= 0.0 || (s.load == Load.ADDED && s.weightKg >= step.addedKg))
        }
        // The sets must come from one session.
        return good.groupBy { it.first }.values.any { it.size >= step.sets }
    }
}
