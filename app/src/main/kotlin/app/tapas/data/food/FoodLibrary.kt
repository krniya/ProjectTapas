package app.tapas.data.food

import app.tapas.domain.food.Diet
import app.tapas.domain.food.Food
import app.tapas.domain.food.Meal
import app.tapas.domain.food.MealIdea
import app.tapas.domain.food.Nutrients
import app.tapas.domain.food.Portion
import app.tapas.domain.food.Serving
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonPrimitive

@Serializable
private data class FoodJson(
    val key: String,
    val name: String,
    val diet: String,
    val group: String,
    /** kcal, protein, carbs, fat, fibre. */
    val per100: List<Double>,
    /** Pairs of name and grams. */
    val portions: List<JsonArray>,
    val also: String = "",
)

@Serializable
private data class IdeaItemJson(val key: String, val portion: String, val quantity: Double)

@Serializable
private data class IdeaJson(val name: String, val meals: String, val items: List<IdeaItemJson>)

@Serializable
private data class LibraryJson(val foods: List<FoodJson>, val ideas: List<IdeaJson>)

/**
 * The built-in foods and meal ideas, read from assets/food/foods.json. That file is generated
 * by tools/food/build_foods.py from public-domain USDA data and Tapas's own recipes.
 */
class FoodLibrary(val foods: List<Food>, val ideas: List<MealIdea>) {
    companion object {
        private val json = Json { ignoreUnknownKeys = true }

        private fun diet(code: String) = when (code) {
            "V" -> Diet.VEGAN
            "D" -> Diet.VEG
            "E" -> Diet.EGG
            else -> Diet.ANY
        }

        fun parse(text: String): FoodLibrary {
            val data = json.decodeFromString(LibraryJson.serializer(), text)
            val foods = data.foods.map { f ->
                val (kcal, protein, carbs, fat, fibre) = f.per100
                Food(
                    ref = "b:${f.key}",
                    name = f.name,
                    diet = diet(f.diet),
                    group = f.group,
                    per100 = Nutrients(kcal, protein, carbs, fat, fibre),
                    portions = f.portions.map { Portion(it[0].jsonPrimitive.content, it[1].jsonPrimitive.content.toDouble()) },
                    also = f.also,
                )
            }
            val byRef = foods.associateBy { it.ref }
            val ideas = data.ideas.map { idea ->
                val items = idea.items.map { it to byRef.getValue("b:${it.key}") }
                MealIdea(
                    name = idea.name,
                    meals = Meal.entries.filter { it.code in idea.meals }.toSet(),
                    servings = items.map { (item, food) -> Serving.of(food, food.portions.first { it.name == item.portion }, item.quantity) },
                    diet = items.maxOf { it.second.diet },
                )
            }
            return FoodLibrary(foods, ideas)
        }
    }
}
