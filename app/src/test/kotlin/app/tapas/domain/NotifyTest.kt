package app.tapas.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek.MONDAY
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class NotifyTest {
    private val london = ZoneId.of("Europe/London")
    private fun at(local: String, zone: ZoneId = london): Instant = LocalDateTime.parse(local).atZone(zone).toInstant()

    // --- nextFire ----------------------------------------------------------------------------

    @Test fun laterTodayFiresToday() {
        assertEquals(at("2026-03-04T20:30"), ReminderRules.nextFire(20 * 60 + 30, at("2026-03-04T09:00"), london))
    }

    @Test fun pastTimeFiresTomorrow() {
        assertEquals(at("2026-03-05T07:00"), ReminderRules.nextFire(7 * 60, at("2026-03-04T09:00"), london))
    }

    @Test fun exactlyNowFiresTomorrow() {
        assertEquals(at("2026-03-05T09:00"), ReminderRules.nextFire(9 * 60, at("2026-03-04T09:00"), london))
    }

    @Test fun wallClockTimeHoldsAcrossDst() {
        // London springs forward on 29 March 2026: 07:00 is still 07:00 local the next day.
        val next = ReminderRules.nextFire(7 * 60, at("2026-03-28T08:00"), london)
        assertEquals(LocalDateTime.parse("2026-03-29T07:00"), LocalDateTime.ofInstant(next, london))
    }

    @Test fun timeInsideADstGapMovesPastTheGap() {
        // 01:30 doesn't exist in London on 29 March 2026 (01:00 → 02:00).
        val next = ReminderRules.nextFire(90, at("2026-03-28T12:00"), london)
        assertEquals(LocalDateTime.parse("2026-03-29T02:30"), LocalDateTime.ofInstant(next, london))
    }

    @Test fun followsTheCurrentTimezone() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val now = at("2026-03-04T09:00") // 18:00 in Tokyo
        assertEquals(at("2026-03-04T20:00", tokyo), ReminderRules.nextFire(20 * 60, now, tokyo))
    }

    // --- shouldRemind ------------------------------------------------------------------------

    @Test fun remindsWhenDueAndNotDone() {
        assertTrue(ReminderRules.shouldRemind(habit(), emptyMap(), emptyList(), day(0), MONDAY))
    }

    @Test fun quietWhenDone() {
        assertFalse(ReminderRules.shouldRemind(habit(), logOn(0), emptyList(), day(0), MONDAY))
    }

    @Test fun partialProgressStillReminds() {
        val h = habit(target = 8, goalType = GoalType.COUNT)
        assertTrue(ReminderRules.shouldRemind(h, mapOf(day(0) to 5), emptyList(), day(0), MONDAY))
    }

    @Test fun quietOnUnscheduledDaysAndRest() {
        assertFalse(ReminderRules.shouldRemind(habit(frequency = MonWedFri), emptyMap(), emptyList(), day(1), MONDAY))
        assertFalse(ReminderRules.shouldRemind(habit(), emptyMap(), listOf(rest(0, 0)), day(0), MONDAY))
    }

    @Test fun quietBeforeCreationAndAfterArchive() {
        assertFalse(ReminderRules.shouldRemind(habit(created = day(3)), emptyMap(), emptyList(), day(1), MONDAY))
        assertFalse(ReminderRules.shouldRemind(habit(archivedOn = day(2)), emptyMap(), emptyList(), day(2), MONDAY))
    }

    @Test fun weeklyHabitRemindsUntilTheWeekIsMet() {
        val h = habit(frequency = Frequency.TimesPerWeek(2))
        assertTrue(ReminderRules.shouldRemind(h, logOn(0), emptyList(), day(2), MONDAY))
        assertFalse(ReminderRules.shouldRemind(h, logOn(0, 1), emptyList(), day(2), MONDAY))
    }

    @Test fun summaryListsOnlyOpenDueHabits() {
        val habits = listOf(habit(id = 1), habit(id = 2), habit(id = 3, frequency = MonWedFri))
        val plan = DayPlanner.plan(habits, mapOf(1L to logOn(1)), emptyList(), day(1), day(1), MONDAY)
        assertEquals(listOf(2L), ReminderRules.openItems(plan).map { it.habit.id })
    }

    // --- Timer -------------------------------------------------------------------------------

    @Test fun elapsedIsSecondsSinceStart() {
        assertEquals(1500L, TimerRules.elapsedSeconds(at("2026-03-04T10:00"), at("2026-03-04T10:25")))
    }

    @Test fun clockSetBackNeverGivesNegativeTime() {
        assertEquals(0L, TimerRules.elapsedSeconds(at("2026-03-04T10:00"), at("2026-03-04T09:00")))
    }

    @Test fun forgottenTimerIsCapped() {
        assertEquals(12 * 3600L, TimerRules.elapsedSeconds(at("2026-03-04T10:00"), at("2026-03-06T10:00")))
    }

    @Test fun elapsedIgnoresTimezoneChanges() {
        // Instants don't care about zones: flying mid-session doesn't change the time logged.
        val start = at("2026-03-04T23:50")
        val end = start.plusSeconds(1200)
        assertEquals(1200L, TimerRules.elapsedSeconds(start, end))
    }

    @Test fun targetTimeAccountsForWhatWasAlreadyLogged() {
        val start = at("2026-03-04T10:00")
        assertEquals(at("2026-03-04T10:20"), TimerRules.targetAt(start, alreadyLoggedSeconds = 40 * 60, targetSeconds = 60 * 60))
        assertNull(TimerRules.targetAt(start, alreadyLoggedSeconds = 60 * 60, targetSeconds = 60 * 60))
    }
}
