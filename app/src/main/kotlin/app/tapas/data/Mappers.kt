package app.tapas.data

import app.tapas.data.db.HabitScheduleEntity
import app.tapas.data.db.HabitWithSchedules
import app.tapas.data.db.RestPeriodEntity
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import app.tapas.domain.Habit
import app.tapas.domain.RestPeriod
import app.tapas.domain.Schedule
import java.time.DayOfWeek
import java.time.LocalDate

internal fun Int.toDate(): LocalDate = LocalDate.ofEpochDay(toLong())
internal fun LocalDate.toDay(): Int = toEpochDay().toInt()

internal fun Set<DayOfWeek>.toMask(): Int = fold(0) { mask, day -> mask or (1 shl (day.value - 1)) }
internal fun Int.toWeekdays(): Set<DayOfWeek> = DayOfWeek.entries.filter { this and (1 shl (it.value - 1)) != 0 }.toSet()

internal fun HabitScheduleEntity.toDomain() = Schedule(
    effectiveFrom = effectiveFrom.toDate(),
    frequency = when (frequency) {
        "WEEKDAYS" -> Frequency.Weekdays(weekdayMask.toWeekdays())
        "TIMES_PER_WEEK" -> Frequency.TimesPerWeek(timesPerWeek ?: 1)
        else -> Frequency.Daily
    },
    target = target,
)

internal fun Schedule.toEntity(habitId: Long) = HabitScheduleEntity(
    habitId = habitId,
    effectiveFrom = effectiveFrom.toDay(),
    frequency = when (frequency) {
        Frequency.Daily -> "DAILY"
        is Frequency.Weekdays -> "WEEKDAYS"
        is Frequency.TimesPerWeek -> "TIMES_PER_WEEK"
    },
    weekdayMask = (frequency as? Frequency.Weekdays)?.days?.toMask() ?: 0,
    timesPerWeek = (frequency as? Frequency.TimesPerWeek)?.times,
    target = target,
)

internal fun HabitWithSchedules.toDomain() = Habit(
    id = habit.id,
    name = habit.name,
    description = habit.description,
    goalType = GoalType.valueOf(habit.goalType),
    unit = habit.unit,
    sortOrder = habit.sortOrder,
    createdOn = habit.createdOn.toDate(),
    archivedOn = habit.archivedOn?.toDate(),
    schedules = schedules.map { it.toDomain() }.sortedBy { it.effectiveFrom },
)

internal fun RestPeriodEntity.toDomain() = RestPeriod(id, habitId, startDate.toDate(), endDate.toDate())
