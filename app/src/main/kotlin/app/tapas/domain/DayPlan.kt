package app.tapas.domain

import java.time.DayOfWeek
import java.time.LocalDate

/** One habit as it stands on a given day: everything the Today screen needs to draw a row. */
data class DayItem(
    val habit: Habit,
    val date: LocalDate,
    val value: Int,
    val target: Int,
    val progress: Float,
    val complete: Boolean,
    val resting: Boolean,
    val streak: Streak,
    /** For weekly habits: completed days this week so far, and the week's target. */
    val weekDone: Int = 0,
    val weekTarget: Int = 0,
)

/** The Today screen's two sections plus the mala strand's beads. */
data class DayPlan(
    val date: LocalDate,
    /** Due on [date], plus weekly habits whose week isn't met yet or that were done that day. */
    val due: List<DayItem>,
    /** Everything else that's active: not scheduled that day, resting, or a weekly habit already met. */
    val other: List<DayItem>,
) {
    val kept: Int get() = due.count { it.complete }
    val beads: List<Float> get() = due.map { if (it.resting) 0f else it.progress }
}

object DayPlanner {

    fun plan(
        habits: List<Habit>,
        logs: Map<Long, HabitLog>,
        rests: List<RestPeriod>,
        date: LocalDate,
        today: LocalDate,
        weekStart: DayOfWeek,
    ): DayPlan {
        val due = mutableListOf<DayItem>()
        val other = mutableListOf<DayItem>()
        for (habit in habits.sortedBy { it.sortOrder }) {
            val schedule = habit.scheduleOn(date) ?: continue
            val log = logs[habit.id].orEmpty()
            val value = log[date] ?: 0
            val resting = rests.any { it.covers(date, habit.id) }
            val streak = StreakCalculator.calculate(habit, log, rests, today, weekStart)
            var item = DayItem(
                habit = habit,
                date = date,
                value = value,
                target = schedule.target,
                progress = habit.progressOn(date, value),
                complete = value >= schedule.target,
                resting = resting,
                streak = streak,
            )
            val frequency = schedule.frequency
            if (frequency is Frequency.TimesPerWeek) {
                val start = weekStartOf(date, weekStart)
                val doneThisWeek = (0L..6L).map { start.plusDays(it) }
                    .count { !it.isAfter(today) && habit.isCompleteOn(it, log[it] ?: 0) }
                item = item.copy(weekDone = doneThisWeek, weekTarget = frequency.times)
                if (!resting && (doneThisWeek < frequency.times || item.complete)) due += item else other += item
            } else if (habit.isDueOn(date) && !resting) {
                due += item
            } else {
                other += item
            }
        }
        return DayPlan(date, due, other)
    }
}
