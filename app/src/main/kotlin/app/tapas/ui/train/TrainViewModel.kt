package app.tapas.ui.train

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tapas.data.FoodRepository
import app.tapas.data.Settings
import app.tapas.data.SettingsRepository
import app.tapas.data.TrainRepository
import app.tapas.data.TrainSettings
import app.tapas.domain.train.Catalogue
import app.tapas.domain.train.Exercise
import app.tapas.domain.train.Muscle
import app.tapas.domain.train.PlanDay
import app.tapas.domain.train.Routine
import app.tapas.domain.train.TrainStats
import app.tapas.domain.train.Workout
import app.tapas.domain.train.WorkoutSet
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** Everything Train screens read, combined once. */
data class TrainData(
    val today: LocalDate,
    val settings: Settings,
    val train: TrainSettings,
    val exercises: List<Exercise>,
    val routines: List<Routine>,
    val workouts: List<Workout>,
) {
    val byId: Map<Long, Exercise> by lazy { exercises.associateBy { it.id } }
    val finished: List<Workout> by lazy { workouts.filter { !it.active } }
    val active: Workout? by lazy { workouts.lastOrNull { it.active } }
    val bodyweight: Double get() = train.bodyweightOrDefault
}

fun trainData(repo: TrainRepository, settings: SettingsRepository, today: Flow<LocalDate>): Flow<TrainData> =
    combine(today, settings.settings, settings.train, combine(repo.exercises, repo.routines, repo.workouts, ::Triple)) { t, s, ts, (e, r, w) ->
        TrainData(t, s, ts, e, r, w)
    }

data class RecordItem(val exercise: Exercise, val set: WorkoutSet, val date: LocalDate)
data class SkillItem(val path: Catalogue.SkillPath, val reached: Int)

data class TrainUiState(
    val loading: Boolean = true,
    val today: LocalDate = LocalDate.MIN,
    val week: List<PlanDay> = emptyList(),
    val routines: List<Routine> = emptyList(),
    val exercises: Map<Long, Exercise> = emptyMap(),
    val next: Routine? = null,
    /** The day [next] is planned for, if it has days. */
    val nextDate: LocalDate? = null,
    val active: Workout? = null,
    val monthWorkouts: Int = 0,
    val monthSets: Int = 0,
    val monthReps: Int = 0,
    val records: List<RecordItem> = emptyList(),
    val muscles: Map<Muscle, Double> = emptyMap(),
    val skills: List<SkillItem> = emptyList(),
    val train: TrainSettings = TrainSettings(),
)

class TrainViewModel(
    private val repo: TrainRepository,
    private val settings: SettingsRepository,
    private val food: FoodRepository,
    today: Flow<LocalDate>,
) : ViewModel() {

    val state: StateFlow<TrainUiState> = trainData(repo, settings, today)
        .map { build(it) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), TrainUiState())

    private fun build(d: TrainData): TrainUiState {
        val monthStart = d.today.withDayOfMonth(1)
        val month = d.finished.filter { !it.date.isBefore(monthStart) }
        val working = month.flatMap { TrainStats.working(it) }
        val weekStart = d.today.with(TemporalAdjusters.previousOrSame(d.settings.weekStart))
        val idsByKey = d.exercises.filter { it.key != null }.associate { it.key!! to it.id }
        val next = TrainStats.nextRoutine(d.routines, d.finished, d.today)
        val doneToday = d.finished.any { it.date == d.today && it.routineId == next?.id }
        val nextDate = next?.takeIf { it.days.isNotEmpty() }?.let { r ->
            (0L..7L).map { d.today.plusDays(it) }.firstOrNull { it.dayOfWeek in r.days && !(it == d.today && doneToday) }
        }
        return TrainUiState(
            loading = false,
            today = d.today,
            week = TrainStats.week(d.routines, d.finished, d.today, d.settings.weekStart),
            routines = d.routines,
            exercises = d.byId,
            next = next,
            nextDate = nextDate,
            active = d.active,
            monthWorkouts = month.size,
            monthSets = working.size,
            monthReps = working.sumOf { it.reps ?: 0 },
            records = latestRecords(d),
            muscles = TrainStats.setsPerMuscle(d.finished, d.byId, weekStart, weekStart.plusDays(6)),
            skills = Catalogue.skillPaths.map { SkillItem(it, TrainStats.skillStep(it, d.finished, idsByKey)) },
            train = d.train,
        )
    }

    /** The newest record per exercise from the last 30 days, at most three. */
    private fun latestRecords(d: TrainData): List<RecordItem> {
        val since = d.today.minusDays(30)
        val out = LinkedHashMap<Long, RecordItem>()
        for (w in d.finished.filter { !it.date.isBefore(since) }.sortedByDescending { it.startedAt }) {
            for (s in TrainStats.working(w)) {
                if (s.exerciseId in out) continue
                val e = d.byId[s.exerciseId] ?: continue
                if (TrainStats.isRecord(s, e, w, d.finished, d.bodyweight)) out[s.exerciseId] = RecordItem(e, s, w.date)
            }
            if (out.size >= 3) break
        }
        return out.values.take(3)
    }

    fun installStarter() = viewModelScope.launch { repo.installStarter(Catalogue.homeCalisthenics) }

    /** A weight entered here is today's weigh-in, so Food and Train always agree. */
    fun setBodyweight(kg: Double?) = viewModelScope.launch {
        if (kg == null) settings.setBodyweight(null) else food.logWeight(state.value.today, kg)
    }

    /** Starts a workout and hands its id to [onStarted]. */
    fun start(routine: Routine?, name: String, onStarted: (Long) -> Unit) = viewModelScope.launch {
        val s = state.value
        s.active?.let { return@launch onStarted(it.id) }
        val history = repo.workouts.first()
        val id = repo.startWorkout(routine, routine?.name ?: name, s.today, history.filter { !it.active }, s.exercises)
        onStarted(id)
    }
}
