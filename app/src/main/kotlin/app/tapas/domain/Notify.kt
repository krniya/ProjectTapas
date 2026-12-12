package app.tapas.domain

import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** When reminders fire and whether they speak up (SPEC §2.6). */
object ReminderRules {

    /**
     * The next instant strictly after [now] when the local wall clock reads [minuteOfDay].
     * A time that doesn't exist (inside a DST gap) resolves to the first moment after the gap.
     */
    fun nextFire(minuteOfDay: Int, now: Instant, zone: ZoneId): Instant {
        val time = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)
        val today = LocalDate.ofInstant(now, zone)
        val candidate = today.atTime(time).atZone(zone).toInstant()
        return if (candidate.isAfter(now)) candidate else today.plusDays(1).atTime(time).atZone(zone).toInstant()
    }

    /**
     * A reminder only speaks up when the habit still needs doing today: due (or a weekly habit
     * whose week isn't met yet), not resting, and not already complete.
     */
    fun shouldRemind(habit: Habit, log: HabitLog, rests: List<RestPeriod>, today: LocalDate, weekStart: DayOfWeek): Boolean {
        val schedule = habit.scheduleOn(today) ?: return false
        if (rests.any { it.covers(today, habit.id) }) return false
        if ((log[today] ?: 0) >= schedule.target) return false
        val frequency = schedule.frequency
        if (frequency is Frequency.TimesPerWeek) {
            val start = weekStartOf(today, weekStart)
            val done = (0L..6L).map { start.plusDays(it) }.count { !it.isAfter(today) && habit.isCompleteOn(it, log[it] ?: 0) }
            return done < frequency.times
        }
        return habit.isDueOn(today)
    }

    /** Habits still open today, for the evening summary. Empty means stay quiet. */
    fun openItems(plan: DayPlan): List<DayItem> = plan.due.filter { !it.complete && !it.resting }
}

/** Timer arithmetic. The timer stores only when it started, never a running count. */
object TimerRules {
    /** A forgotten timer can't log more than this in one session. */
    val MAX_SESSION: Duration = Duration.ofHours(12)

    /** Seconds since [startedAt], never negative (the clock may have been set back) and capped. */
    fun elapsedSeconds(startedAt: Instant, now: Instant): Long =
        Duration.between(startedAt, now).seconds.coerceIn(0, MAX_SESSION.seconds)

    /** When the day's target will be reached if the timer keeps running, or null if it already is. */
    fun targetAt(startedAt: Instant, alreadyLoggedSeconds: Int, targetSeconds: Int): Instant? {
        val remaining = targetSeconds - alreadyLoggedSeconds
        return if (remaining <= 0) null else startedAt.plusSeconds(remaining.toLong())
    }
}
