package app.tapas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek

class HeatmapTest {

    // --- Per habit -------------------------------------------------------------------------

    @Test fun habitDayKinds() {
        val h = habit(created = day(1), archivedOn = day(8))
        val log = logOn(2)
        val rests = listOf(rest(3, 3))
        val today = day(5)
        assertEquals(HeatKind.Outside, Heatmap.habitDay(h, log, rests, day(0), today).kind) // before creation
        assertEquals(HeatKind.Scored, Heatmap.habitDay(h, log, rests, day(2), today).kind)
        assertEquals(1f, Heatmap.habitDay(h, log, rests, day(2), today).fraction)
        assertEquals(HeatKind.Rest, Heatmap.habitDay(h, log, rests, day(3), today).kind)
        assertEquals(0f, Heatmap.habitDay(h, log, rests, day(4), today).fraction) // missed: scored 0
        assertEquals(HeatKind.Future, Heatmap.habitDay(h, log, rests, day(6), today).kind)
        assertEquals(HeatKind.Outside, Heatmap.habitDay(h, log, rests, day(8), day(10)).kind) // archived
    }

    @Test fun partialProgressIsAFraction() {
        val h = habit(target = 8, goalType = GoalType.COUNT)
        assertEquals(0.5f, Heatmap.habitDay(h, mapOf(day(0) to 4), emptyList(), day(0), day(0)).fraction)
    }

    @Test fun offDaysAreBlankUnlessLogged() {
        val h = habit(frequency = MonWedFri)
        assertEquals(HeatKind.Outside, Heatmap.habitDay(h, emptyMap(), emptyList(), day(1), day(3)).kind)
        assertEquals(HeatKind.Scored, Heatmap.habitDay(h, logOn(1), emptyList(), day(1), day(3)).kind)
    }

    @Test fun weeklyHabitShowsOnlyLoggedDays() {
        val h = habit(frequency = Frequency.TimesPerWeek(3))
        assertEquals(HeatKind.Outside, Heatmap.habitDay(h, emptyMap(), emptyList(), day(1), day(3)).kind)
        assertEquals(HeatKind.Scored, Heatmap.habitDay(h, logOn(1), emptyList(), day(1), day(3)).kind)
    }

    @Test fun todayIsMarked() {
        assertTrue(Heatmap.habitDay(habit(), emptyMap(), emptyList(), day(2), day(2)).isToday)
    }

    // --- Overall ---------------------------------------------------------------------------

    @Test fun overallIsTheMeanOfDueHabits() {
        val a = habit(id = 1)
        val b = habit(id = 2, target = 4, goalType = GoalType.COUNT)
        val c = habit(id = 3, frequency = MonWedFri) // not due on Tuesday
        val logs = mapOf(1L to logOn(1), 2L to mapOf(day(1) to 1))
        val d = Heatmap.overallDay(listOf(a, b, c), logs, emptyList(), day(1), day(3))
        assertEquals(HeatKind.Scored, d.kind)
        assertEquals((1f + 0.25f) / 2, d.fraction, 0.0001f)
    }

    @Test fun restingHabitsAreLeftOutOfTheMean() {
        val a = habit(id = 1)
        val b = habit(id = 2)
        val d = Heatmap.overallDay(listOf(a, b), mapOf(1L to logOn(0)), listOf(rest(0, 0, habitId = 2)), day(0), day(1))
        assertEquals(1f, d.fraction)
    }

    @Test fun allRestingMakesARestDay() {
        val d = Heatmap.overallDay(listOf(habit(id = 1), habit(id = 2)), emptyMap(), listOf(rest(0, 0)), day(0), day(1))
        assertEquals(HeatKind.Rest, d.kind)
    }

    @Test fun weeklyHabitOnlyHelps() {
        val daily = habit(id = 1)
        val weekly = habit(id = 2, frequency = Frequency.TimesPerWeek(3))
        // Weekly not logged: day judged on the daily habit alone.
        assertEquals(1f, Heatmap.overallDay(listOf(daily, weekly), mapOf(1L to logOn(0)), emptyList(), day(0), day(1)).fraction)
        // Weekly logged, daily missed: 50%.
        assertEquals(0.5f, Heatmap.overallDay(listOf(daily, weekly), mapOf(2L to logOn(0)), emptyList(), day(0), day(1)).fraction)
    }

    @Test fun nothingDueIsBlankAndFutureIsFuture() {
        val mwf = habit(frequency = MonWedFri)
        assertEquals(HeatKind.Outside, Heatmap.overallDay(listOf(mwf), emptyMap(), emptyList(), day(1), day(3)).kind)
        assertEquals(HeatKind.Future, Heatmap.overallDay(listOf(mwf), emptyMap(), emptyList(), day(4), day(3)).kind)
        assertEquals(HeatKind.Outside, Heatmap.overallDay(emptyList(), emptyMap(), emptyList(), day(1), day(3)).kind)
    }

    @Test fun archivedHabitsStillCountInThePast() {
        val archived = habit(id = 1, archivedOn = day(5))
        assertEquals(1f, Heatmap.overallDay(listOf(archived), mapOf(1L to logOn(2)), emptyList(), day(2), day(9)).fraction)
        assertEquals(HeatKind.Outside, Heatmap.overallDay(listOf(archived), emptyMap(), emptyList(), day(6), day(9)).kind)
    }

    // --- Week layout -----------------------------------------------------------------------

    @Test fun weeksAlignToMondayAndPadOutsideTheRange() {
        // Wednesday to the following Tuesday.
        val weeks = Heatmap.weeks(day(2), day(8), DayOfWeek.MONDAY) { HeatDay(it, HeatKind.Scored) }
        assertEquals(2, weeks.size)
        assertEquals(day(0), weeks[0].start)
        assertNull(weeks[0].days[0])
        assertNull(weeks[0].days[1])
        assertEquals(day(2), weeks[0].days[2]!!.date)
        assertEquals(day(8), weeks[1].days[1]!!.date)
        assertNull(weeks[1].days[2])
    }

    @Test fun weeksAlignToSundayWhenSet() {
        val weeks = Heatmap.weeks(day(0), day(6), DayOfWeek.SUNDAY) { HeatDay(it, HeatKind.Scored) }
        assertEquals(2, weeks.size)
        assertEquals(day(-1), weeks[0].start)
        assertNull(weeks[0].days[0])
        assertEquals(day(6), weeks[1].days[0]!!.date)
    }

    @Test fun recentRangeEndsWithTheCurrentWeek() {
        val (from, to) = Heatmap.recentRange(day(9), DayOfWeek.MONDAY, 16) // Wednesday of week 2
        assertEquals(day(7).minusWeeks(15), from)
        assertEquals(day(13), to)
        assertEquals(16, Heatmap.weeks(from, to, DayOfWeek.MONDAY) { HeatDay(it, HeatKind.Scored) }.size)
    }

    @Test fun yearAcrossAWeekBoundaryHas53Columns() {
        // 2026 starts on a Thursday, so Jan 1 – Dec 31 spans 53 Monday-start weeks.
        val weeks = Heatmap.weeks(java.time.LocalDate.of(2026, 1, 1), java.time.LocalDate.of(2026, 12, 31), DayOfWeek.MONDAY) {
            HeatDay(it, HeatKind.Scored)
        }
        assertEquals(53, weeks.size)
        assertEquals(365, weeks.sumOf { w -> w.days.count { it != null } })
    }
}
