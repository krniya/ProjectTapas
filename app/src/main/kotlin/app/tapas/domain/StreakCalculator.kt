package app.tapas.domain

import java.time.DayOfWeek
import java.time.LocalDate

enum class StreakUnit { DAYS, WEEKS }

data class Streak(val current: Int, val best: Int, val unit: StreakUnit) {
    companion object {
        fun none(unit: StreakUnit) = Streak(0, 0, unit)
    }
}

/**
 * Strict streaks with planned rest (SPEC §2.3).
 *
 * - A due day that wasn't completed breaks the streak, except **today**, which is pending
 *   until it's over.
 * - Rest days neither break nor extend a streak.
 * - Weekly (N per week) habits count weeks. A week's requirement shrinks in proportion to
 *   the days that were actually available (rest days, the week the habit was created),
 *   rounded down; a week requiring 0 is neutral. The current week is pending.
 * - Changing between day-based and weekly frequency starts a new streak, because the two
 *   aren't comparable.
 * - Entries after [today] are ignored. They can exist after travelling west, when the local
 *   date moves backwards.
 */
object StreakCalculator {

    fun calculate(
        habit: Habit,
        log: HabitLog,
        rests: List<RestPeriod>,
        today: LocalDate,
        weekStart: DayOfWeek,
    ): Streak {
        val lastDay = lastCountedDay(habit, today) ?: return Streak.none(unitOf(habit.currentSchedule.frequency))
        val frequency = (habit.scheduleOn(lastDay) ?: habit.currentSchedule).frequency
        return if (frequency.countsWeeks) {
            weekly(habit, log, rests, today, lastDay, weekStart)
        } else {
            daily(habit, log, rests, today, lastDay)
        }
    }

    private fun unitOf(f: Frequency) = if (f.countsWeeks) StreakUnit.WEEKS else StreakUnit.DAYS

    /** The last day the habit was alive: today, or the day before it was archived. */
    private fun lastCountedDay(habit: Habit, today: LocalDate): LocalDate? {
        val end = habit.archivedOn?.minusDays(1)?.let { minOf(it, today) } ?: today
        return if (end.isBefore(habit.createdOn)) null else end
    }

    private fun daily(habit: Habit, log: HabitLog, rests: List<RestPeriod>, today: LocalDate, end: LocalDate): Streak {
        var run = 0
        var best = 0
        var day = habit.createdOn
        while (!day.isAfter(end)) {
            val schedule = habit.scheduleOn(day)
            when {
                schedule == null -> Unit
                schedule.frequency.countsWeeks -> run = 0
                rests.any { it.covers(day, habit.id) } -> Unit
                habit.isDueOn(day) -> {
                    if ((log[day] ?: 0) >= schedule.target) {
                        run++
                        best = maxOf(best, run)
                    } else if (day != today) {
                        run = 0
                    }
                }
            }
            day = day.plusDays(1)
        }
        return Streak(run, best, StreakUnit.DAYS)
    }

    private fun weekly(
        habit: Habit,
        log: HabitLog,
        rests: List<RestPeriod>,
        today: LocalDate,
        end: LocalDate,
        weekStart: DayOfWeek,
    ): Streak {
        val todaysWeek = weekStartOf(today, weekStart)
        var run = 0
        var best = 0
        var week = weekStartOf(habit.createdOn, weekStart)
        val lastWeek = weekStartOf(end, weekStart)
        while (!week.isAfter(lastWeek)) {
            val weekEnd = week.plusDays(6)
            val schedule = habit.scheduleOn(minOf(weekEnd, end))
            if (schedule == null || schedule.frequency !is Frequency.TimesPerWeek) {
                run = 0
                week = week.plusWeeks(1)
                continue
            }
            var available = 0
            var done = 0
            for (i in 0L..6L) {
                val day = week.plusDays(i)
                val alive = !day.isBefore(habit.createdOn) && (habit.archivedOn == null || day.isBefore(habit.archivedOn))
                if (!alive || rests.any { it.covers(day, habit.id) }) continue
                available++
                if (!day.isAfter(today) && habit.isCompleteOn(day, log[day] ?: 0)) done++
            }
            val required = schedule.frequency.times * available / 7
            if (required > 0) {
                if (done >= required) {
                    run++
                    best = maxOf(best, run)
                } else if (week != todaysWeek) {
                    run = 0
                }
            }
            week = week.plusWeeks(1)
        }
        return Streak(run, best, StreakUnit.WEEKS)
    }
}
