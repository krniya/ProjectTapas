package app.tapas.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** The schedule in force on [date], or null if the habit didn't exist (or was archived) then. */
fun Habit.scheduleOn(date: LocalDate): Schedule? {
    if (date.isBefore(createdOn)) return null
    if (archivedOn != null && !date.isBefore(archivedOn)) return null
    return schedules.lastOrNull { !it.effectiveFrom.isAfter(date) } ?: schedules.first()
}

/**
 * Whether the habit is due on a specific [date]. Times-per-week habits are never due on a
 * particular day: any day can count toward the week.
 */
fun Habit.isDueOn(date: LocalDate): Boolean = when (val f = scheduleOn(date)?.frequency) {
    null -> false
    Frequency.Daily -> true
    is Frequency.Weekdays -> date.dayOfWeek in f.days
    is Frequency.TimesPerWeek -> false
}

/** Progress toward the target on [date], 0–1 (overshoot is allowed but capped here). */
fun Habit.progressOn(date: LocalDate, value: Int): Float {
    val target = scheduleOn(date)?.target ?: currentSchedule.target
    return (value.toFloat() / target).coerceIn(0f, 1f)
}

fun Habit.isCompleteOn(date: LocalDate, value: Int): Boolean {
    val target = scheduleOn(date)?.target ?: return false
    return value >= target
}

fun weekStartOf(date: LocalDate, weekStart: DayOfWeek): LocalDate =
    date.with(TemporalAdjusters.previousOrSame(weekStart))

/** SPEC §2.2: today and the previous seven days can be edited; nothing in the future. */
object EditWindow {
    const val DAYS_BACK = 7L

    fun isEditable(date: LocalDate, today: LocalDate): Boolean =
        !date.isAfter(today) && !date.isBefore(today.minusDays(DAYS_BACK))

    fun earliest(today: LocalDate): LocalDate = today.minusDays(DAYS_BACK)
}

/** Planned rest can only start today or later, so it can't excuse a miss after the fact. */
fun canPlanRest(start: LocalDate, today: LocalDate): Boolean = !start.isBefore(today)
