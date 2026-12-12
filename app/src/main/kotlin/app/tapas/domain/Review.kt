package app.tapas.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

/** One habit over a review period, with the previous period for comparison. */
data class HabitReview(
    val habit: Habit,
    val rate: Float?,
    val previousRate: Float?,
    /** Units, seconds or days kept (yes/no), as logged in the period. */
    val total: Long,
    val previousTotal: Long,
)

/** A week or month in review (SPEC §2.7). */
data class PeriodReview(
    val from: LocalDate,
    val to: LocalDate,
    /** Mean overall score of the days judged so far (an unfinished today is left out). */
    val rate: Float?,
    val previousRate: Float?,
    val bestDay: HeatDay?,
    val hardestDay: HeatDay?,
    /** Every day in the period (future days included as Future), for the trend line. */
    val days: List<HeatDay>,
    val habits: List<HabitReview>,
) {
    /** Change in percentage points from the previous period, when both are known. */
    val deltaPoints: Int? get() = if (rate != null && previousRate != null) ((rate - previousRate) * 100).toInt() else null
}

/** One bar or point in a trend: a period and its value (null where nothing was judged). */
data class TrendPoint(val start: LocalDate, val value: Float?)

object Review {

    fun week(habits: List<Habit>, logs: Map<Long, HabitLog>, rests: List<RestPeriod>, anyDay: LocalDate, today: LocalDate, weekStart: DayOfWeek): PeriodReview {
        val from = weekStartOf(anyDay, weekStart)
        return period(habits, logs, rests, from, from.plusDays(6), from.minusWeeks(1), from.minusDays(1), today, weekStart)
    }

    fun month(habits: List<Habit>, logs: Map<Long, HabitLog>, rests: List<RestPeriod>, month: YearMonth, today: LocalDate, weekStart: DayOfWeek): PeriodReview {
        val previous = month.minusMonths(1)
        return period(habits, logs, rests, month.atDay(1), month.atEndOfMonth(), previous.atDay(1), previous.atEndOfMonth(), today, weekStart)
    }

    fun period(
        habits: List<Habit>,
        logs: Map<Long, HabitLog>,
        rests: List<RestPeriod>,
        from: LocalDate,
        to: LocalDate,
        previousFrom: LocalDate,
        previousTo: LocalDate,
        today: LocalDate,
        weekStart: DayOfWeek,
    ): PeriodReview {
        val days = generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(to) }
            .map { Heatmap.overallDay(habits, logs, rests, it, today) }.toList()
        val judged = days.judged()
        val previousJudged = generateSequence(previousFrom) { it.plusDays(1) }.takeWhile { !it.isAfter(previousTo) }
            .map { Heatmap.overallDay(habits, logs, rests, it, today) }.toList().judged()
        val alive = habits.filter { h -> h.createdOn <= to && (h.archivedOn == null || h.archivedOn > from) }
        return PeriodReview(
            from = from,
            to = to,
            rate = judged.mean(),
            previousRate = previousJudged.mean(),
            bestDay = judged.maxByOrNull { it.fraction },
            hardestDay = judged.minByOrNull { it.fraction }?.takeIf { judged.size > 1 },
            days = days,
            habits = alive.sortedBy { it.sortOrder }.map { h ->
                val log = logs[h.id].orEmpty()
                HabitReview(
                    habit = h,
                    rate = Stats.rateBetween(h, log, rests, from, to, today, weekStart),
                    previousRate = Stats.rateBetween(h, log, rests, previousFrom, previousTo, today, weekStart),
                    total = Stats.totalBetween(log, from, to, today),
                    previousTotal = Stats.totalBetween(log, previousFrom, previousTo, today),
                )
            },
        )
    }

    /**
     * The last [count] weeks (or months, when [months]) ending with the current one. With a
     * [habit] the value is its completion rate, or its total for counts and durations when
     * [totals]; without one it's the overall daily score.
     */
    fun trend(
        habits: List<Habit>,
        logs: Map<Long, HabitLog>,
        rests: List<RestPeriod>,
        today: LocalDate,
        weekStart: DayOfWeek,
        count: Int,
        months: Boolean,
        habit: Habit? = null,
        totals: Boolean = false,
    ): List<TrendPoint> = (count - 1 downTo 0).map { back ->
        val (from, to) = if (months) {
            val m = YearMonth.from(today).minusMonths(back.toLong())
            m.atDay(1) to m.atEndOfMonth()
        } else {
            val start = weekStartOf(today, weekStart).minusWeeks(back.toLong())
            start to start.plusDays(6)
        }
        val value = when {
            habit == null -> generateSequence(from) { it.plusDays(1) }.takeWhile { !it.isAfter(minOf(to, today)) }
                .map { Heatmap.overallDay(habits, logs, rests, it, today) }.toList().judged().mean()
            totals -> if (habit.createdOn > to) null else Stats.totalBetween(logs[habit.id].orEmpty(), from, to, today).toFloat()
            else -> Stats.rateBetween(habit, logs[habit.id].orEmpty(), rests, from, to, today, weekStart)
        }
        TrendPoint(from, value)
    }

    /** Days with a result: scored, and not an unfinished today. */
    private fun List<HeatDay>.judged() = filter { it.kind == HeatKind.Scored && (!it.isToday || it.fraction >= 1f) }

    private fun List<HeatDay>.mean(): Float? = if (isEmpty()) null else (sumOf { it.fraction.toDouble() } / size).toFloat()
}
