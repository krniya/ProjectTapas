package app.tapas.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tapas.core.time.FixedTimeSource
import app.tapas.data.db.TapasDatabase
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HabitRepositoryTest {
    private val zone = ZoneId.of("Europe/London")
    private val clock = FixedTimeSource(LocalDateTime.parse("2026-03-02T09:00").atZone(zone).toInstant(), zone)
    private lateinit var db: TapasDatabase
    private lateinit var repo: HabitRepository

    private val mon = LocalDate.of(2026, 3, 2)

    @Before fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TapasDatabase::class.java).allowMainThreadQueries().build()
        repo = HabitRepository(db, clock)
    }

    @After fun tearDown() = db.close()

    private fun advanceDays(n: Long) {
        clock.instant = clock.instant.plusSeconds(n * 86_400)
    }

    private fun draft(name: String = "Water", target: Int = 8, frequency: Frequency = Frequency.Daily) =
        HabitDraft(name, " ", GoalType.COUNT, "glasses", frequency, target)

    @Test fun createStoresHabitWithFirstScheduleFromToday() = runTest {
        val id = repo.create(draft(name = "  Water  "))
        val habit = repo.habit(id)!!
        assertEquals("Water", habit.name)
        assertNull(habit.description) // blank becomes null
        assertEquals(mon, habit.createdOn)
        assertEquals(listOf(mon), habit.schedules.map { it.effectiveFrom })
    }

    @Test fun scheduleChangeAddsVersionFromToday() = runTest {
        val id = repo.create(draft(target = 5))
        advanceDays(3)
        repo.update(id, draft(target = 8))
        val schedules = repo.habit(id)!!.schedules
        assertEquals(listOf(5, 8), schedules.map { it.target })
        assertEquals(mon.plusDays(3), schedules.last().effectiveFrom)
    }

    @Test fun twoChangesOnTheSameDayKeepOneVersion() = runTest {
        val id = repo.create(draft(target = 5))
        advanceDays(1)
        repo.update(id, draft(target = 6))
        repo.update(id, draft(target = 7, frequency = Frequency.Weekdays(setOf(DayOfWeek.MONDAY))))
        val schedules = repo.habit(id)!!.schedules
        assertEquals(2, schedules.size)
        assertEquals(7, schedules.last().target)
        assertEquals(Frequency.Weekdays(setOf(DayOfWeek.MONDAY)), schedules.last().frequency)
    }

    @Test fun renamingDoesNotCreateAScheduleVersion() = runTest {
        val id = repo.create(draft())
        advanceDays(2)
        repo.update(id, draft(name = "Hydrate"))
        assertEquals(1, repo.habit(id)!!.schedules.size)
    }

    @Test fun adjustNeverGoesBelowZeroAndZeroRemovesTheEntry() = runTest {
        val id = repo.create(draft())
        repo.adjust(id, mon, 2)
        repo.adjust(id, mon, -5)
        assertTrue(repo.logs.first()[id].orEmpty().isEmpty())
        repo.adjust(id, mon, 3)
        assertEquals(3, repo.logs.first()[id]!![mon])
    }

    @Test fun archiveHidesFromActiveAndRestoreBringsItBackAtTheEnd() = runTest {
        val a = repo.create(draft(name = "A"))
        val b = repo.create(draft(name = "B"))
        repo.archive(a)
        assertEquals(listOf("B"), repo.activeHabits.first().map { it.name })
        assertEquals(listOf("A"), repo.archivedHabits.first().map { it.name })
        repo.unarchive(a)
        assertEquals(listOf("B", "A"), repo.activeHabits.first().map { it.name })
        assertEquals(b, repo.activeHabits.first().first().id)
    }

    @Test fun deleteRemovesEntriesToo() = runTest {
        val id = repo.create(draft())
        repo.setValue(id, mon, 4)
        repo.delete(id)
        assertNull(repo.habit(id))
        assertTrue(repo.logs.first().isEmpty())
    }

    @Test fun reorderPersists() = runTest {
        val ids = listOf(repo.create(draft(name = "A")), repo.create(draft(name = "B")), repo.create(draft(name = "C")))
        repo.reorder(ids.reversed())
        assertEquals(listOf("C", "B", "A"), repo.activeHabits.first().map { it.name })
    }

    @Test fun restCannotStartInThePast() = runTest {
        val id = repo.create(draft())
        assertEquals(false, repo.planRest(id, mon.minusDays(1), mon.plusDays(2)))
        assertEquals(false, repo.planRest(id, mon.plusDays(3), mon.plusDays(2))) // backwards
        assertTrue(repo.rests.first().isEmpty())
        assertEquals(true, repo.planRest(null, mon, mon.plusDays(2)))
        assertEquals(1, repo.rests.first().size)
    }

    @Test fun cancellingFutureRestDeletesIt() = runTest {
        repo.planRest(null, mon.plusDays(2), mon.plusDays(4))
        repo.cancelRest(repo.rests.first().single().id)
        assertTrue(repo.rests.first().isEmpty())
    }

    @Test fun endingRestInProgressKeepsThePastDays() = runTest {
        repo.planRest(null, mon, mon.plusDays(6))
        advanceDays(3)
        repo.cancelRest(repo.rests.first().single().id)
        val rest = repo.rests.first().single()
        assertEquals(mon, rest.start)
        assertEquals(mon.plusDays(2), rest.end)
    }

    @Test fun deletingAHabitRemovesItsRest() = runTest {
        val id = repo.create(draft())
        repo.planRest(id, mon, mon.plusDays(1))
        repo.delete(id)
        assertTrue(repo.rests.first().isEmpty())
    }

    @Test fun allHabitsIncludesArchived() = runTest {
        val a = repo.create(draft(name = "A"))
        repo.create(draft(name = "B"))
        repo.archive(a)
        assertEquals(listOf("A", "B"), repo.allHabits.first().map { it.name })
    }

    @Test fun weekdayMaskRoundTrips() = runTest {
        val days = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY, DayOfWeek.SUNDAY)
        val id = repo.create(draft(frequency = Frequency.Weekdays(days)))
        assertEquals(Frequency.Weekdays(days), repo.habit(id)!!.currentSchedule.frequency)
    }
}
