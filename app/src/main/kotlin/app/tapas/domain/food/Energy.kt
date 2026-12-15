package app.tapas.domain.food

import app.tapas.domain.train.Workout
import java.time.Duration
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * What one day takes: energy at rest (BMR), everyday movement, and the workouts logged that day.
 * Workouts come from Train, never from the activity question, so nothing is counted twice.
 */
data class DayEnergy(val resting: Int, val everyday: Int, val workouts: Int, val eaten: Int) {
    val used: Int get() = resting + everyday + workouts

    /** Positive when less was eaten than used. */
    val deficit: Int get() = used - eaten
}

object Energy {
    /**
     * Strength and calisthenics sessions, rests included, run at about 5 times resting energy
     * (Compendium of Physical Activities, between its 3.5 and 6 for resistance training). One of
     * those five is the rest the day already counts.
     */
    private const val NET_MET = 4.0
    private const val MIN_PER_SET_LOW = 1.5
    private const val MIN_PER_SET_HIGH = 4.0
    private const val WINDOW = 28L

    /**
     * Extra energy a finished workout used. The clock is trusted only within what its finished sets
     * could take, so a session left open overnight, or logged afterwards, still counts sensibly.
     */
    fun workoutKcal(workout: Workout, kg: Double): Double {
        val end = workout.endedAt ?: return 0.0
        val sets = workout.sets.count { it.done }
        if (sets == 0) return 0.0
        val clock = Duration.between(workout.startedAt, end).seconds / 60.0
        val minutes = clock.coerceIn(sets * MIN_PER_SET_LOW, sets * MIN_PER_SET_HIGH)
        return NET_MET * kg * minutes / 60
    }

    fun byDay(workouts: List<Workout>, kg: Double): Map<LocalDate, Double> =
        workouts.groupBy { it.date }.mapValues { (_, list) -> list.sumOf { workoutKcal(it, kg) } }.filterValues { it > 0 }

    /**
     * Average workout energy a day over the last four weeks, for the plan. Today is left out so the
     * target doesn't move mid-day, and someone who just started is averaged over at least a week.
     */
    fun average(byDay: Map<LocalDate, Double>, today: LocalDate): Double {
        val first = byDay.keys.filter { it < today }.minOrNull() ?: return 0.0
        val days = ChronoUnit.DAYS.between(first, today).coerceIn(7, WINDOW)
        return byDay.filterKeys { it < today && it >= today.minusDays(WINDOW) }.values.sum() / days
    }

    fun day(plan: FoodPlan, workoutKcal: Double, eaten: Double): DayEnergy =
        DayEnergy(plan.resting, plan.everyday, Math.round(workoutKcal).toInt(), Math.round(eaten).toInt())
}
