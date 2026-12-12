package app.tapas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.YearMonth

class ReviewTest {
    private val a = habit(id = 1)
    private val water = habit(id = 2, target = 8, goalType = GoalType.COUNT)

    @Test fun weekRateIsTheMeanOfJudgedDays() {
        // Mon: both kept (1.0). Tue: a kept, water 4/8 (0.75). Today Wed unfinished: left out.
        val logs = mapOf(1L to logOn(0, 1), 2L to mapOf(day(0) to 8, day(1) to 4))
        val r = Review.week(listOf(a, water), logs, emptyList(), day(2), today = day(2), weekStart = MONDAY)
        assertEquals(day(0), r.from)
        assertEquals(day(6), r.to)
        assertEquals(0.875f, r.rate!!, 0.0001f)
        assertEquals(day(0), r.bestDay!!.date)
        assertEquals(day(1), r.hardestDay!!.date)
        assertEquals(7, r.days.size)
    }

    @Test fun comparesWithThePreviousWeek() {
        val h = habit(id = 1, created = day(-7))
        // Last week: 3 of 7 kept. This week (all 7 days past): all kept.
        val logs = mapOf(1L to logOn(-7, -6, -5, 0, 1, 2, 3, 4, 5, 6))
        val r = Review.week(listOf(h), logs, emptyList(), day(3), today = day(10), weekStart = MONDAY)
        assertEquals(1f, r.rate!!)
        assertEquals(3f / 7, r.previousRate!!, 0.0001f)
        assertEquals(57, r.deltaPoints)
        val habitReview = r.habits.single()
        assertEquals(1f, habitReview.rate!!)
        assertEquals(7L, habitReview.total)
        assertEquals(3L, habitReview.previousTotal)
    }

    @Test fun totalsUseTheGoalsUnits() {
        val r = Review.week(listOf(water), mapOf(2L to mapOf(day(0) to 5, day(1) to 9, day(7) to 3)), emptyList(), day(0), day(8), MONDAY)
        assertEquals(14L, r.habits.single().total)
    }

    @Test fun emptyPeriodHasNoRate() {
        val r = Review.week(listOf(habit(created = day(10))), emptyMap(), emptyList(), day(0), day(12), MONDAY)
        assertNull(r.rate)
        assertNull(r.deltaPoints)
        assertEquals(0, r.habits.size) // the habit didn't exist that week
    }

    @Test fun monthCoversTheCalendarMonth() {
        val r = Review.month(listOf(a), mapOf(1L to logOn(0)), emptyList(), YearMonth.of(2026, 3), today = day(5), weekStart = MONDAY)
        assertEquals(31, r.days.size)
        assertEquals(HeatKind.Future, r.days.last().kind)
        // Mar 2 kept; Mar 3–6 missed (Mar 7 is today and unfinished). Mar 1 predates the habit.
        assertEquals(1f / 5, r.rate!!, 0.0001f)
    }

    @Test fun restDaysDontCountAgainstTheWeek() {
        val r = Review.week(listOf(a), mapOf(1L to logOn(0, 3)), listOf(rest(1, 2)), day(0), day(4), MONDAY)
        assertEquals(1f, r.rate!!)
    }

    @Test fun weeklyTrendEndsWithTheCurrentWeek() {
        val h = habit(id = 1, created = day(-14))
        val logs = mapOf(1L to logOn(-14, -13, -12, -11, -10, -9, -8, -7, 0))
        val t = Review.trend(listOf(h), logs, emptyList(), day(2), MONDAY, count = 4, months = false)
        assertEquals(listOf(day(-21), day(-14), day(-7), day(0)), t.map { it.start })
        assertNull(t[0].value) // before the habit existed
        assertEquals(1f, t[1].value!!)
        assertEquals(1f / 7, t[2].value!!, 0.0001f)
        assertEquals(0.5f, t[3].value!!, 0.0001f) // Mon kept, Tue missed, today pending
    }

    @Test fun habitTotalsTrendByMonth() {
        val logs = mapOf(2L to mapOf(day(0) to 5, day(1) to 3, day(-5) to 2))
        val w = habit(id = 2, created = day(-10), target = 8, goalType = GoalType.COUNT)
        val t = Review.trend(listOf(w), logs, emptyList(), day(2), MONDAY, count = 2, months = true, habit = w, totals = true)
        assertEquals(listOf(2f, 8f), t.map { it.value }) // February: 2, March: 8
    }
}
