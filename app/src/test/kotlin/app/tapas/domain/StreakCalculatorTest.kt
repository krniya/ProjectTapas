package app.tapas.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.DayOfWeek.MONDAY
import java.time.LocalDate

class StreakCalculatorTest {

    private fun streak(
        habit: Habit,
        log: HabitLog,
        today: LocalDate,
        rests: List<RestPeriod> = emptyList(),
        weekStart: DayOfWeek = MONDAY,
    ) = StreakCalculator.calculate(habit, log, rests, today, weekStart)

    // --- Daily -------------------------------------------------------------------------

    @Test fun noHistoryMeansNoStreak() {
        assertEquals(Streak(0, 0, StreakUnit.DAYS), streak(habit(), emptyMap(), today = MON))
    }

    @Test fun consecutiveDaysBuildAStreak() {
        val s = streak(habit(), logOn(0, 1, 2, 3), today = day(3))
        assertEquals(4, s.current)
        assertEquals(4, s.best)
    }

    @Test fun todayIsPendingUntilItEnds() {
        // Done Mon–Wed, nothing yet on Thursday (today): the streak is still 3, not 0.
        val s = streak(habit(), logOn(0, 1, 2), today = day(3))
        assertEquals(3, s.current)
    }

    @Test fun aMissedDayBreaksTheStreak() {
        // Missed Tuesday; Wed and Thu done.
        val s = streak(habit(), logOn(0, 2, 3), today = day(3))
        assertEquals(2, s.current)
        assertEquals(2, s.best)
    }

    @Test fun missingYesterdayResetsEvenIfTodayIsPending() {
        val s = streak(habit(), logOn(0, 1), today = day(3))
        assertEquals(0, s.current)
        assertEquals(2, s.best)
    }

    @Test fun manyMissedDaysThenRestartKeepsBestFromBefore() {
        val s = streak(habit(), logOn(0, 1, 2, 3, 4, 10, 11), today = day(11))
        assertEquals(2, s.current)
        assertEquals(5, s.best)
    }

    @Test fun numberTargetNeedsTheFullAmount() {
        val h = habit(target = 8, goalType = GoalType.COUNT)
        val log = mapOf(day(0) to 8, day(1) to 7, day(2) to 12)
        val s = streak(h, log, today = day(2))
        assertEquals(1, s.current) // Tuesday's 7 of 8 broke it; Wednesday's overshoot counts
    }

    // --- Weekdays ------------------------------------------------------------------------

    @Test fun daysNotScheduledAreSkipped() {
        // Mon/Wed/Fri habit done on Mon, Wed, Fri, and Mon of next week: 4, with Tue/Thu/weekend ignored.
        val s = streak(habit(frequency = MonWedFri), logOn(0, 2, 4, 7), today = day(8))
        assertEquals(4, s.current)
    }

    @Test fun missingAScheduledWeekdayBreaks() {
        val s = streak(habit(frequency = MonWedFri), logOn(0, 4, 7), today = day(7))
        assertEquals(2, s.current)
    }

    @Test fun doingItOnAnUnscheduledDayDoesNotCount() {
        val s = streak(habit(frequency = MonWedFri), logOn(0, 1, 2), today = day(2))
        assertEquals(2, s.current)
    }

    // --- Rest days -----------------------------------------------------------------------

    @Test fun restDaysNeitherBreakNorExtend() {
        // Done Mon, rest Tue–Wed, done Thu: streak 2.
        val s = streak(habit(), logOn(0, 3), today = day(3), rests = listOf(rest(1, 2)))
        assertEquals(2, s.current)
    }

    @Test fun restForAnotherHabitDoesNotProtectThisOne() {
        val s = streak(habit(id = 1), logOn(0, 3), today = day(3), rests = listOf(rest(1, 2, habitId = 2)))
        assertEquals(1, s.current)
    }

    @Test fun restAtTheStartOfHistory() {
        val s = streak(habit(), logOn(2, 3), today = day(3), rests = listOf(rest(0, 1)))
        assertEquals(2, s.current)
    }

    @Test fun restThatCoversTodayKeepsTheStreakAlive() {
        val s = streak(habit(), logOn(0, 1, 2), today = day(3), rests = listOf(rest(3, 5)))
        assertEquals(3, s.current)
    }

    // --- Schedule changes ----------------------------------------------------------------

    @Test fun targetIncreaseOnlyAppliesFromItsDay() {
        // 5 a day for Mon–Wed, then 8 a day from Thursday.
        val h = habit(target = 5, goalType = GoalType.COUNT, extraSchedules = listOf(Schedule(day(3), Frequency.Daily, 8)))
        val log = mapOf(day(0) to 5, day(1) to 5, day(2) to 5, day(3) to 8)
        assertEquals(4, streak(h, log, today = day(3)).current)
    }

    @Test fun oldTargetNoLongerCountsAfterAnIncrease() {
        val h = habit(target = 5, goalType = GoalType.COUNT, extraSchedules = listOf(Schedule(day(3), Frequency.Daily, 8)))
        val log = mapOf(day(0) to 5, day(1) to 5, day(2) to 5, day(3) to 5)
        val s = streak(h, log, today = day(4))
        assertEquals(0, s.current) // Thursday's 5 was short of the new 8
        assertEquals(3, s.best)
    }

    @Test fun changingFromDailyToWeekdaysKeepsTheStreak() {
        val h = habit(extraSchedules = listOf(Schedule(day(7), MonWedFri, 1)))
        // Daily Mon–Sun of week 1, then Mon and Wed of week 2.
        val s = streak(h, logOn(0, 1, 2, 3, 4, 5, 6, 7, 9), today = day(9))
        assertEquals(9, s.current)
    }

    @Test fun switchingBetweenDailyAndWeeklyStartsAfresh() {
        val h = habit(extraSchedules = listOf(Schedule(day(7), Frequency.TimesPerWeek(3), 1)))
        val s = streak(h, logOn(0, 1, 2, 3, 4, 5, 6, 7, 8, 9), today = day(9))
        assertEquals(StreakUnit.WEEKS, s.unit)
        assertEquals(1, s.current) // only the new weekly era counts
    }

    // --- Times per week ------------------------------------------------------------------

    @Test fun weeklyHabitCountsWeeksThatMetTheTarget() {
        val h = habit(frequency = Frequency.TimesPerWeek(3))
        // Week 1: 3 days, week 2: 3 days, week 3 (current): 1 day so far.
        val s = streak(h, logOn(0, 2, 4, 7, 8, 9, 14), today = day(15))
        assertEquals(StreakUnit.WEEKS, s.unit)
        assertEquals(2, s.current) // current week pending
    }

    @Test fun weeklyHabitFallingShortBreaks() {
        val h = habit(frequency = Frequency.TimesPerWeek(3))
        val s = streak(h, logOn(0, 2, 4, 7, 14, 15, 16), today = day(16))
        assertEquals(1, s.current) // week 2 had only 1 of 3; week 3 already met
        assertEquals(1, s.best)
    }

    @Test fun weekCreatedMidweekNeedsAProportionalShare() {
        // Created Thursday: 4 of 7 days available → floor(3 × 4/7) = 1 needed.
        val h = habit(created = day(3), frequency = Frequency.TimesPerWeek(3))
        val s = streak(h, logOn(5), today = day(7))
        assertEquals(1, s.current)
    }

    @Test fun restDaysLowerTheWeeklyRequirement() {
        // 5 rest days leave 2 available → floor(3 × 2/7) = 0 needed: the week is neutral.
        val h = habit(frequency = Frequency.TimesPerWeek(3))
        val s = streak(h, logOn(7, 8, 9), today = day(9), rests = listOf(rest(0, 4)))
        assertEquals(1, s.current)
    }

    @Test fun weekStartSettingChangesWhichDaysGroupTogether() {
        // Twice a week, done on Sunday (day 6) and Monday (day 7); today is that Monday.
        val h = habit(frequency = Frequency.TimesPerWeek(2))
        val log = logOn(6, 7)
        // Monday-start: Sunday closes a week with only 1 of 2 → broken; this week is pending at 1.
        assertEquals(0, streak(h, log, today = day(7), weekStart = MONDAY).current)
        // Sunday-start: Sunday and Monday share the current week → met.
        assertEquals(1, streak(h, log, today = day(7), weekStart = DayOfWeek.SUNDAY).current)
    }

    // --- Archive, timezones and midnight -------------------------------------------------

    @Test fun archivedHabitFreezesAtItsLastDay() {
        val h = habit(archivedOn = day(3))
        val s = streak(h, logOn(0, 1, 2), today = day(10))
        assertEquals(3, s.current)
    }

    @Test fun entriesAfterTodayAreIgnoredAfterTravellingWest() {
        // Logged "Thursday" in Tokyo, flew to London where it's still Wednesday.
        val s = streak(habit(), logOn(0, 1, 2, 3), today = day(2))
        assertEquals(3, s.current)
        assertEquals(3, s.best)
    }

    @Test fun travellingEastSkipsADayButOnlyTodayIsPending() {
        // Done Mon, Tue. Flew east overnight and "today" jumped from Tue to Thu:
        // Wednesday was a real due day that wasn't logged, so it breaks.
        val s = streak(habit(), logOn(0, 1), today = day(3))
        assertEquals(0, s.current)
    }

    @Test fun justAfterMidnightYesterdayStillCounts() {
        // At 00:01 on Thursday nothing is logged yet; Mon–Wed are intact.
        assertEquals(3, streak(habit(), logOn(0, 1, 2), today = day(3)).current)
    }
}
