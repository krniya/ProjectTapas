package app.tapas.domain

import java.time.DayOfWeek
import java.time.LocalDate

/** Monday 2 March 2026: a convenient week-aligned anchor for tests. */
val MON: LocalDate = LocalDate.of(2026, 3, 2)

fun day(offset: Int): LocalDate = MON.plusDays(offset.toLong())

fun habit(
    id: Long = 1,
    created: LocalDate = MON,
    frequency: Frequency = Frequency.Daily,
    target: Int = 1,
    goalType: GoalType = GoalType.YES_NO,
    archivedOn: LocalDate? = null,
    extraSchedules: List<Schedule> = emptyList(),
) = Habit(
    id = id,
    name = "Habit $id",
    description = null,
    goalType = goalType,
    unit = null,
    sortOrder = id.toInt(),
    createdOn = created,
    archivedOn = archivedOn,
    schedules = (listOf(Schedule(created, frequency, target)) + extraSchedules).sortedBy { it.effectiveFrom },
)

/** A log with value 1 (or [value]) on each given day offset from [MON]. */
fun logOn(vararg offsets: Int, value: Int = 1): HabitLog = offsets.associate { day(it) to value }

fun rest(from: Int, to: Int, habitId: Long? = null, id: Long = 1) = RestPeriod(id, habitId, day(from), day(to))

val MonWedFri = Frequency.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY))
