package app.tapas.data

import androidx.room.withTransaction
import app.tapas.data.db.FoodEntity
import app.tapas.data.db.FoodEntryEntity
import app.tapas.data.db.RecipeItemEntity
import app.tapas.data.db.SavedMealEntity
import app.tapas.data.db.SavedMealItemEntity
import app.tapas.data.db.ServingColumns
import app.tapas.data.db.TapasDatabase
import app.tapas.data.db.WeightEntryEntity
import app.tapas.data.food.FoodLibrary
import app.tapas.domain.food.Diet
import app.tapas.domain.food.Food
import app.tapas.domain.food.FoodEntry
import app.tapas.domain.food.Meal
import app.tapas.domain.food.Nutrients
import app.tapas.domain.food.Portion
import app.tapas.domain.food.RecipeItem
import app.tapas.domain.food.SavedMeal
import app.tapas.domain.food.Serving
import app.tapas.domain.food.WeightEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

private fun LocalDate.day() = toEpochDay().toInt()
private fun Int.date(): LocalDate = LocalDate.ofEpochDay(toLong())

fun ServingColumns.toDomain() = Serving(ref, name, portion, quantity, grams, Nutrients(kcal, protein, carbs, fat, fibre))

fun Serving.toColumns() = ServingColumns(
    ref, name, portion, quantity, grams,
    nutrients.kcal, nutrients.protein, nutrients.carbs, nutrients.fat, nutrients.fibre,
)

fun FoodEntity.toDomain() = Food(
    ref = "c:$id",
    name = name,
    diet = runCatching { Diet.valueOf(diet) }.getOrDefault(Diet.ANY),
    group = "own",
    per100 = Nutrients(kcal, protein, carbs, fat, fibre),
    portions = listOf(Portion(portionName, portionGrams)),
    recipe = cookedGrams != null,
)

/** One of the person's own foods, ready to edit. */
data class OwnFood(val food: Food, val cookedGrams: Double?, val items: List<RecipeItem>)

/** The food diary, the person's own foods and recipes, saved meals and weights (SPEC §9.4). */
class FoodRepository(
    private val db: TapasDatabase,
    private val settings: SettingsRepository,
    private val readLibrary: () -> String,
) {
    private val dao = db.foodDao()
    private val lock = Mutex()
    private var loaded: FoodLibrary? = null

    /** Parsed once, off the main thread. */
    suspend fun library(): FoodLibrary = loaded ?: lock.withLock {
        loaded ?: withContext(Dispatchers.IO) { FoodLibrary.parse(readLibrary()) }.also { loaded = it }
    }

    /** Every food that can be logged: the person's own first, then the built-in ones. */
    val foods: Flow<List<Food>> = combine(flow { emit(library().foods) }, dao.observeFoods()) { builtIn, own ->
        own.filter { !it.archived }.map { it.toDomain() } + builtIn
    }

    val entries: Flow<List<FoodEntry>> = dao.observeEntries().map { list ->
        list.map { FoodEntry(it.id, it.date.date(), meal(it.meal), it.serving.toDomain()) }
    }

    val meals: Flow<List<SavedMeal>> = dao.observeMeals().map { list ->
        list.map { m -> SavedMeal(m.meal.id, m.meal.name, m.items.sortedBy { it.id }.map { it.serving.toDomain() }) }
    }

    val weights: Flow<List<WeightEntry>> = dao.observeWeights().map { list -> list.map { WeightEntry(it.date.date(), it.kg) } }

    private fun meal(name: String) = Meal.entries.firstOrNull { it.name == name } ?: Meal.SNACKS

    suspend fun log(date: LocalDate, meal: Meal, servings: List<Serving>) =
        dao.insertEntries(servings.map { FoodEntryEntity(0, date.day(), meal.name, it.toColumns()) })

    suspend fun update(entry: FoodEntry) =
        dao.updateEntry(FoodEntryEntity(entry.id, entry.date.day(), entry.meal.name, entry.serving.toColumns()))

    suspend fun delete(id: Long) = dao.deleteEntry(id)

    /**
     * Saves one of the person's own foods; [id] 0 adds a new one. With [cookedGrams] it's a
     * recipe, and [items] keeps the ingredients so it can be changed later.
     */
    suspend fun saveFood(
        id: Long,
        name: String,
        diet: Diet,
        per100: Nutrients,
        portion: Portion,
        cookedGrams: Double? = null,
        items: List<RecipeItem> = emptyList(),
    ): Long = db.withTransaction {
        val row = FoodEntity(
            id, name.trim(), diet.name, per100.kcal, per100.protein, per100.carbs, per100.fat, per100.fibre,
            portion.name, portion.grams, cookedGrams, archived = false,
        )
        val saved = dao.upsertFood(row).let { if (it > 0) it else id }
        dao.clearRecipe(saved)
        dao.insertRecipeItems(items.map { RecipeItemEntity(0, saved, it.ref, it.grams) })
        saved
    }

    suspend fun own(id: Long): OwnFood? = dao.foods().firstOrNull { it.id == id }?.let { row ->
        OwnFood(row.toDomain(), row.cookedGrams, dao.recipe(id).map { RecipeItem(it.ref, it.grams) })
    }

    /** Hides a food from lists. Days it was logged on keep their own copy. */
    suspend fun archiveFood(id: Long) = dao.archiveFood(id)

    suspend fun saveMeal(name: String, servings: List<Serving>) = db.withTransaction {
        val id = dao.insertMeal(SavedMealEntity(name = name.trim()))
        dao.insertMealItems(servings.map { SavedMealItemEntity(0, id, it.toColumns()) })
    }

    suspend fun deleteMeal(id: Long) = dao.deleteMeal(id)

    /** Logs a weight, one a day. The newest one is also the bodyweight Train uses. */
    suspend fun logWeight(date: LocalDate, kg: Double) {
        dao.putWeights(listOf(WeightEntryEntity(date.day(), kg)))
        syncBodyweight()
    }

    suspend fun deleteWeight(date: LocalDate) {
        dao.deleteWeight(date.day())
        syncBodyweight()
    }

    private suspend fun syncBodyweight() {
        dao.weights().lastOrNull()?.let { settings.setBodyweight(it.kg) }
    }
}
