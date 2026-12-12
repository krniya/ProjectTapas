package app.tapas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class RulesTest {

    @Test fun scheduleIsNullBeforeCreationAndFromArchiveDay() {
        val h = habit(created = day(2), archivedOn = day(5))
        assertNull(h.scheduleOn(day(1)))
        assertEquals(1, h.scheduleOn(day(2))!!.target)
        assertEquals(1, h.scheduleOn(day(4))!!.target)
        assertNull(h.scheduleOn(day(5)))
    }

    @Test fun scheduleVersionsApplyFromTheirDay() {
        val h = habit(target = 5, extraSchedules = listOf(Schedule(day(3), Frequency.Daily, 8)))
        assertEquals(5, h.scheduleOn(day(2))!!.target)
        assertEquals(8, h.scheduleOn(day(3))!!.target)
        assertEquals(8, h.scheduleOn(day(30))!!.target)
    }

    @Test fun weekdayHabitIsDueOnlyOnItsDays() {
        val h = habit(frequency = MonWedFri)
        assertTrue(h.isDueOn(day(0)))
        assertFalse(h.isDueOn(day(1)))
        assertTrue(h.isDueOn(day(4)))
        assertFalse(h.isDueOn(day(5)))
    }

    @Test fun weeklyHabitIsNeverDueOnASpecificDay() {
        assertFalse(habit(frequency = Frequency.TimesPerWeek(7)).isDueOn(day(0)))
    }

    @Test fun progressIsCappedButCompletionAllowsOvershoot() {
        val h = habit(target = 8, goalType = GoalType.COUNT)
        assertEquals(0.625f, h.progressOn(day(0), 5), 0.0001f)
        assertEquals(1f, h.progressOn(day(0), 12), 0.0001f)
        assertTrue(h.isCompleteOn(day(0), 12))
        assertFalse(h.isCompleteOn(day(0), 7))
    }

    @Test fun editWindowIsTodayPlusSevenDaysBack() {
        val today = day(10)
        assertTrue(EditWindow.isEditable(today, today))
        assertTrue(EditWindow.isEditable(day(3), today)) // 7 days back
        assertFalse(EditWindow.isEditable(day(2), today)) // 8 days back
        assertFalse(EditWindow.isEditable(day(11), today)) // tomorrow
        assertEquals(day(3), EditWindow.earliest(today))
    }

    @Test fun editWindowCrossesMonthAndYearBoundaries() {
        val newYear = LocalDate.of(2027, 1, 2)
        assertTrue(EditWindow.isEditable(LocalDate.of(2026, 12, 26), newYear))
        assertFalse(EditWindow.isEditable(LocalDate.of(2026, 12, 25), newYear))
    }

    @Test fun restCanOnlyBePlannedFromToday() {
        assertTrue(canPlanRest(day(5), today = day(5)))
        assertTrue(canPlanRest(day(6), today = day(5)))
        assertFalse(canPlanRest(day(4), today = day(5)))
    }

    @Test fun weekStartRespectsSetting() {
        val wednesday = day(2)
        assertEquals(day(0), weekStartOf(wednesday, DayOfWeek.MONDAY))
        assertEquals(day(-1), weekStartOf(wednesday, DayOfWeek.SUNDAY))
        assertEquals(day(0), weekStartOf(day(0), DayOfWeek.MONDAY))
    }
}
