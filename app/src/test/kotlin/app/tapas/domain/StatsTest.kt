package app.tapas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek.MONDAY

class StatsTest {

    @Test fun dailyRateCountsDueDaysOnly() {
        val h = habit(frequency = MonWedFri)
        // Week 1: Mon and Fri done, Wed missed.
        val rate = Stats.rate(h, logOn(0, 4), emptyList(), day(0), day(6), MONDAY)
        assertEquals(2f / 3, rate!!, 0.0001f)
    }

    @Test fun unfinishedTodayDoesNotLowerTheRate() {
        val h = habit()
        assertEquals(1f, Stats.rate(h, logOn(0, 1), emptyList(), day(0), day(2), MONDAY)!!)
        assertEquals(1f, Stats.rate(h, logOn(0, 1, 2), emptyList(), day(0), day(2), MONDAY)!!)
    }

    @Test fun restDaysAreExcluded() {
        val h = habit()
        assertEquals(1f, Stats.rate(h, logOn(0, 3), listOf(rest(1, 2)), day(0), day(3), MONDAY)!!)
    }

    @Test fun nothingDueYetIsNull() {
        assertNull(Stats.rate(habit(created = day(3)), emptyMap(), emptyList(), day(0), day(3), MONDAY))
    }

    @Test fun windowStartsAtCreation() {
        val h = habit(created = day(5))
        assertEquals(1f, Stats.rate(h, logOn(5, 6), emptyList(), day(0), day(6), MONDAY)!!)
    }

    @Test fun weeklyRateCountsWeeks() {
        val h = habit(frequency = Frequency.TimesPerWeek(2))
        // Week 1 met (2), week 2 missed (1), week 3 current and not yet met → not counted.
        val rate = Stats.rate(h, logOn(0, 1, 7, 14), emptyList(), day(0), day(15), MONDAY)
        assertEquals(0.5f, rate!!, 0.0001f)
    }

    @Test fun calculateFillsEveryFigure() {
        val h = habit(target = 8, goalType = GoalType.COUNT)
        val log = (0..9).associate { day(it) to 8 } + (day(10) to 3)
        val stats = Stats.calculate(h, log, emptyList(), day(10), MONDAY)
        assertEquals(10, stats.streak.current)
        assertEquals(1f, stats.rate30!!) // today's 3 of 8 is pending, not a miss
        assertEquals(83L, stats.total)
    }

    @Test fun totalIgnoresEntriesAfterToday() {
        val stats = Stats.calculate(habit(), logOn(0, 1, 2), emptyList(), day(1), MONDAY)
        assertEquals(2L, stats.total)
    }

    // --- Cancelling rest -------------------------------------------------------------------

    @Test fun restNotStartedIsDeleted() {
        assertEquals(RestCancel.Delete, RestCancel.of(rest(5, 7), today = day(5)))
        assertEquals(RestCancel.Delete, RestCancel.of(rest(6, 7), today = day(5)))
    }

    @Test fun restInProgressEndsYesterday() {
        assertEquals(RestCancel.EndOn(day(4)), RestCancel.of(rest(2, 7), today = day(5)))
        assertEquals(RestCancel.EndOn(day(4)), RestCancel.of(rest(2, 5), today = day(5)))
    }

    @Test fun pastRestIsKept() {
        assertEquals(RestCancel.Keep, RestCancel.of(rest(1, 3), today = day(5)))
    }
}
