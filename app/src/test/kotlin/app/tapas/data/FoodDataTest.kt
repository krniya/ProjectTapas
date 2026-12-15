package app.tapas.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.tapas.core.time.FixedTimeSource
import app.tapas.data.backup.BackupInvalid
import app.tapas.data.backup.BackupManager
import app.tapas.data.db.TapasDatabase
import app.tapas.domain.food.Activity
import app.tapas.domain.food.Diet
import app.tapas.domain.food.FoodProfile
import app.tapas.domain.food.Goal
import app.tapas.domain.food.Meal
import app.tapas.domain.food.Nutrients
import app.tapas.domain.food.Portion
import app.tapas.domain.food.RecipeItem
import app.tapas.domain.food.Recipes
import app.tapas.domain.food.Serving
import app.tapas.domain.food.Sex
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class FoodDataTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private val clock = FixedTimeSource(LocalDateTime.parse("2026-12-15T09:00").atZone(zone).toInstant(), zone)
    private val today = LocalDate.of(2026, 12, 15)
    private lateinit var db: TapasDatabase
    private lateinit var food: FoodRepository
    private lateinit var settings: SettingsRepository
    private lateinit var backup: BackupManager

    @Before fun setUp() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TapasDatabase::class.java).allowMainThreadQueries().build()
        settings = SettingsRepository(context).also { it.replace(Settings()); it.replaceTrain(TrainSettings()); it.setFoodProfile(null) }
        food = FoodRepository(db, settings) { File("src/main/assets/food/foods.json").readText() }
        backup = BackupManager(db, settings, clock, "test")
    }

    @After fun tearDown() = db.close()

    @Test fun theShippedLibraryIsSound() = runTest {
        val lib = food.library()
        assertTrue(lib.foods.size >= 1200)
        assertEquals(lib.foods.size, lib.foods.map { it.ref }.toSet().size)
        assertEquals("two foods share a name", emptyList<String>(), lib.foods.groupBy { it.name }.filter { it.value.size > 1 }.keys.toList())
        for (f in lib.foods) {
            assertTrue(f.name, f.portions.isNotEmpty() && f.portions.all { it.grams > 0 })
            assertTrue(f.name, f.per100.kcal in 0.0..900.0 && f.per100.protein in 0.0..90.0)
        }
        // Every meal has something to suggest for a vegetarian.
        for (m in Meal.entries) assertTrue("$m", lib.ideas.any { m in it.meals && Diet.VEG.accepts(it.diet) })
        val dal = lib.foods.first { it.ref == "b:dal_tadka" }
        assertEquals(145.0, Serving.of(dal, dal.portions.first { it.name == "katori" }, 1.0).nutrients.kcal, 5.0)
    }

    private suspend fun fill() {
        val lib = food.library().foods.associateBy { it.ref }
        val dal = lib.getValue("b:dal_tadka")
        val rice = lib.getValue("b:rice")
        val servings = listOf(Serving.of(dal, dal.portions[0], 1.5), Serving.of(rice, rice.portions[0], 1.0))
        food.log(today, Meal.LUNCH, servings)
        food.log(today, Meal.SNACKS, listOf(Serving(null, "Cake at work", "quick add", 1.0, 0.0, Nutrients(250.0))))
        food.saveMeal("My lunch", servings)
        val items = listOf(dal to 300.0, rice to 200.0)
        food.saveFood(
            0, "Dal chawal", Recipes.diet(items.map { it.first }), Recipes.per100(items, 500.0), Portion("bowl", 250.0),
            cookedGrams = 500.0, items = items.map { RecipeItem(it.first.ref, it.second) },
        )
        food.logWeight(today.minusDays(1), 72.4)
        food.logWeight(today, 72.0)
        settings.setFoodProfile(FoodProfile(Goal.LOSE, Sex.MALE, 1998, 174, Activity.MODERATE, 68.0, 0.4, Diet.EGG))
    }

    private suspend fun snapshot(): List<Any?> {
        val own = food.foods.first().filter { it.own }
        return listOf(
            food.entries.first().map { Triple(it.date, it.meal, it.serving) },
            food.meals.first().map { it.name to it.servings },
            own.map { food.own(it.ref.removePrefix("c:").toLong()) },
            food.weights.first(),
            settings.foodProfile.first(),
        )
    }

    @Test fun everythingRoundTripsThroughABackup() = runTest {
        fill()
        val before = snapshot()
        val text = backup.export()
        db.clearAllTables()
        settings.setFoodProfile(null)
        backup.restore(backup.read(text))
        assertEquals(before, snapshot())
        assertEquals(72.0, settings.train.first().bodyweightKg!!, 1e-9)
    }

    @Test fun editingAFoodLeavesPastDaysAlone() = runTest {
        val portion = Portion("bar", 40.0)
        val id = food.saveFood(0, "Protein bar", Diet.VEG, Nutrients(400.0, 30.0), portion)
        val bar = food.foods.first().first { it.ref == "c:$id" }
        food.log(today, Meal.SNACKS, listOf(Serving.of(bar, portion, 1.0)))
        assertEquals(id, food.saveFood(id, "Protein bar", Diet.VEG, Nutrients(500.0, 20.0), portion))
        assertEquals(160.0, food.entries.first().single().serving.nutrients.kcal, 1e-9)
        assertEquals(500.0, food.foods.first().single { it.own }.per100.kcal, 1e-9)
        food.archiveFood(id)
        assertTrue(food.foods.first().none { it.own })
        assertEquals(1, food.entries.first().size)
    }

    @Test fun oneWeightADayAndTheLatestIsTheBodyweight() = runTest {
        food.logWeight(today, 72.0)
        food.logWeight(today, 71.5)
        food.logWeight(today.minusDays(5), 73.0)
        assertEquals(listOf(73.0, 71.5), food.weights.first().map { it.kg })
        assertEquals(71.5, settings.train.first().bodyweightKg!!, 1e-9)
    }

    @Test fun filesFromBeforeFoodStillRestore() = runTest {
        backup.restore(backup.read("""{"format":"tapas-backup","schemaVersion":3,"exportedAt":"2026-12-01T00:00:00Z","habits":[]}"""))
        assertTrue(food.entries.first().isEmpty())
        assertNull(settings.foodProfile.first())
    }

    @Test fun brokenFoodIsRefused() {
        val bad = """{"format":"tapas-backup","schemaVersion":4,"exportedAt":"2026-12-01T00:00:00Z","food":{"weights":[{"date":"2026-12-01","kg":7}]}}"""
        assertThrows(BackupInvalid::class.java) { backup.read(bad) }
    }
}
