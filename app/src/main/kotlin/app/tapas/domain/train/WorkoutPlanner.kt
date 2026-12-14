package app.tapas.domain.train

/**
 * Fills a new session from a routine (SPEC §9.2). Each set starts from what was done last
 * time. Double progression: once every planned set reached the target last time, weights go
 * up a step; for bodyweight work without weight the target gains a rep instead.
 */
object WorkoutPlanner {
    /** Positions leave room between exercises so sets can be added to any of them. */
    const val STRIDE = 100

    /** One step of weight: 1 kg a hand for dumbbells, otherwise 2.5 kg. */
    fun stepKg(exercise: Exercise): Double = if (exercise.perHand) 1.0 else 2.5

    /** Whether the last session met the routine's target on every planned set. */
    fun hitTarget(item: RoutineItem, last: List<WorkoutSet>): Boolean {
        if (last.size < item.sets) return false
        return last.take(item.sets).all { s ->
            (item.reps == null || (s.reps ?: 0) >= item.reps) && (item.seconds == null || (s.seconds ?: 0) >= item.seconds)
        }
    }

    fun sets(routine: Routine, history: List<Workout>, exercises: Map<Long, Exercise>): List<WorkoutSet> =
        routine.items.flatMapIndexed { i, item ->
            val exercise = exercises[item.exerciseId]
            val last = TrainStats.lastTime(item.exerciseId, history)
            val progress = exercise != null && hitTarget(item, last)
            (0 until item.sets).map { n ->
                val prev = last.getOrNull(n) ?: last.lastOrNull()
                val load = prev?.load ?: item.load
                var weight = prev?.weightKg ?: item.weightKg
                var reps = item.reps
                var seconds = item.seconds
                if (progress && exercise != null) {
                    when (load) {
                        Load.WEIGHT, Load.ADDED -> weight += stepKg(exercise)
                        Load.ASSISTED -> weight = (weight - stepKg(exercise)).coerceAtLeast(0.0)
                        Load.BODYWEIGHT -> {
                            reps = reps?.plus(1)
                            seconds = seconds?.plus(5)
                        }
                    }
                }
                WorkoutSet(exerciseId = item.exerciseId, position = i * STRIDE + n, load = load, weightKg = weight, reps = reps, seconds = seconds)
            }
        }

    /** A blank first set for an exercise added during a session. */
    fun firstSet(exercise: Exercise, existing: List<WorkoutSet>, history: List<Workout>): WorkoutSet {
        val position = ((existing.maxOfOrNull { it.position } ?: -STRIDE) / STRIDE + 1) * STRIDE
        val prev = TrainStats.lastTime(exercise.id, history).firstOrNull()
        return WorkoutSet(
            exerciseId = exercise.id,
            position = position,
            load = prev?.load ?: exercise.defaultLoad,
            weightKg = prev?.weightKg ?: 0.0,
            reps = if (exercise.measure == Measure.REPS) prev?.reps else null,
            seconds = if (exercise.measure == Measure.TIME) prev?.seconds ?: 30 else null,
        )
    }

    /** Another set of the same exercise, copying the one before it. */
    fun nextSet(exerciseId: Long, existing: List<WorkoutSet>): WorkoutSet? {
        val last = existing.filter { it.exerciseId == exerciseId }.maxByOrNull { it.position } ?: return null
        return last.copy(id = 0, position = last.position + 1, warmup = false, done = false, rir = null)
    }
}
