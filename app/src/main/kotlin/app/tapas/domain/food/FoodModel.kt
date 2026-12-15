package app.tapas.domain.food

import java.time.LocalDate

/** Energy in kcal, the rest in grams. */
data class Nutrients(
    val kcal: Double = 0.0,
    val protein: Double = 0.0,
    val carbs: Double = 0.0,
    val fat: Double = 0.0,
    val fibre: Double = 0.0,
) {
    operator fun plus(o: Nutrients) = Nutrients(kcal + o.kcal, protein + o.protein, carbs + o.carbs, fat + o.fat, fibre + o.fibre)
    operator fun times(f: Double) = Nutrients(kcal * f, protein * f, carbs * f, fat * f, fibre * f)
}

fun Iterable<Nutrients>.total(): Nutrients = fold(Nutrients()) { a, b -> a + b }

/** What a food contains, from strictest to widest. A diet accepts itself and everything before it. */
enum class Diet { VEGAN, VEG, EGG, ANY;

    fun accepts(food: Diet): Boolean = food <= this
}

/** The four bowls of the day's thali and the share of the day's calories planned for each. */
enum class Meal(val share: Double, val code: Char) {
    BREAKFAST(0.25, 'B'),
    LUNCH(0.35, 'L'),
    SNACKS(0.10, 'S'),
    DINNER(0.30, 'D'),
}

/** A household measure: "katori" is 150 g of dal. */
data class Portion(val name: String, val grams: Double)

/**
 * @property ref Stable reference: "b:dal_tadka" for built-in foods, "c:12" for the person's own.
 * @property per100 Nutrition in 100 g as eaten.
 * @property recipe True for foods worked out from the person's own ingredients.
 */
data class Food(
    val ref: String,
    val name: String,
    val diet: Diet,
    val group: String,
    val per100: Nutrients,
    val portions: List<Portion>,
    val also: String = "",
    val recipe: Boolean = false,
) {
    val own: Boolean get() = ref.startsWith("c:")
    fun nutrients(grams: Double): Nutrients = per100 * (grams / 100.0)
}

/** An amount of something eaten. Nutrition is copied in, so later edits to a food never change the past. */
data class Serving(
    val ref: String?,
    val name: String,
    val portion: String,
    val quantity: Double,
    val grams: Double,
    val nutrients: Nutrients,
) {
    companion object {
        fun of(food: Food, portion: Portion, quantity: Double): Serving {
            val grams = portion.grams * quantity
            return Serving(food.ref, food.name, portion.name, quantity, grams, food.nutrients(grams))
        }
    }
}

data class FoodEntry(val id: Long, val date: LocalDate, val meal: Meal, val serving: Serving)

/** A meal the person saved to log again in one tap. */
data class SavedMeal(val id: Long, val name: String, val servings: List<Serving>) {
    val nutrients: Nutrients get() = servings.map { it.nutrients }.total()
}

/** One ingredient of the person's own recipe. */
data class RecipeItem(val ref: String, val grams: Double)

data class WeightEntry(val date: LocalDate, val kg: Double)

/** A built-in suggestion, such as "Rajma chawal". */
data class MealIdea(val name: String, val meals: Set<Meal>, val servings: List<Serving>, val diet: Diet) {
    val nutrients: Nutrients get() = servings.map { it.nutrients }.total()
}

object FoodSearch {
    /**
     * Every word must match the name or another name, with or without spaces ("cornflakes" finds
     * "Corn flakes"). Names starting with the query come first, then names containing it.
     */
    fun find(foods: List<Food>, query: String, diet: Diet = Diet.ANY): List<Food> {
        val q = query.trim().lowercase()
        val words = q.split(' ').filter { it.isNotBlank() }
        return foods.filter { f ->
            val text = (f.name + " " + f.also).lowercase()
            val joined = text.replace(" ", "")
            diet.accepts(f.diet) && words.all { it in text || it in joined }
        }.sortedWith(
            compareBy<Food> { if (q.isNotEmpty() && it.name.lowercase().startsWith(q)) 0 else if (words.any { w -> w in it.name.lowercase() }) 1 else 2 }
                .thenBy { it.name.lowercase() },
        )
    }
}

object Recipes {
    /**
     * A food from raw ingredients and the weight of the finished dish. Cooking changes the
     * water, not the calories, so the batch's total is spread over the cooked weight.
     */
    fun per100(items: List<Pair<Food, Double>>, cookedGrams: Double): Nutrients {
        require(cookedGrams > 0) { "A dish needs a cooked weight" }
        return items.map { (food, grams) -> food.nutrients(grams) }.total() * (100.0 / cookedGrams)
    }

    fun diet(items: List<Food>): Diet = items.maxOfOrNull { it.diet } ?: Diet.VEGAN
}
