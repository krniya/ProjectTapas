package app.tapas.domain.abilities

import app.tapas.domain.train.Exercise
import app.tapas.domain.train.Muscle
import app.tapas.domain.train.TrainStats
import app.tapas.domain.train.Workout
import java.time.LocalDate

/** How a muscle or brain area is doing over the last four weeks: 0 untrained … 4 growing most. */
enum class Trend { UNTRAINED, FALLING_BEHIND, STEADY, GROWING, GROWING_MOST }

data class MuscleStatus(val sets: Double, val trend: Trend)

/** The areas on the Mind map and the abilities that feed them. */
enum class MindArea(val from: Set<Ability>) {
    FOCUS_CALM(setOf(Ability.FOCUS, Ability.CALM)),
    MOVEMENT(setOf(Ability.STRENGTH, Ability.ENDURANCE)),
    MEMORY(setOf(Ability.FOCUS)),
    BALANCE(setOf(Ability.MOBILITY)),
}

data class AreaStatus(val xp: Int, val trend: Trend, val sources: List<String>)

/**
 * The Body and Mind maps (SPEC §9.3). Both look at the last [WINDOW_DAYS] days. The Mind map
 * is a picture of where effort went, by kind of practice; it measures nothing in the brain.
 */
object BodyMind {
    const val WINDOW_DAYS = 28L

    /** Weekly working sets per muscle, bucketed: 10 or more a week is growing most. */
    fun body(workouts: List<Workout>, exercises: Map<Long, Exercise>, today: LocalDate): Map<Muscle, MuscleStatus> {
        val sets = TrainStats.setsPerMuscle(workouts.filter { !it.active }, exercises, today.minusDays(WINDOW_DAYS - 1), today)
        return Muscle.entries.associateWith { m ->
            val total = sets[m] ?: 0.0
            val weekly = total / (WINDOW_DAYS / 7.0)
            val trend = when {
                total <= 0.0 -> Trend.UNTRAINED
                weekly < 2.5 -> Trend.FALLING_BEHIND
                weekly < 5 -> Trend.STEADY
                weekly < 10 -> Trend.GROWING
                else -> Trend.GROWING_MOST
            }
            MuscleStatus(total, trend)
        }
    }

    /** XP per area: a daily practice kept all month lands at "growing most". */
    fun mind(gains: List<Gain>, today: LocalDate): Map<MindArea, AreaStatus> {
        val recent = gains.filter { !it.date.isBefore(today.minusDays(WINDOW_DAYS - 1)) && !it.date.isAfter(today) }
        return MindArea.entries.associateWith { area ->
            val mine = recent.filter { it.ability in area.from }
            val xp = mine.sumOf { it.xp }
            val trend = when {
                xp <= 0 -> Trend.UNTRAINED
                xp < 60 -> Trend.FALLING_BEHIND
                xp < 150 -> Trend.STEADY
                xp < 250 -> Trend.GROWING
                else -> Trend.GROWING_MOST
            }
            val sources = mine.groupBy { it.source }.entries.sortedByDescending { e -> e.value.sumOf { it.xp } }.map { it.key }
            AreaStatus(xp, trend, sources)
        }
    }
}
