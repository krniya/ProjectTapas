package app.tapas.domain

import java.time.DayOfWeek
import java.time.LocalDate

/** One day in a heatmap. [fraction] is 0–1 progress and only meaningful when [kind] is [HeatKind.Scored]. */
data class HeatDay(
    val date: LocalDate,
    val kind: HeatKind,
    val fraction: Float = 0f,
    val isToday: Boolean = false,
)

/**
 * - Scored: something was due (or logged) that day; [HeatDay.fraction] says how much was kept.
 * - Rest: everything that would have been due was resting.
 * - Future: hasn't happened yet.
 * - Outside: nothing to judge (before a habit existed, after it was archived, or an off day).
 */
enum class HeatKind { Scored, Rest, Future, Outside }

/** One column: seven slots in week order. A null slot falls outside the displayed range. */
data class HeatWeek(val start: LocalDate, val days: List<HeatDay?>) {
    init {
        require(days.size == 7) { "A week has seven slots" }
    }
}

/** Heatmap cells (SPEC §2.4). */
object Heatmap {

    /** A single habit's day. Weekly habits and off days only show where something was logged. */
    fun habitDay(habit: Habit, log: HabitLog, rests: List<RestPeriod>, date: LocalDate, today: LocalDate): HeatDay {
        val schedule = habit.scheduleOn(date) ?: return HeatDay(date, HeatKind.Outside)
        if (date.isAfter(today)) return HeatDay(date, HeatKind.Future)
        val isToday = date == today
        if (rests.any { it.covers(date, habit.id) }) return HeatDay(date, HeatKind.Rest, isToday = isToday)
        val value = log[date] ?: 0
        val progress = habit.progressOn(date, value)
        val counts = !schedule.frequency.countsWeeks && habit.isDueOn(date)
        return if (counts || value > 0) {
            HeatDay(date, HeatKind.Scored, progress, isToday)
        } else {
            HeatDay(date, HeatKind.Outside, isToday = isToday)
        }
    }

    /**
     * The overall score: mean progress across habits due that day, rest excluded. A weekly habit
     * counts as due only on days it was logged, so it can help a day but never hurt one.
     */
    fun overallDay(
        habits: List<Habit>,
        logs: Map<Long, HabitLog>,
        rests: List<RestPeriod>,
        date: LocalDate,
        today: LocalDate,
    ): HeatDay {
        if (date.isAfter(today)) return HeatDay(date, HeatKind.Future)
        val isToday = date == today
        var sum = 0f
        var counted = 0
        var resting = false
        for (habit in habits) {
            val schedule = habit.scheduleOn(date) ?: continue
            if (rests.any { it.covers(date, habit.id) }) {
                resting = true
                continue
            }
            val value = logs[habit.id]?.get(date) ?: 0
            val counts = if (schedule.frequency.countsWeeks) value > 0 else habit.isDueOn(date)
            if (counts) {
                sum += habit.progressOn(date, value)
                counted++
            }
        }
        return when {
            counted > 0 -> HeatDay(date, HeatKind.Scored, sum / counted, isToday)
            resting -> HeatDay(date, HeatKind.Rest, isToday = isToday)
            else -> HeatDay(date, HeatKind.Outside, isToday = isToday)
        }
    }

    /** Week columns covering [from]..[to] (inclusive), aligned to [weekStart]. */
    fun weeks(
        from: LocalDate,
        to: LocalDate,
        weekStart: DayOfWeek,
        cell: (LocalDate) -> HeatDay,
    ): List<HeatWeek> {
        require(!to.isBefore(from)) { "Range is backwards" }
        val result = mutableListOf<HeatWeek>()
        var start = weekStartOf(from, weekStart)
        val last = weekStartOf(to, weekStart)
        while (!start.isAfter(last)) {
            val days = (0L..6L).map { i ->
                val date = start.plusDays(i)
                if (date.isBefore(from) || date.isAfter(to)) null else cell(date)
            }
            result += HeatWeek(start, days)
            start = start.plusWeeks(1)
        }
        return result
    }

    /** The compact strip on Today: the last [count] weeks, ending with the current week. */
    fun recentRange(today: LocalDate, weekStart: DayOfWeek, count: Int): Pair<LocalDate, LocalDate> {
        val currentWeek = weekStartOf(today, weekStart)
        return currentWeek.minusWeeks((count - 1).toLong()) to currentWeek.plusDays(6)
    }
}
