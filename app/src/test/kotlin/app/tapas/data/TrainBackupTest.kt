package app.tapas.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tapas.core.time.FixedTimeSource
import app.tapas.data.backup.BackupManager
import app.tapas.data.db.TapasDatabase
import app.tapas.domain.train.Catalogue
import app.tapas.domain.train.Equipment
import app.tapas.domain.train.Exercise
import app.tapas.domain.train.Muscle
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TrainBackupTest {
    private val zone = ZoneId.of("Europe/London")
    private val clock = FixedTimeSource(LocalDateTime.parse("2026-03-02T09:00").atZone(zone).toInstant(), zone)
    private lateinit var db: TapasDatabase
    private lateinit var train: TrainRepository
    private lateinit var settings: SettingsRepository
    private lateinit var backup: BackupManager

    @Before fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TapasDatabase::class.java).allowMainThreadQueries().build()
        train = TrainRepository(db, clock)
        settings = SettingsRepository(context).also { it.replace(Settings()); it.replaceTrain(TrainSettings()) }
        backup = BackupManager(db, settings, clock, "test")
    }

    @After fun tearDown() = db.close()

    private suspend fun snapshot() = listOf(
        train.exercises.first(),
        train.routines.first(),
        train.workouts.first().map { it.copy(id = 0, sets = it.sets.map { s -> s.copy(id = 0) }) },
        settings.train.first(),
    )

    @Test fun catalogueIsAddedOnceAndKeepsIds() = runTest {
        train.ensureCatalogue()
        val first = train.exercises.first()
        train.ensureCatalogue()
        assertEquals(first, train.exercises.first())
        assertEquals(Catalogue.exercises.size, first.size)
    }

    @Test fun workoutsRoutinesAndOwnExercisesRoundTrip() = runTest {
        train.installStarter(Catalogue.homeCalisthenics)
        train.addExercise(Exercise(0, null, "Ring row", Equipment.BODYWEIGHT, listOf(Muscle.UPPER_BACK), bodyweightShare = 0.6f))
        val exercises = train.exercises.first().associateBy { it.id }
        val pull = train.routines.first().first { it.name == "Pull A" }
        val id = train.startWorkout(pull, "Pull A", LocalDate.of(2026, 3, 2), emptyList(), exercises)
        val w = train.workouts.first().first { it.id == id }
        w.sets.take(3).forEach { train.updateSet(id, it.copy(done = true, reps = 7, rir = 2)) }
        train.finishWorkout(train.workouts.first().first { it.id == id })
        settings.replaceTrain(TrainSettings(bodyweightKg = 72.5, equipment = setOf(Equipment.PULLUP_BAR), restSeconds = 120))

        val before = snapshot()
        assertEquals(3, train.workouts.first().single().sets.size) // unticked sets were dropped
        val text = backup.export()
        db.trainDao().deleteAllWorkouts()
        db.trainDao().deleteAllRoutines()
        db.trainDao().deleteAllExercises()
        settings.replaceTrain(TrainSettings())
        backup.restore(backup.read(text))
        assertEquals(before, snapshot())
    }

    @Test fun oldBackupsStillRestoreWithTheFullLibrary() = runTest {
        val v1 = """{"format":"tapas-backup","schemaVersion":1,"exportedAt":"2026-03-01T00:00:00Z","habits":[]}"""
        backup.restore(backup.read(v1))
        val names = train.exercises.first().map { it.key }
        assertTrue("pull_up" in names)
        assertEquals(TrainSettings(), settings.train.first())
    }
}
