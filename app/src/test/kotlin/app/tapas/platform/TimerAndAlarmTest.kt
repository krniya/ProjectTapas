package app.tapas.platform

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tapas.core.time.FixedTimeSource
import app.tapas.data.HabitDraft
import app.tapas.data.HabitRepository
import app.tapas.data.Reminder
import app.tapas.data.TimerStore
import app.tapas.data.db.TapasDatabase
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TimerAndAlarmTest {
    private val zone = ZoneId.of("Europe/London")
    private val clock = FixedTimeSource(LocalDateTime.parse("2026-03-02T23:40").atZone(zone).toInstant(), zone)
    private val mon = LocalDate.of(2026, 3, 2)
    private lateinit var context: Context
    private lateinit var db: TapasDatabase
    private lateinit var repo: HabitRepository
    private lateinit var store: TimerStore
    private lateinit var scheduler: AlarmScheduler
    private lateinit var timer: TimerController

    @Before fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, TapasDatabase::class.java).allowMainThreadQueries().build()
        repo = HabitRepository(db, clock)
        store = TimerStore(context).also { it.clear() }
        scheduler = AlarmScheduler(context, clock)
        timer = TimerController(store, repo, clock, Notifier(context), scheduler)
    }

    @After fun tearDown() = db.close()

    private suspend fun study() = repo.create(HabitDraft("Study", null, GoalType.DURATION, null, Frequency.Daily, 3600))

    private fun advanceMinutes(m: Long) {
        clock.instant = clock.instant.plusSeconds(m * 60)
    }

    @Test fun pauseSavesElapsedTimeAndClearsTheTimer() = runTest {
        val id = study()
        timer.start(id)
        advanceMinutes(15)
        assertEquals(900L, timer.pause())
        assertEquals(900, repo.value(id, mon))
        assertNull(store.current())
    }

    @Test fun sessionPastMidnightCountsForTheDayItStarted() = runTest {
        val id = study()
        timer.start(id) // 23:40 Monday
        advanceMinutes(45) // 00:25 Tuesday
        timer.pause()
        assertEquals(45 * 60, repo.value(id, mon))
        assertEquals(0, repo.value(id, mon.plusDays(1)))
    }

    @Test fun sessionsAddUp() = runTest {
        val id = study()
        timer.start(id); advanceMinutes(10); timer.pause()
        timer.start(id); advanceMinutes(5); timer.pause()
        assertEquals(15 * 60, repo.value(id, mon))
    }

    @Test fun startingAnotherTimerSavesTheFirst() = runTest {
        val a = study()
        val b = repo.create(HabitDraft("Practice", null, GoalType.DURATION, null, Frequency.Daily, 1800))
        timer.start(a)
        advanceMinutes(20)
        assertEquals(1200L, timer.start(b))
        assertEquals(1200, repo.value(a, mon))
        assertEquals(b, store.current()!!.habitId)
    }

    @Test fun nonDurationHabitsCannotTime() = runTest {
        val yes = repo.create(HabitDraft("Meditate", null, GoalType.YES_NO, null, Frequency.Daily, 1))
        timer.start(yes)
        assertNull(store.current())
    }

    @Test fun pauseWithNothingRunningIsHarmless() = runTest {
        assertEquals(0L, timer.pause())
    }

    @Test fun targetAlarmIsSetForWhenTheGoalWillBeReached() = runTest {
        val id = study()
        repo.setValue(id, mon, 40 * 60) // 40 of 60 already done
        timer.start(id)
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        // Only look at the timer's own alarm: the app may also have reminders or a summary scheduled.
        fun timerAlarms() = alarms.scheduledAlarms.filter { a -> a.operation?.let { shadowOf(it).savedIntent.action } == AlarmReceiver.ACTION_TIMER_TARGET }
        val next = timerAlarms().single()
        assertEquals(clock.instant.plusSeconds(20 * 60).toEpochMilli(), next.triggerAtTime)
        timer.pause()
        assertEquals(0, timerAlarms().size)
    }

    @Test fun remindersAndSummaryAreScheduledAtTheirNextWallClockTime() = runTest {
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        alarms.scheduledAlarms.toList().forEach { a -> a.operation?.let { context.getSystemService(AlarmManager::class.java).cancel(it) } }
        scheduler.syncAll(listOf(Reminder(1, 10, 8 * 60), Reminder(2, 99, 9 * 60)), activeHabitIds = setOf(10L), summaryMinute = 21 * 60)
        val times = alarms.scheduledAlarms.map { it.triggerAtTime }.sorted()
        // 08:00 Tuesday for the reminder (it's already 23:40 Monday) and 21:00 Tuesday for the summary;
        // the reminder of an inactive habit (99) is skipped.
        assertEquals(
            listOf(
                LocalDateTime.parse("2026-03-03T08:00").atZone(zone).toInstant().toEpochMilli(),
                LocalDateTime.parse("2026-03-03T21:00").atZone(zone).toInstant().toEpochMilli(),
            ),
            times,
        )
        scheduler.scheduleSummary(null)
        assertEquals(1, alarms.scheduledAlarms.size)
    }

    @Test fun rescheduleReplacesRatherThanStacks() = runTest {
        val alarms = shadowOf(context.getSystemService(AlarmManager::class.java))
        alarms.scheduledAlarms.toList().forEach { a -> a.operation?.let { context.getSystemService(AlarmManager::class.java).cancel(it) } }
        repeat(3) { scheduler.scheduleReminder(Reminder(5, 10, 7 * 60)) }
        assertEquals(1, alarms.scheduledAlarms.size)
    }

    @Test fun remindersAreStoredWithTheHabit() = runTest {
        val id = repo.create(HabitDraft("Water", null, GoalType.COUNT, "glasses", Frequency.Daily, 8, reminders = listOf(20 * 60, 8 * 60, 8 * 60)))
        assertEquals(listOf(8 * 60, 20 * 60), repo.reminderMinutes(id))
        repo.update(id, HabitDraft("Water", null, GoalType.COUNT, "glasses", Frequency.Daily, 8, reminders = listOf(12 * 60)))
        assertEquals(listOf(12 * 60), repo.reminders.first().map { it.minuteOfDay })
        repo.delete(id)
        assertEquals(0, repo.reminders.first().size)
    }
}
