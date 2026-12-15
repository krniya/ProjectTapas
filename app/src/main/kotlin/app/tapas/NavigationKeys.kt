package app.tapas

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object TodayKey : NavKey

@Serializable data object HistoryKey : NavKey

@Serializable data class DetailKey(val habitId: Long) : NavKey

/** [habitId] null creates a new habit. */
@Serializable data class EditorKey(val habitId: Long? = null) : NavKey

@Serializable data object ManageKey : NavKey

@Serializable data object SettingsKey : NavKey

@Serializable data object InsightsKey : NavKey

// Train (SPEC §9.2)
@Serializable data object TrainKey : NavKey
@Serializable data class WorkoutKey(val workoutId: Long) : NavKey
@Serializable data object ExercisesKey : NavKey
@Serializable data class ExerciseKey(val exerciseId: Long) : NavKey
@Serializable data object RoutinesKey : NavKey
@Serializable data class RoutineKey(val routineId: Long) : NavKey

// Abilities (SPEC §9.3)
@Serializable data object AbilitiesKey : NavKey
@Serializable data class AbilityKey(val ability: String) : NavKey
@Serializable data object BodyKey : NavKey
@Serializable data object MindKey : NavKey

// Food (SPEC §9.4). Dates are epoch days; meals are Meal names.
@Serializable data object FoodKey : NavKey
@Serializable data class AddFoodKey(val date: Long, val meal: String) : NavKey
@Serializable data class FoodIdeasKey(val date: Long, val meal: String) : NavKey
@Serializable data object FoodPlanKey : NavKey
@Serializable data object FoodWeekKey : NavKey
@Serializable data object WeightKey : NavKey

/** One of the person's own foods. [id] 0 makes a new one, as a recipe when [recipe] is true. */
@Serializable data class OwnFoodKey(val id: Long, val recipe: Boolean) : NavKey
