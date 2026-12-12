package app.tapas.domain

import java.time.DayOfWeek
import java.time.LocalDate

data class HabitStats(
    val streak: Streak,
    /** Completion rates (0–1), or null where nothing was due yet. */
    val rate30: Float?,
    val rateYear: Float?,
    val rateAll: Float?,
    /** Sum of every logged value: units for counts, seconds for durations, days for yes/no. */
    val total: Long,
)

/**
 * Completion rates (SPEC §2.3): completed due days ÷ due days, rest excluded. Today counts only
 * once it's complete, so an unfinished morning doesn't drag the rate down. Weekly habits use
 * weeks instead: met weeks ÷ weeks that required something (the current week only once met).
 */
object Stats {

    fun calculate(habit: Habit, log: HabitLog, rests: List<RestPeriod>, today: LocalDate, weekStart: DayOfWeek) = HabitStats(
        streak = StreakCalculator.calculate(habit, log, rests, today, weekStart),
        rate30 = rate(habit, log, rests, today.minusDays(29), today, weekStart),
        rateYear = rate(habit, log, rests, today.minusDays(364), today, weekStart),
        rateAll = rate(habit, log, rests, habit.createdOn, today, weekStart),
        total = log.filterKeys { !it.isAfter(today) }.values.sumOf { it.toLong() },
    )

    fun rate(habit: Habit, log: HabitLog, rests: List<RestPeriod>, from: LocalDate, today: LocalDate, weekStart: DayOfWeek): Float? =
        rateBetween(habit, log, rests, from, today, today, weekStart)

    /** The completion rate over [from]..[to], judged as of [today] (later days don't count yet). */
    fun rateBetween(habit: Habit, log: HabitLog, rests: List<RestPeriod>, from: LocalDate, to: LocalDate, today: LocalDate, weekStart: DayOfWeek): Float? {
        val end = minOf(to, today)
        if (end.isBefore(from)) return null
        val weekly = (habit.scheduleOn(end) ?: habit.currentSchedule).frequency.countsWeeks
        return if (weekly) weeklyRate(habit, log, rests, from, end, today, weekStart) else dailyRate(habit, log, rests, from, end, today)
    }

    /** Sum of logged values over [from]..[to], ignoring anything after [today]. */
    fun totalBetween(log: HabitLog, from: LocalDate, to: LocalDate, today: LocalDate): Long {
        val end = minOf(to, today)
        return log.filterKeys { !it.isBefore(from) && !it.isAfter(end) }.values.sumOf { it.toLong() }
    }

    private fun dailyRate(habit: Habit, log: HabitLog, rests: List<RestPeriod>, from: LocalDate, end: LocalDate, today: LocalDate): Float? {
        var due = 0
        var done = 0
        var day = maxOf(from, habit.createdOn)
        while (!day.isAfter(end)) {
            val schedule = habit.scheduleOn(day)
            if (schedule != null && habit.isDueOn(day) && rests.none { it.covers(day, habit.id) }) {
                val complete = (log[day] ?: 0) >= schedule.target
                if (day != today || complete) {
                    due++
                    if (complete) done++
                }
            }
            day = day.plusDays(1)
        }
        return if (due == 0) null else done.toFloat() / due
    }

    private fun weeklyRate(habit: Habit, log: HabitLog, rests: List<RestPeriod>, from: LocalDate, end: LocalDate, today: LocalDate, weekStart: DayOfWeek): Float? {
        val currentWeek = weekStartOf(today, weekStart)
        val lastWeek = weekStartOf(end, weekStart)
        var counted = 0
        var met = 0
        var week = weekStartOf(maxOf(from, habit.createdOn), weekStart)
        while (!week.isAfter(lastWeek)) {
            val schedule = habit.scheduleOn(minOf(week.plusDays(6), today))
            val frequency = schedule?.frequency
            if (frequency is Frequency.TimesPerWeek) {
                var available = 0
                var done = 0
                for (i in 0L..6L) {
                    val day = week.plusDays(i)
                    if (day.isBefore(habit.createdOn) || rests.any { it.covers(day, habit.id) }) continue
                    available++
                    if (!day.isAfter(today) && habit.isCompleteOn(day, log[day] ?: 0)) done++
                }
                val required = frequency.times * available / 7
                if (required > 0) {
                    val isMet = done >= required
                    if (week != currentWeek || isMet) {
                        counted++
                        if (isMet) met++
                    }
                }
            }
            week = week.plusWeeks(1)
        }
        return if (counted == 0) null else met.toFloat() / counted
    }
}

/** What cancelling a rest period does, so rest can never be removed from days already past. */
sealed interface RestCancel {
    /** It hadn't started: remove it entirely. */
    data object Delete : RestCancel

    /** It's in progress: keep the days already rested, end it yesterday. */
    data class EndOn(val date: LocalDate) : RestCancel

    /** It's entirely in the past and stays as it was. */
    data object Keep : RestCancel

    companion object {
        fun of(rest: RestPeriod, today: LocalDate): RestCancel = when {
            !rest.start.isBefore(today) -> Delete
            !rest.end.isBefore(today) -> EndOn(today.minusDays(1))
            else -> Keep
        }
    }
}
