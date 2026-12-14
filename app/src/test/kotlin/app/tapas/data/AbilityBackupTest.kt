package app.tapas.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tapas.core.time.FixedTimeSource
import app.tapas.data.backup.BackupManager
import app.tapas.data.db.TapasDatabase
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import app.tapas.domain.abilities.Ability
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AbilityBackupTest {
    private val zone = ZoneId.of("Europe/London")
    private val clock = FixedTimeSource(LocalDateTime.parse("2026-03-02T09:00").atZone(zone).toInstant(), zone)
    private lateinit var db: TapasDatabase
    private lateinit var repo: HabitRepository
    private lateinit var backup: BackupManager

    @Before fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TapasDatabase::class.java).allowMainThreadQueries().build()
        repo = HabitRepository(db, clock)
        val settings = SettingsRepository(context).also { it.replace(Settings()); it.replaceTrain(TrainSettings()) }
        backup = BackupManager(db, settings, clock, "test")
    }

    @After fun tearDown() = db.close()

    private fun draft(name: String, abilities: Set<Ability>) = HabitDraft(name, null, GoalType.YES_NO, null, Frequency.Daily, 1, abilities = abilities)

    @Test fun abilitiesSaveAndAChosenEmptySetStaysEmpty() = runTest {
        val run = repo.create(draft("Run", setOf(Ability.ENDURANCE, Ability.VITALITY)))
        val call = repo.create(draft("Call mum", emptySet()))
        val tags = repo.abilities.first()
        assertEquals(setOf(Ability.ENDURANCE, Ability.VITALITY), tags[run])
        // Saved empty on purpose: present in the map, so no name-based guess replaces it.
        assertEquals(emptySet<Ability>(), tags[call])
        assertEquals(emptySet<Ability>(), repo.abilitiesOf(call))
    }

    @Test fun abilitiesRoundTripThroughABackup() = runTest {
        val run = repo.create(draft("Run", setOf(Ability.ENDURANCE)))
        val call = repo.create(draft("Call mum", emptySet()))
        val before = repo.abilities.first()
        val text = backup.export()
        db.habitDao().deleteAll()
        backup.restore(backup.read(text))
        assertEquals(before, repo.abilities.first())
        assertEquals(setOf(Ability.ENDURANCE), repo.abilities.first()[run])
        assertEquals(emptySet<Ability>(), repo.abilities.first()[call])
    }

    @Test fun habitsFromOlderBackupsHaveNoTagsSoTheGuessApplies() = runTest {
        val v2 = """{"format":"tapas-backup","schemaVersion":2,"exportedAt":"2026-03-01T00:00:00Z",
            "habits":[{"id":1,"name":"Meditate","goalType":"YES_NO","createdOn":"2026-03-01",
            "schedules":[{"effectiveFrom":"2026-03-01","frequency":"DAILY","target":1}]}]}"""
        backup.restore(backup.read(v2))
        assertNull(repo.abilities.first()[1L])
    }
}
