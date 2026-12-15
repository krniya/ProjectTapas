package app.tapas.data.backup

import app.tapas.data.db.FoodDao
import app.tapas.data.db.FoodEntity
import app.tapas.data.db.FoodEntryEntity
import app.tapas.data.db.RecipeItemEntity
import app.tapas.data.db.SavedMealEntity
import app.tapas.data.db.SavedMealItemEntity
import app.tapas.data.db.ServingColumns
import app.tapas.data.db.WeightEntryEntity
import app.tapas.domain.food.Activity
import app.tapas.domain.food.Diet
import app.tapas.domain.food.FoodProfile
import app.tapas.domain.food.Goal
import app.tapas.domain.food.Meal
import app.tapas.domain.food.Sex
import kotlinx.serialization.Serializable
import java.time.DateTimeException
import java.time.LocalDate

/* The Food part of a backup, added in schema 4. */

@Serializable
data class BackupFood(
    val profile: BackupFoodProfile? = null,
    val foods: List<BackupOwnFood> = emptyList(),
    val entries: List<BackupFoodEntry> = emptyList(),
    val meals: List<BackupMeal> = emptyList(),
    val weights: List<BackupWeight> = emptyList(),
)

/** Also how the profile is kept in DataStore. */
@Serializable
data class BackupFoodProfile(
    val goal: String,
    val sex: String,
    val birthYear: Int,
    val heightCm: Int,
    val activity: String,
    val goalKg: Double? = null,
    val paceKg: Double = 0.4,
    val diet: String = "ANY",
)

@Serializable
data class BackupOwnFood(
    val id: Long,
    val name: String,
    val diet: String,
    /** Nutrition in 100 g. */
    val kcal: Double,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val fibre: Double = 0.0,
    val portionName: String,
    val portionGrams: Double,
    val cookedGrams: Double? = null,
    val archived: Boolean = false,
    val ingredients: List<BackupIngredient> = emptyList(),
)

@Serializable
data class BackupIngredient(val ref: String, val grams: Double)

@Serializable
data class BackupServing(
    val ref: String? = null,
    val name: String,
    val portion: String,
    val quantity: Double,
    val grams: Double,
    val kcal: Double,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val fibre: Double = 0.0,
)

@Serializable
data class BackupFoodEntry(val date: String, val meal: String, val serving: BackupServing)

@Serializable
data class BackupMeal(val name: String, val servings: List<BackupServing>)

@Serializable
data class BackupWeight(val date: String, val kg: Double)

fun FoodProfile.toBackup() = BackupFoodProfile(goal.name, sex.name, birthYear, heightCm, activity.name, goalKg, paceKg, diet.name)

/** Throws when a name is unknown; callers treat that as a broken file. */
fun BackupFoodProfile.toDomain() = FoodProfile(
    Goal.valueOf(goal), Sex.valueOf(sex), birthYear, heightCm, Activity.valueOf(activity), goalKg, paceKg, Diet.valueOf(diet),
)

private fun ServingColumns.backup() = BackupServing(ref, name, portion, quantity, grams, kcal, protein, carbs, fat, fibre)
private fun BackupServing.columns() = ServingColumns(ref, name, portion, quantity, grams, kcal, protein, carbs, fat, fibre)
private fun Int.iso(): String = LocalDate.ofEpochDay(toLong()).toString()
private fun String.day(): Int = LocalDate.parse(this).toEpochDay().toInt()

internal suspend fun exportFood(dao: FoodDao, profile: FoodProfile?): BackupFood {
    val recipes = dao.recipeItems().groupBy { it.foodId }
    return BackupFood(
        profile = profile?.toBackup(),
        foods = dao.foods().map { f ->
            BackupOwnFood(
                f.id, f.name, f.diet, f.kcal, f.protein, f.carbs, f.fat, f.fibre, f.portionName, f.portionGrams, f.cookedGrams, f.archived,
                recipes[f.id].orEmpty().map { BackupIngredient(it.ref, it.grams) },
            )
        },
        entries = dao.entries().map { BackupFoodEntry(it.date.iso(), it.meal, it.serving.backup()) },
        meals = dao.meals().map { m -> BackupMeal(m.meal.name, m.items.sortedBy { it.id }.map { it.serving.backup() }) },
        weights = dao.weights().map { BackupWeight(it.date.iso(), it.kg) },
    )
}

internal fun validateFood(f: BackupFood) {
    fun broken(detail: String): Nothing = throw BackupInvalid(BackupInvalid.Reason.BROKEN, detail)
    fun date(text: String, what: String) {
        try {
            LocalDate.parse(text)
        } catch (_: DateTimeException) {
            broken("$what has an invalid date \"$text\"")
        }
    }
    fun bad(vararg values: Double) = values.any { it < 0 || !it.isFinite() }

    f.profile?.let { p ->
        runCatching { p.toDomain() }.getOrElse { broken("the food plan has an unknown setting") }
        if (p.heightCm !in 100..250 || p.birthYear !in 1900..2100) broken("the food plan has an impossible height or birth year")
    }
    fun check(s: BackupServing, where: String) {
        if (s.name.isBlank()) broken("$where has no name")
        if (bad(s.quantity, s.grams, s.kcal, s.protein, s.carbs, s.fat, s.fibre)) broken("$where \"${s.name}\" has an impossible value")
    }
    val ids = HashSet<Long>()
    for (x in f.foods) {
        if (x.id <= 0 || !ids.add(x.id)) broken("food id ${x.id} is invalid or appears twice")
        if (x.name.isBlank()) broken("food ${x.id} has no name")
        if (x.diet !in Diet.entries.map { it.name }) broken("food \"${x.name}\" has unknown diet ${x.diet}")
        if (x.portionGrams <= 0 || bad(x.kcal, x.protein, x.carbs, x.fat, x.fibre, x.portionGrams)) broken("food \"${x.name}\" has an impossible value")
    }
    for (e in f.entries) {
        date(e.date, "a food entry")
        if (e.meal !in Meal.entries.map { it.name }) broken("a food entry has unknown meal ${e.meal}")
        check(e.serving, "a food entry")
    }
    f.meals.forEach { m -> m.servings.forEach { check(it, "a saved meal") } }
    val days = HashSet<String>()
    for (w in f.weights) {
        date(w.date, "a weight")
        if (!days.add(w.date)) broken("there are two weights on ${w.date}")
        if (w.kg !in 20.0..400.0) broken("weight ${w.kg} kg is out of range")
    }
}

internal suspend fun restoreFood(dao: FoodDao, f: BackupFood) {
    dao.deleteAllEntries()
    dao.deleteAllMeals()
    dao.deleteAllWeights()
    dao.deleteAllFoods()
    for (x in f.foods) {
        dao.upsertFood(
            FoodEntity(x.id, x.name.trim(), x.diet, x.kcal, x.protein, x.carbs, x.fat, x.fibre, x.portionName, x.portionGrams, x.cookedGrams, x.archived),
        )
        dao.insertRecipeItems(x.ingredients.map { RecipeItemEntity(0, x.id, it.ref, it.grams) })
    }
    dao.insertEntries(f.entries.map { FoodEntryEntity(0, it.date.day(), it.meal, it.serving.columns()) })
    for (m in f.meals) {
        val id = dao.insertMeal(SavedMealEntity(name = m.name))
        dao.insertMealItems(m.servings.map { SavedMealItemEntity(0, id, it.columns()) })
    }
    dao.putWeights(f.weights.map { WeightEntryEntity(it.date.day(), it.kg) })
}
