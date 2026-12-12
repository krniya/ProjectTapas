package app.tapas.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek

class DayPlannerTest {

    private fun plan(habits: List<Habit>, logs: Map<Long, HabitLog>, date: Int, today: Int = date, rests: List<RestPeriod> = emptyList()) =
        DayPlanner.plan(habits, logs, rests, day(date), day(today), DayOfWeek.MONDAY)

    @Test fun dueAndNotDueAreSeparated() {
        val daily = habit(id = 1)
        val mwf = habit(id = 2, frequency = MonWedFri)
        val p = plan(listOf(daily, mwf), emptyMap(), date = 1) // Tuesday
        assertEquals(listOf(1L), p.due.map { it.habit.id })
        assertEquals(listOf(2L), p.other.map { it.habit.id })
    }

    @Test fun keptCountAndBeadsFollowProgress() {
        val yes = habit(id = 1)
        val count = habit(id = 2, target = 8, goalType = GoalType.COUNT)
        val p = plan(listOf(yes, count), mapOf(1L to logOn(0), 2L to mapOf(day(0) to 4)), date = 0)
        assertEquals(1, p.kept)
        assertEquals(listOf(1f, 0.5f), p.beads)
    }

    @Test fun weeklyHabitStaysDueUntilTheWeekIsMet() {
        val weekly = habit(id = 1, frequency = Frequency.TimesPerWeek(2))
        val log = mapOf(1L to logOn(0, 1))
        // Wednesday: 2 of 2 already done, not done today → moves to "other".
        val wed = plan(listOf(weekly), log, date = 2)
        assertEquals(0, wed.due.size)
        assertEquals(2, wed.other.single().weekDone)
        // Tuesday (done that day) still shows as due and kept.
        val tue = plan(listOf(weekly), log, date = 1, today = 2)
        assertEquals(1, tue.kept)
    }

    @Test fun restingHabitsMoveOutOfDue() {
        val p = plan(listOf(habit(id = 1)), emptyMap(), date = 3, rests = listOf(rest(3, 4)))
        assertEquals(0, p.due.size)
        assertEquals(true, p.other.single().resting)
    }

    @Test fun habitsCreatedLaterDoNotAppearOnEarlierDays() {
        val p = plan(listOf(habit(id = 1, created = day(5))), emptyMap(), date = 3, today = 6)
        assertEquals(0, p.due.size + p.other.size)
    }

    @Test fun ordersBySortOrder() {
        val a = habit(id = 1).copy(sortOrder = 2)
        val b = habit(id = 2).copy(sortOrder = 1)
        assertEquals(listOf(2L, 1L), plan(listOf(a, b), emptyMap(), date = 0).due.map { it.habit.id })
    }
}
