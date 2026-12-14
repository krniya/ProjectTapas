package app.tapas.domain

import java.time.DayOfWeek
import java.time.LocalDate

/** The image a person can share (SPEC §9.1). */
enum class CardKind { Streak, Milestone, Week }

/** Colourway of a shared image. */
enum class CardLook { Indigo, Paper, Night }

sealed interface ShareCard {
    val today: LocalDate
}

/**
 * @property since First day of the current run, or null for weekly habits (where a start
 *   date would be misleading) and when there is no run.
 * @property weeks The last few weeks of this habit, oldest first, for the bead grid.
 */
data class StreakCard(
    val habitName: String,
    val count: Int,
    val unit: StreakUnit,
    val since: LocalDate?,
    val weeks: List<HeatWeek>,
    override val today: LocalDate,
) : ShareCard

/** [count] is the current run; [reached] the highest milestone it has passed, if any. */
data class MilestoneCard(
    val habitName: String,
    val count: Int,
    val reached: Int?,
    val unit: StreakUnit,
    val since: LocalDate?,
    override val today: LocalDate,
) : ShareCard

data class WeekRow(val name: String, val days: List<HeatDay?>)

/** [kept] of [due] counts due days in the week so far that were fully kept. */
data class WeekCard(
    val rows: List<WeekRow>,
    val kept: Int,
    val due: Int,
    val weekStart: LocalDate,
    override val today: LocalDate,
) : ShareCard

object Milestones {
    /** 108 is a full mala. */
    val days = listOf(7, 21, 30, 50, 108, 365)
    val weeks = listOf(4, 12, 26, 52)

    private fun ladder(unit: StreakUnit) = if (unit == StreakUnit.DAYS) days else weeks

    /** The highest milestone the current run has reached, or null. */
    fun latest(streak: Streak): Int? = ladder(streak.unit).lastOrNull { it <= streak.current }

    /** True when the run has just landed on a milestone today, so the app can offer a card. */
    fun reachedExactly(streak: Streak): Boolean = streak.current in ladder(streak.unit)
}

object ShareCards {
    /** Weeks in the streak card's bead grid. */
    const val STREAK_WEEKS = 15

    /** Rows on the week card; more habits are summarised. */
    const val WEEK_ROWS = 6

    /**
     * The first day of the current daily run: walk back from today over days that were kept,
     * stepping over rest and off days, and stop at the first due day that wasn't kept. An
     * unfinished today is pending, as in [StreakCalculator]. Null when nothing is running or
     * the habit counts weeks.
     */
    fun streakStart(habit: Habit, log: HabitLog, rests: List<RestPeriod>, today: LocalDate): LocalDate? {
        if (habit.currentSchedule.frequency.countsWeeks) return null
        var day = today
        var start: LocalDate? = null
        while (!day.isBefore(habit.createdOn)) {
            val cell = Heatmap.habitDay(habit, log, rests, day, today)
            when {
                // Off days don't count, even when something was logged on one.
                !habit.isDueOn(day) -> Unit
                cell.kind == HeatKind.Scored && cell.fraction >= 1f -> start = day
                cell.kind == HeatKind.Scored && day != today -> return start
                else -> Unit // rest, off day, or today still pending
            }
            day = day.minusDays(1)
        }
        return start
    }

    fun streak(
        habit: Habit,
        log: HabitLog,
        rests: List<RestPeriod>,
        today: LocalDate,
        weekStart: DayOfWeek,
    ): StreakCard {
        val streak = StreakCalculator.calculate(habit, log, rests, today, weekStart)
        val (from, to) = Heatmap.recentRange(today, weekStart, STREAK_WEEKS)
        return StreakCard(
            habitName = habit.name,
            count = streak.current,
            unit = streak.unit,
            since = if (streak.current > 0) streakStart(habit, log, rests, today) else null,
            weeks = Heatmap.weeks(from, to, weekStart) { Heatmap.habitDay(habit, log, rests, it, today) },
            today = today,
        )
    }

    fun milestone(
        habit: Habit,
        log: HabitLog,
        rests: List<RestPeriod>,
        today: LocalDate,
        weekStart: DayOfWeek,
    ): MilestoneCard {
        val streak = StreakCalculator.calculate(habit, log, rests, today, weekStart)
        return MilestoneCard(
            habitName = habit.name,
            count = streak.current,
            reached = Milestones.latest(streak),
            unit = streak.unit,
            since = if (streak.current > 0) streakStart(habit, log, rests, today) else null,
            today = today,
        )
    }

    fun week(
        habits: List<Habit>,
        logs: Map<Long, HabitLog>,
        rests: List<RestPeriod>,
        today: LocalDate,
        weekStart: DayOfWeek,
    ): WeekCard {
        val start = Heatmap.recentRange(today, weekStart, 1).first
        val dates = (0L until 7L).map { start.plusDays(it) }
        var kept = 0
        var due = 0
        val rows = habits.map { habit ->
            val log = logs[habit.id].orEmpty()
            val days = dates.map { date ->
                Heatmap.habitDay(habit, log, rests, date, today).also { cell ->
                    if (cell.kind == HeatKind.Scored && !date.isAfter(today)) {
                        // Today counts once it's kept, so the morning doesn't read as a miss.
                        if (cell.fraction >= 1f) kept++
                        if (date != today || cell.fraction >= 1f) due++
                    }
                }
            }
            WeekRow(habit.name, days)
        }
        return WeekCard(rows, kept, due, start, today)
    }
}
