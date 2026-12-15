package app.tapas.ui.abilities

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tapas.data.FoodRepository
import app.tapas.data.HabitRepository
import app.tapas.data.SettingsRepository
import app.tapas.data.TrainRepository
import app.tapas.domain.Habit
import app.tapas.domain.abilities.Abilities
import app.tapas.domain.abilities.Ability
import app.tapas.domain.abilities.AreaStatus
import app.tapas.domain.abilities.BodyMind
import app.tapas.domain.abilities.Gain
import app.tapas.domain.abilities.MindArea
import app.tapas.domain.abilities.MuscleStatus
import app.tapas.domain.abilities.Standing
import app.tapas.domain.food.Energy
import app.tapas.domain.food.FoodPlanner
import app.tapas.domain.food.FoodStats
import app.tapas.domain.food.planWeight
import app.tapas.domain.train.Muscle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate

/** A habit's part in an ability: the XP a kept day gives and who it's shared with. */
data class Source(val name: String, val perDay: Int, val sharedWith: List<Ability>)

data class AbilitiesUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.MIN,
    val overall: Standing = Abilities.standing(0),
    val standings: Map<Ability, Standing> = Ability.entries.associateWith { Abilities.standing(0) },
    val sources: Map<Ability, List<Source>> = emptyMap(),
    /** Abilities with workout XP behind them. */
    val trained: Set<Ability> = emptySet(),
    /** True once the food diary has earned Vitality. */
    val fed: Boolean = false,
    val gains: List<Gain> = emptyList(),
    val levelUps: Map<Ability, Int> = emptyMap(),
    val body: Map<Muscle, MuscleStatus> = emptyMap(),
    val mind: Map<MindArea, AreaStatus> = emptyMap(),
) {
    /** The last few days' gains, newest first, one line per source and ability. */
    fun recent(ability: Ability? = null, limit: Int = 6): List<Gain> =
        gains.filter { ability == null || it.ability == ability }
            .groupBy { Triple(it.date, it.source, if (ability == null) null else it.ability) }
            .map { (key, list) -> list.first().copy(xp = list.sumOf { it.xp }, date = key.first) }
            .sortedWith(compareByDescending<Gain> { it.date }.thenByDescending { it.xp })
            .take(limit)
}

class AbilitiesViewModel(
    habits: HabitRepository,
    train: TrainRepository,
    settings: SettingsRepository,
    food: FoodRepository,
    today: Flow<LocalDate>,
    /** Names for XP from the diary and from protein. */
    private val foodNames: Pair<String, String>,
) : ViewModel() {

    private val habitData = combine(habits.allHabits, habits.logs, habits.rests, habits.abilities) { all, logs, rests, tags -> HabitData(all, logs, rests, tags) }
    private val trainData = combine(train.workouts, train.exercises, settings.train) { w, e, s -> Triple(w, e.associateBy { it.id }, s.bodyweightOrDefault) }

    private val foodData = combine(food.entries, settings.foodProfile, food.weights, ::Triple)

    val state: StateFlow<AbilitiesUiState> = combine(today, habitData, trainData, foodData) { t, h, (workouts, exercises, bodyweight), (entries, profile, weights) ->
        val builds = { habit: Habit -> h.tags[habit.id] ?: Abilities.guess(habit.name) }
        val plan = profile?.let {
            val kg = planWeight(weights, bodyweight)
            FoodPlanner.plan(it, kg, t, Energy.average(Energy.byDay(workouts, kg), t))
        }
        val foodGains = FoodStats.gains(entries, plan, foodNames.first, foodNames.second)
        val gains = h.habits.flatMap { habit -> Abilities.habitGains(habit, h.logs[habit.id].orEmpty(), h.rests, builds(habit), t) } +
            Abilities.workoutGains(workouts, exercises, bodyweight) + foodGains
        val active = h.habits.filter { it.archivedOn == null }
        AbilitiesUiState(
            loading = false,
            today = t,
            overall = Abilities.overall(gains),
            standings = Abilities.standings(gains),
            sources = Ability.entries.associateWith { a ->
                active.filter { a in builds(it) }.map { habit ->
                    val all = builds(habit)
                    Source(habit.name, kotlin.math.ceil(Abilities.DAY_XP / all.size).toInt(), (all - a).toList())
                }
            },
            trained = if (workouts.any { !it.active }) setOf(Ability.STRENGTH) else emptySet(),
            fed = foodGains.isNotEmpty(),
            gains = gains,
            levelUps = Abilities.levelUpsToday(gains, t),
            body = BodyMind.body(workouts, exercises, t),
            mind = BodyMind.mind(gains, t),
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AbilitiesUiState())

    private data class HabitData(
        val habits: List<Habit>,
        val logs: Map<Long, app.tapas.domain.HabitLog>,
        val rests: List<app.tapas.domain.RestPeriod>,
        val tags: Map<Long, Set<Ability>>,
    )
}
