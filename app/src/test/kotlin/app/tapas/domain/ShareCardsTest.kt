package app.tapas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.MONDAY

class ShareCardsTest {

    // --- Streak start ------------------------------------------------------------------

    @Test fun startIsTheFirstDayOfTheRun() {
        // Missed Tuesday, kept Wednesday to Friday.
        assertEquals(day(2), ShareCards.streakStart(habit(), logOn(0, 2, 3, 4), emptyList(), today = day(4)))
    }

    @Test fun unfinishedTodayIsPending() {
        // Kept Monday to Wednesday; Thursday (today) not done yet.
        assertEquals(day(0), ShareCards.streakStart(habit(), logOn(0, 1, 2), emptyList(), today = day(3)))
    }

    @Test fun restDaysDontEndTheRun() {
        val start = ShareCards.streakStart(habit(), logOn(0, 1, 4), listOf(rest(2, 3)), today = day(4))
        assertEquals(day(0), start)
    }

    @Test fun offDaysAreSteppedOver() {
        // Mon, Wed, Fri habit; a partial value logged on the Tuesday off day is ignored.
        val log = logOn(0, 2, 4) + (day(1) to 0)
        val start = ShareCards.streakStart(habit(frequency = MonWedFri), log, emptyList(), today = day(4))
        assertEquals(day(0), start)
    }

    @Test fun noRunHasNoStart() {
        assertNull(ShareCards.streakStart(habit(), logOn(0), emptyList(), today = day(3)))
    }

    @Test fun weeklyHabitsHaveNoStartDate() {
        val h = habit(frequency = Frequency.TimesPerWeek(3))
        assertNull(ShareCards.streakStart(h, logOn(0, 1, 2), emptyList(), today = day(3)))
    }

    @Test fun startAgreesWithTheStreakLength() {
        val log = logOn(*(0..29).toList().toIntArray())
        val today = day(29)
        val card = ShareCards.streak(habit(), log, emptyList(), today, MONDAY)
        assertEquals(30, card.count)
        assertEquals(today.minusDays(29), card.since)
        assertEquals(ShareCards.STREAK_WEEKS, card.weeks.size)
    }

    // --- Milestones --------------------------------------------------------------------

    @Test fun latestMilestoneIsTheHighestReached() {
        assertEquals(21, Milestones.latest(Streak(29, 29, StreakUnit.DAYS)))
        assertEquals(108, Milestones.latest(Streak(108, 108, StreakUnit.DAYS)))
        assertNull(Milestones.latest(Streak(6, 6, StreakUnit.DAYS)))
        assertEquals(12, Milestones.latest(Streak(13, 13, StreakUnit.WEEKS)))
    }

    @Test fun reachedExactlyOnlyOnTheDay() {
        assertTrue(Milestones.reachedExactly(Streak(108, 108, StreakUnit.DAYS)))
        assertFalse(Milestones.reachedExactly(Streak(109, 109, StreakUnit.DAYS)))
    }

    @Test fun milestoneCardShowsTheRunAndTheMilestoneItPassed() {
        val early = ShareCards.milestone(habit(), logOn(0, 1, 2), emptyList(), today = day(2), MONDAY)
        assertEquals(3, early.count)
        assertNull(early.reached)
        val later = ShareCards.milestone(habit(), logOn(*(0..9).toList().toIntArray()), emptyList(), today = day(9), MONDAY)
        assertEquals(10, later.count)
        assertEquals(7, later.reached)
        assertEquals(day(0), later.since)
    }

    // --- Week --------------------------------------------------------------------------

    @Test fun weekCountsKeptAndDueDays() {
        // Wednesday. Habit 1 kept Mon and Tue, missed nothing yet today.
        // Habit 2 kept Monday, missed Tuesday, kept today.
        val h1 = habit(id = 1)
        val h2 = habit(id = 2)
        val logs = mapOf(1L to logOn(0, 1), 2L to logOn(0, 2))
        val card = ShareCards.week(listOf(h1, h2), logs, emptyList(), today = day(2), MONDAY)
        assertEquals(MON, card.weekStart)
        assertEquals(4, card.kept)
        // Habit 1 today is pending and not counted; habit 2 today is kept and counted.
        assertEquals(5, card.due)
        assertEquals(listOf("Habit 1", "Habit 2"), card.rows.map { it.name })
        assertEquals(HeatKind.Future, card.rows[0].days[3]?.kind)
    }

    @Test fun weekLeavesRestOutOfTheCount() {
        val card = ShareCards.week(listOf(habit()), mapOf(1L to logOn(0)), listOf(rest(1, 1)), today = day(1), MONDAY)
        assertEquals(1, card.kept)
        assertEquals(1, card.due)
    }
}
