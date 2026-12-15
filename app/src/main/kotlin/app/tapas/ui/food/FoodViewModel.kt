package app.tapas.ui.food

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tapas.core.time.TimeSource
import app.tapas.data.FoodRepository
import app.tapas.data.HabitRepository
import app.tapas.data.OwnFood
import app.tapas.data.Settings
import app.tapas.data.SettingsRepository
import app.tapas.data.TrainRepository
import app.tapas.data.TrainSettings
import app.tapas.domain.GoalType
import app.tapas.domain.Habit
import app.tapas.domain.food.Diet
import app.tapas.domain.food.Energy
import app.tapas.domain.food.Food
import app.tapas.domain.food.FoodEntry
import app.tapas.domain.food.FoodPlan
import app.tapas.domain.food.FoodPlanner
import app.tapas.domain.food.FoodProfile
import app.tapas.domain.food.Meal
import app.tapas.domain.food.MealIdea
import app.tapas.domain.food.Nutrients
import app.tapas.domain.food.Portion
import app.tapas.domain.food.RecipeItem
import app.tapas.domain.food.SavedMeal
import app.tapas.domain.food.Serving
import app.tapas.domain.food.WeightEntry
import app.tapas.domain.food.planWeight
import app.tapas.ui.tapasViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

/** The water habit, when there is one, so Food shows it without a second counter. */
data class Water(val habit: Habit, val logs: Map<LocalDate, Int>) {
    fun on(date: LocalDate): Int = logs[date] ?: 0
    val target: Int get() = habit.currentSchedule.target
}

/** Everything the Food screens read. */
data class FoodData(
    val today: LocalDate,
    val settings: Settings,
    val profile: FoodProfile?,
    val plan: FoodPlan?,
    val foods: List<Food>,
    val ideas: List<MealIdea>,
    val entries: List<FoodEntry>,
    val meals: List<SavedMeal>,
    val weights: List<WeightEntry>,
    val bodyweight: Double?,
    val water: Water?,
    /** Energy of finished workouts, by day. */
    val workouts: Map<LocalDate, Double> = emptyMap(),
) {
    val training: Double get() = Energy.average(workouts, today)

    val diet: Diet get() = profile?.diet ?: Diet.ANY
    val byRef: Map<String, Food> by lazy { foods.associateBy { it.ref } }
}

class FoodViewModel(
    private val food: FoodRepository,
    private val settings: SettingsRepository,
    habits: HabitRepository,
    train: TrainRepository,
    today: Flow<LocalDate>,
    private val time: TimeSource,
) : ViewModel() {

    private val diary = combine(food.foods, food.entries, food.meals, food.weights) { f, e, m, w -> Diary(f, e, m, w, food.library().ideas) }
    private val person = combine(settings.settings, settings.foodProfile, settings.train, ::Triple)
    private val water = combine(habits.activeHabits, habits.logs) { active, logs ->
        active.firstOrNull { it.goalType == GoalType.COUNT && "water" in it.name.lowercase() }?.let { Water(it, logs[it.id].orEmpty()) }
    }

    val data: StateFlow<FoodData?> = combine(today, person, diary, water, train.workouts) { t, (s, profile, train: TrainSettings), d, w, sessions ->
        val kg = planWeight(d.weights, train.bodyweightOrDefault)
        val workouts = Energy.byDay(sessions, kg)
        FoodData(
            today = t,
            settings = s,
            profile = profile,
            plan = profile?.let { FoodPlanner.plan(it, kg, t, Energy.average(workouts, t)) },
            foods = d.foods,
            ideas = d.ideas,
            entries = d.entries,
            meals = d.meals,
            weights = d.weights,
            bodyweight = train.bodyweightKg,
            water = w,
            workouts = workouts,
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private data class Diary(
        val foods: List<Food>,
        val entries: List<FoodEntry>,
        val meals: List<SavedMeal>,
        val weights: List<WeightEntry>,
        val ideas: List<MealIdea>,
    )

    fun hour(): Int = time.now().atZone(time.zone()).hour

    fun log(date: LocalDate, meal: Meal, servings: List<Serving>, then: () -> Unit = {}) = viewModelScope.launch {
        food.log(date, meal, servings)
        then()
    }

    fun update(entry: FoodEntry) = viewModelScope.launch { food.update(entry) }
    fun delete(entry: FoodEntry) = viewModelScope.launch { food.delete(entry.id) }
    fun saveMeal(name: String, servings: List<Serving>) = viewModelScope.launch { food.saveMeal(name, servings) }
    fun deleteMeal(meal: SavedMeal) = viewModelScope.launch { food.deleteMeal(meal.id) }

    fun logWeight(date: LocalDate, kg: Double) = viewModelScope.launch { food.logWeight(date, kg) }
    fun deleteWeight(date: LocalDate) = viewModelScope.launch { food.deleteWeight(date) }

    /** Saves the plan; a weight that changed counts as today's weigh-in. */
    fun savePlan(profile: FoodProfile, kg: Double, then: () -> Unit) = viewModelScope.launch {
        val now = data.value
        if (now != null && (now.weights.isEmpty() || now.weights.last().kg != kg)) food.logWeight(now.today, kg)
        settings.setFoodProfile(profile)
        then()
    }

    fun removePlan(then: () -> Unit) = viewModelScope.launch {
        settings.setFoodProfile(null)
        then()
    }

    suspend fun own(id: Long): OwnFood? = food.own(id)

    fun saveFood(
        id: Long,
        name: String,
        diet: Diet,
        per100: Nutrients,
        portion: Portion,
        cookedGrams: Double?,
        items: List<RecipeItem>,
        then: () -> Unit,
    ) = viewModelScope.launch {
        food.saveFood(id, name, diet, per100, portion, cookedGrams, items)
        then()
    }

    fun archiveFood(id: Long, then: () -> Unit) = viewModelScope.launch {
        food.archiveFood(id)
        then()
    }
}

@Composable
fun foodVm(): FoodViewModel = tapasViewModel(key = "food") { FoodViewModel(it.food, it.settings, it.habits, it.train, it.dayTicker.today, it.time) }
