package app.tapas

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.tapas.ui.components.TapasNavigationBar
import app.tapas.ui.components.TopLevelDestination
import app.tapas.ui.detail.HabitDetailRoute
import app.tapas.ui.editor.HabitEditorRoute
import app.tapas.ui.history.HistoryRoute
import app.tapas.ui.insights.InsightsRoute
import app.tapas.ui.manage.ManageHabitsRoute
import app.tapas.ui.settings.BackupAndAbout
import app.tapas.ui.settings.SettingsRoute
import app.tapas.ui.settings.WidgetsSection
import app.tapas.domain.abilities.Ability
import app.tapas.ui.abilities.AbilitiesRoute
import app.tapas.ui.abilities.AbilityDetailRoute
import app.tapas.ui.abilities.BodyRoute
import app.tapas.ui.abilities.MindRoute
import app.tapas.domain.food.Meal
import app.tapas.ui.food.AddFoodRoute
import app.tapas.ui.food.FoodIdeasRoute
import app.tapas.ui.food.FoodPlanRoute
import app.tapas.ui.food.FoodRoute
import app.tapas.ui.food.FoodWeekRoute
import app.tapas.ui.food.OwnFoodRoute
import app.tapas.ui.food.WeightRoute
import java.time.LocalDate
import app.tapas.ui.today.TodayRoute
import app.tapas.ui.train.ExerciseDetailRoute
import app.tapas.ui.train.ExercisesRoute
import app.tapas.ui.train.RoutineEditorRoute
import app.tapas.ui.train.RoutinesRoute
import app.tapas.ui.train.TrainRoute
import app.tapas.ui.train.WorkoutRoute

private val Tabs = TopLevelDestination.entries

@Composable
fun MainNavigation(openTab: String? = null, onTabOpened: () -> Unit = {}) {
    val backStack = rememberNavBackStack(TodayKey)
    fun back() {
        if (backStack.size > 1) backStack.removeLastOrNull()
    }
    fun selectTab(dest: TopLevelDestination) {
        val key: NavKey = when (dest) {
            TopLevelDestination.Today -> TodayKey
            TopLevelDestination.History -> HistoryKey
            TopLevelDestination.Train -> TrainKey
            TopLevelDestination.Food -> FoodKey
            TopLevelDestination.Insights -> InsightsKey
        }
        if (backStack.lastOrNull() == key) return
        backStack.clear()
        backStack.add(TodayKey)
        if (key != TodayKey) backStack.add(key)
    }
    val bottomBar: @Composable (TopLevelDestination) -> Unit = { current ->
        TapasNavigationBar(current, ::selectTab, destinations = Tabs)
    }
    val openHabit: (Long) -> Unit = { backStack.add(DetailKey(it)) }
    // A tab requested from outside the app (the Heatmap widget opens History).
    LaunchedEffect(openTab) {
        if (openTab == MainActivity.TAB_HISTORY) selectTab(TopLevelDestination.History)
        if (openTab != null) onTabOpened()
    }

    NavDisplay(
        backStack = backStack,
        onBack = ::back,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
            rememberViewModelStoreNavEntryDecorator<NavKey>(),
        ),
        entryProvider = entryProvider {
            entry<TodayKey> {
                TodayRoute(
                    onAddHabit = { backStack.add(EditorKey()) },
                    onOpenHabit = openHabit,
                    onManage = { backStack.add(SettingsKey) },
                    onOpenHistory = { selectTab(TopLevelDestination.History) },
                    onAbilities = { backStack.add(AbilitiesKey) },
                    bottomBar = { bottomBar(TopLevelDestination.Today) },
                )
            }
            entry<HistoryKey> {
                HistoryRoute(onOpenHabit = openHabit, bottomBar = { bottomBar(TopLevelDestination.History) })
            }
            entry<TrainKey> {
                TrainRoute(
                    onOpenWorkout = { backStack.add(WorkoutKey(it)) },
                    onRoutines = { backStack.add(RoutinesKey) },
                    onNewRoutine = { backStack.add(RoutineKey(0)) },
                    onExercises = { backStack.add(ExercisesKey) },
                    bottomBar = { bottomBar(TopLevelDestination.Train) },
                )
            }
            entry<FoodKey> {
                FoodRoute(
                    onAdd = { date, meal -> backStack.add(AddFoodKey(date.toEpochDay(), meal.name)) },
                    onIdeas = { date, meal -> backStack.add(FoodIdeasKey(date.toEpochDay(), meal.name)) },
                    onPlan = { backStack.add(FoodPlanKey) },
                    onWeek = { backStack.add(FoodWeekKey) },
                    onWeight = { backStack.add(WeightKey) },
                    onOpenHabit = openHabit,
                    bottomBar = { bottomBar(TopLevelDestination.Food) },
                )
            }
            entry<AddFoodKey> { key ->
                AddFoodRoute(
                    LocalDate.ofEpochDay(key.date),
                    Meal.valueOf(key.meal),
                    onClose = ::back,
                    onOwnFood = { id, recipe -> backStack.add(OwnFoodKey(id, recipe)) },
                )
            }
            entry<FoodIdeasKey> { key -> FoodIdeasRoute(LocalDate.ofEpochDay(key.date), Meal.valueOf(key.meal), onBack = ::back) }
            entry<FoodPlanKey> { FoodPlanRoute(onBack = ::back) }
            entry<FoodWeekKey> { FoodWeekRoute(onBack = ::back) }
            entry<WeightKey> { WeightRoute(onBack = ::back, onPlan = { backStack.add(FoodPlanKey) }) }
            entry<OwnFoodKey> { key -> OwnFoodRoute(key.id, key.recipe, onDone = ::back) }
            entry<AbilitiesKey> {
                AbilitiesRoute(
                    onBack = ::back,
                    onOpen = { backStack.add(AbilityKey(it.name)) },
                    onBody = { backStack.add(BodyKey) },
                    onMind = { backStack.add(MindKey) },
                )
            }
            entry<AbilityKey> { key ->
                val ability = Ability.entries.firstOrNull { it.name == key.ability } ?: Ability.STRENGTH
                AbilityDetailRoute(ability, onBack = ::back)
            }
            entry<BodyKey> { BodyRoute(onBack = ::back) }
            entry<MindKey> { MindRoute(onBack = ::back) }
            entry<WorkoutKey> { key -> WorkoutRoute(key.workoutId, onClose = ::back) }
            entry<ExercisesKey> { ExercisesRoute(onBack = ::back, onOpen = { backStack.add(ExerciseKey(it)) }) }
            entry<ExerciseKey> { key -> ExerciseDetailRoute(key.exerciseId, onBack = ::back) }
            entry<RoutinesKey> { RoutinesRoute(onBack = ::back, onEdit = { backStack.add(RoutineKey(it)) }) }
            entry<RoutineKey> { key -> RoutineEditorRoute(key.routineId, onDone = ::back) }
            entry<InsightsKey> {
                InsightsRoute(bottomBar = { bottomBar(TopLevelDestination.Insights) })
            }
            entry<DetailKey> { key ->
                HabitDetailRoute(key.habitId, onBack = ::back, onEdit = { backStack.add(EditorKey(key.habitId)) })
            }
            entry<EditorKey> { key ->
                HabitEditorRoute(key.habitId, onDone = ::back)
            }
            entry<SettingsKey> {
                SettingsRoute(onBack = ::back, onHabits = { backStack.add(ManageKey) }) {
                    WidgetsSection()
                    BackupAndAbout(java.time.LocalDate.now())
                }
            }
            entry<ManageKey> {
                ManageHabitsRoute(onBack = ::back, onOpenHabit = openHabit)
            }
        },
    )
}
