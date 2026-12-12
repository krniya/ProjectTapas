package app.tapas.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tapas.core.time.FixedTimeSource
import app.tapas.data.backup.BackupInvalid
import app.tapas.data.backup.BackupManager
import app.tapas.data.db.TapasDatabase
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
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
class BackupTest {
    private val zone = ZoneId.of("Europe/London")
    private val clock = FixedTimeSource(LocalDateTime.parse("2026-03-02T09:00").atZone(zone).toInstant(), zone)
    private val mon = LocalDate.of(2026, 3, 2)
    private lateinit var db: TapasDatabase
    private lateinit var repo: HabitRepository
    private lateinit var settings: SettingsRepository
    private lateinit var backup: BackupManager

    @Before fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TapasDatabase::class.java).allowMainThreadQueries().build()
        repo = HabitRepository(db, clock)
        settings = SettingsRepository(context).also { it.replace(Settings()) }
        backup = BackupManager(db, settings, clock, "test")
    }

    @After fun tearDown() = db.close()

    private suspend fun fill(): Pair<Long, Long> {
        val water = repo.create(HabitDraft("Water", "Stay clear", GoalType.COUNT, "glasses", Frequency.Daily, 8, reminders = listOf(9 * 60, 15 * 60)))
        val run = repo.create(HabitDraft("Run", null, GoalType.YES_NO, null, Frequency.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY)), 1))
        repo.setValue(water, mon, 6)
        repo.setValue(run, mon, 1)
        clock.instant = clock.instant.plusSeconds(86_400)
        repo.update(water, HabitDraft("Water", "Stay clear", GoalType.COUNT, "glasses", Frequency.TimesPerWeek(5), 10, reminders = listOf(9 * 60)))
        repo.setValue(water, mon.plusDays(1), 10)
        repo.planRest(null, mon.plusDays(3), mon.plusDays(4))
        repo.planRest(run, mon.plusDays(8), mon.plusDays(8))
        repo.archive(run)
        settings.replace(Settings(weekStart = DayOfWeek.SUNDAY, theme = ThemeMode.DARK, eveningSummary = true, eveningSummaryMinute = 20 * 60))
        return water to run
    }

    private suspend fun snapshot() = listOf(
        repo.allHabits.first(),
        repo.logs.first(),
        repo.rests.first().map { Triple(it.habitId, it.start, it.end) },
        repo.reminders.first().map { it.habitId to it.minuteOfDay },
        settings.settings.first(),
    )

    @Test fun roundTripRestoresEverythingExactly() = runTest {
        fill()
        val before = snapshot()
        val text = backup.export()
        db.habitDao().deleteAll()
        db.restDao().deleteAll()
        settings.replace(Settings())
        backup.restore(backup.read(text))
        assertEquals(before, snapshot())
    }

    @Test fun summaryDescribesTheFile() = runTest {
        fill()
        val summary = backup.read(backup.export())
        assertEquals(2, summary.habits)
        assertEquals(3, summary.entries)
        assertEquals(2, summary.rests)
        assertEquals(mon, summary.firstDay)
    }

    @Test fun restoreReplacesRatherThanMerges() = runTest {
        fill()
        val text = backup.export()
        repo.create(HabitDraft("Extra", null, GoalType.YES_NO, null, Frequency.Daily, 1))
        backup.restore(backup.read(text))
        assertEquals(listOf("Water", "Run"), repo.allHabits.first().map { it.name })
    }

    private fun assertInvalid(text: String, reason: BackupInvalid.Reason) {
        try {
            backup.read(text)
            fail("expected $reason")
        } catch (e: BackupInvalid) {
            assertEquals(reason, e.reason)
        }
    }

    @Test fun rejectsFilesThatArentBackups() {
        assertInvalid("not json at all", BackupInvalid.Reason.NOT_JSON)
        assertInvalid("""{"format":"something-else","schemaVersion":1,"exportedAt":"x"}""", BackupInvalid.Reason.NOT_TAPAS)
        assertInvalid("""{"format":"tapas-backup","schemaVersion":99,"exportedAt":"x"}""", BackupInvalid.Reason.TOO_NEW)
    }

    @Test fun rejectsBrokenReferencesAndValues() = runTest {
        fill()
        val good = backup.export()
        val cases = listOf(
            good.replaceFirst("\"habitId\": 1,", "\"habitId\": 404,"),
            good.replaceFirst("\"value\": 6", "\"value\": -6"),
            good.replaceFirst("\"createdOn\": \"2026-03-02\"", "\"createdOn\": \"2026-02-30\""),
            good.replaceFirst("\"frequency\": \"DAILY\"", "\"frequency\": \"HOURLY\""),
            good.replaceFirst("\"goalType\": \"COUNT\"", "\"goalType\": \"VIBES\""),
        )
        cases.forEach { assertInvalid(it, BackupInvalid.Reason.BROKEN) }
    }

    @Test fun aRejectedFileChangesNothing() = runTest {
        fill()
        val before = snapshot()
        try {
            backup.restore(backup.read("""{"format":"tapas-backup","schemaVersion":1,"exportedAt":"x","habits":[{"id":1,"name":"","goalType":"YES_NO","createdOn":"2026-03-02","schedules":[]}]}"""))
            fail("expected BackupInvalid")
        } catch (_: BackupInvalid) {
        }
        assertEquals(before, snapshot())
    }

    @Test fun unknownExtraFieldsAreTolerated() = runTest {
        fill()
        val text = backup.export().replaceFirst("{", "{\n  \"futureField\": true,")
        assertTrue(backup.read(text).habits == 2)
    }
}
