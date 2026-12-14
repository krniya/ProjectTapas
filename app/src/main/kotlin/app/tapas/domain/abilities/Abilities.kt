package app.tapas.domain.abilities

import app.tapas.domain.Habit
import app.tapas.domain.HabitLog
import app.tapas.domain.HeatKind
import app.tapas.domain.Heatmap
import app.tapas.domain.RestPeriod
import app.tapas.domain.scheduleOn
import app.tapas.domain.train.Exercise
import app.tapas.domain.train.Measure
import app.tapas.domain.train.TrainStats
import app.tapas.domain.train.Workout
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

/** The six abilities a person levels up (SPEC §9.3). */
enum class Ability { STRENGTH, ENDURANCE, MOBILITY, FOCUS, VITALITY, CALM }

/** XP earned on one day from one source. */
data class Gain(
    val date: LocalDate,
    val ability: Ability,
    val xp: Int,
    val source: String,
    val fromWorkout: Boolean = false,
)

/** Where an ability stands: its [level], and [into] of [needed] XP toward the next one. */
data class Standing(val xp: Long, val level: Int, val into: Long, val needed: Long) {
    val fraction: Float get() = if (needed == 0L) 0f else into.toFloat() / needed
}

/**
 * XP and levels (SPEC §9.3).
 * - A kept day of a habit gives [DAY_XP], shared among the abilities it builds. A partly kept
 *   day gives its share.
 * - A running streak adds up to half again: +1/60 per day of the run, capped at 30 days.
 * - Rest days, missed days and archived habits never take XP away.
 * - A workout gives Strength: 1 XP per 100 kg moved plus 1 per 30 s held, at most
 *   [WORKOUT_CAP] a day.
 * - Level n needs 100 × n XP to reach n + 1, so early levels come quickly and later ones ask
 *   for steady practice. The overall level counts all XP at 300 × n per level.
 */
object Abilities {
    const val DAY_XP = 10.0
    const val WORKOUT_CAP = 60
    private const val STREAK_DAYS = 30

    fun need(level: Int): Long = 100L * level
    fun overallNeed(level: Int): Long = 300L * level

    fun standing(xp: Long, need: (Int) -> Long = ::need): Standing {
        var level = 1
        var left = xp
        while (left >= need(level)) {
            left -= need(level)
            level++
        }
        return Standing(xp, level, left, need(level))
    }

    /** Every day's XP from one habit, oldest first. */
    fun habitGains(habit: Habit, log: HabitLog, rests: List<RestPeriod>, builds: Set<Ability>, today: LocalDate): List<Gain> {
        if (builds.isEmpty()) return emptyList()
        val end = habit.archivedOn?.minusDays(1)?.let { minOf(it, today) } ?: today
        val out = ArrayList<Gain>()
        var run = 0
        var day = habit.createdOn
        while (!day.isAfter(end)) {
            val cell = Heatmap.habitDay(habit, log, rests, day, today)
            val weekly = habit.scheduleOn(day)?.frequency?.countsWeeks == true
            if (cell.kind == HeatKind.Scored) {
                val kept = cell.fraction >= 1f
                if (kept) run++ else if (day != today && !weekly) run = 0
                if (cell.fraction > 0f) {
                    val bonus = if (weekly) 1.0 else 1.0 + min(run, STREAK_DAYS) / (2.0 * STREAK_DAYS)
                    val each = ceil(DAY_XP * cell.fraction.coerceAtMost(1f) * bonus / builds.size).toInt()
                    builds.forEach { out += Gain(day, it, each, habit.name) }
                }
            }
            day = day.plusDays(1)
        }
        return out
    }

    /** Strength from finished workouts. */
    fun workoutGains(workouts: List<Workout>, exercises: Map<Long, Exercise>, bodyweightKg: Double): List<Gain> =
        workouts.filter { !it.active }.mapNotNull { w ->
            val sets = TrainStats.working(w)
            var kg = 0.0
            var seconds = 0
            for (s in sets) {
                val e = exercises[s.exerciseId] ?: continue
                if (e.measure == Measure.TIME) seconds += s.seconds ?: 0 else kg += TrainStats.volumeKg(s, e, bodyweightKg)
            }
            val xp = min(WORKOUT_CAP, (kg / 100.0 + seconds / 30.0).roundToInt())
            if (xp > 0) Gain(w.date, Ability.STRENGTH, xp, w.name, fromWorkout = true) else null
        }
            // Two sessions on one day still share the daily cap.
            .groupBy { it.date }
            .flatMap { (_, gains) ->
                var left = WORKOUT_CAP
                gains.map { g -> g.copy(xp = min(g.xp, left)).also { left -= it.xp } }.filter { it.xp > 0 }
            }

    fun standings(gains: List<Gain>): Map<Ability, Standing> =
        Ability.entries.associateWith { a -> standing(gains.filter { it.ability == a }.sumOf { it.xp.toLong() }) }

    fun overall(gains: List<Gain>): Standing = standing(gains.sumOf { it.xp.toLong() }, ::overallNeed)

    /** Abilities whose level went up with today's XP, and the level reached. */
    fun levelUpsToday(gains: List<Gain>, today: LocalDate): Map<Ability, Int> {
        val before = standings(gains.filter { it.date.isBefore(today) })
        return standings(gains).filter { (a, s) -> s.level > before.getValue(a).level }.mapValues { it.value.level }
    }

    /**
     * A starting guess from a habit's name, so most habits are tagged without any effort.
     * The person can change it in the editor.
     */
    fun guess(name: String): Set<Ability> {
        val n = name.lowercase()
        fun has(vararg words: String) = words.any { it in n }
        val out = LinkedHashSet<Ability>()
        if (has("push", "pull", "gym", "lift", "squat", "weights", "strength", "plank", "workout", "calisthenic", "dip")) out += Ability.STRENGTH
        if (has("run", "jog", "walk", "cycl", "bike", "swim", "cardio", "steps", "hike", "rowing")) out += Ability.ENDURANCE
        if (has("stretch", "yoga", "mobility", "flexib", "balance")) out += Ability.MOBILITY
        if (has("read", "study", "learn", "write", "focus", "deep work", "language", "practice", "code")) out += Ability.FOCUS
        if (has("water", "sleep", "bed", "vegetable", "fruit", "diet", "vitamin", "sugar")) out += Ability.VITALITY
        if (has("meditat", "breath", "journal", "gratitude", "pray", "mindful", "calm", "phone", "screen")) out += Ability.CALM
        return out
    }
}
