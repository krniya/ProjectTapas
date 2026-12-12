package app.tapas.domain

import java.time.DayOfWeek
import java.time.LocalDate

enum class GoalType { YES_NO, COUNT, DURATION }

/** How often a habit is due (SPEC §2.1). */
sealed interface Frequency {
    data object Daily : Frequency

    data class Weekdays(val days: Set<DayOfWeek>) : Frequency {
        init {
            require(days.isNotEmpty()) { "Pick at least one weekday" }
        }
    }

    data class TimesPerWeek(val times: Int) : Frequency {
        init {
            require(times in 1..7) { "Times per week must be 1 to 7" }
        }
    }

    /** Daily and Weekdays streaks count days; TimesPerWeek streaks count weeks. */
    val countsWeeks: Boolean get() = this is TimesPerWeek
}

/**
 * One version of a habit's rules. Editing the frequency or target adds a new version
 * effective from that day, so past days keep being judged by the rules they had.
 *
 * @property target YES_NO: 1. COUNT: units. DURATION: seconds.
 */
data class Schedule(
    val effectiveFrom: LocalDate,
    val frequency: Frequency,
    val target: Int,
) {
    init {
        require(target >= 1) { "Target must be at least 1" }
    }
}

data class Habit(
    val id: Long,
    val name: String,
    val description: String?,
    val goalType: GoalType,
    val unit: String?,
    val sortOrder: Int,
    val createdOn: LocalDate,
    val archivedOn: LocalDate?,
    /** Ascending by [Schedule.effectiveFrom]; never empty. */
    val schedules: List<Schedule>,
) {
    init {
        require(schedules.isNotEmpty()) { "A habit needs a schedule" }
    }

    val currentSchedule: Schedule get() = schedules.last()
}

/** A planned rest. [habitId] null means every habit rests. Both ends inclusive. */
data class RestPeriod(
    val id: Long,
    val habitId: Long?,
    val start: LocalDate,
    val end: LocalDate,
) {
    fun covers(date: LocalDate, habit: Long): Boolean =
        (habitId == null || habitId == habit) && !date.isBefore(start) && !date.isAfter(end)
}

/** Values logged for one habit, keyed by local date. */
typealias HabitLog = Map<LocalDate, Int>
