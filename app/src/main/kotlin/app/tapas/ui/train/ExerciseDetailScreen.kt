package app.tapas.ui.train

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.tapas.R
import app.tapas.data.SettingsRepository
import app.tapas.data.TrainRepository
import app.tapas.domain.train.Exercise
import app.tapas.domain.train.ExerciseRecords
import app.tapas.domain.train.Load
import app.tapas.domain.train.Measure
import app.tapas.domain.train.TrainStats
import app.tapas.domain.train.Workout
import app.tapas.ui.Dates
import app.tapas.ui.components.ChartPoint
import app.tapas.ui.components.LineChart
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.components.YScale
import app.tapas.ui.tapasViewModel
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import kotlin.math.ceil

data class ExerciseDetailState(
    val loading: Boolean = true,
    val exercise: Exercise? = null,
    val progress: List<Pair<LocalDate, Double>> = emptyList(),
    val records: ExerciseRecords = ExerciseRecords(),
    val sessions: List<Workout> = emptyList(),
)

class ExerciseDetailViewModel(exerciseId: Long, repo: TrainRepository, settings: SettingsRepository, today: Flow<LocalDate>) : ViewModel() {
    val state: StateFlow<ExerciseDetailState> = trainData(repo, settings, today).map { d ->
        val e = d.byId[exerciseId] ?: return@map ExerciseDetailState(loading = false)
        val mine = d.finished.filter { w -> TrainStats.working(w).any { it.exerciseId == exerciseId } }
        ExerciseDetailState(
            loading = false,
            exercise = e,
            progress = TrainStats.progress(e, mine, d.bodyweight).takeLast(24),
            records = TrainStats.records(e, mine, d.bodyweight),
            sessions = mine.sortedByDescending { it.startedAt }.take(10),
        )
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ExerciseDetailState())
}

@Composable
fun ExerciseDetailRoute(exerciseId: Long, onBack: () -> Unit) {
    val vm = tapasViewModel(key = "exercise-$exerciseId") { ExerciseDetailViewModel(exerciseId, it.train, it.settings, it.dayTicker.today) }
    val state by vm.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.loading, state.exercise) { if (!state.loading && state.exercise == null) onBack() }
    ExerciseDetailScreen(state, onBack)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExerciseDetailScreen(state: ExerciseDetailState, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Scaffold(
        containerColor = scheme.background,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = onBack) { Icon(TapasIcons.Back, contentDescription = stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = scheme.background),
            )
        },
    ) { padding ->
        val e = state.exercise ?: return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp)) {
                Text(e.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                Text("${equipmentName(e.equipment)}. ${muscleList(e)}", style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            }
            if (state.progress.isEmpty()) {
                Text(stringResource(R.string.exercise_no_history), Modifier.padding(horizontal = 12.dp), color = scheme.onSurfaceVariant)
                return@Column
            }
            CardColumn {
                val title = when {
                    e.measure == Measure.TIME -> R.string.exercise_progress_secs
                    e.usesBodyweight -> R.string.exercise_progress_reps
                    else -> R.string.exercise_progress_e1rm
                }
                Text(stringResource(title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                val top = niceCeiling(state.progress.maxOf { it.second })
                LineChart(
                    points = state.progress.map { (date, v) -> ChartPoint(Dates.short(date), (v / top).toFloat(), kg(v)) },
                    scale = YScale(kg(top), kg(top / 2)),
                )
            }
            CardColumn {
                Text(stringResource(R.string.exercise_records), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                val r = state.records
                val perHand = e.perHand
                r.mostReps?.let { RecordRow(stringResource(R.string.record_most_reps), "${it.value.toInt()}", it.date) }
                r.longestHold?.let { RecordRow(stringResource(R.string.record_longest_hold), stringResource(R.string.seconds_short, it.value.toInt()), it.date) }
                r.heaviest?.let {
                    val added = it.set?.load == Load.ADDED
                    RecordRow(
                        stringResource(if (added) R.string.record_heaviest_added else R.string.record_heaviest),
                        "${loadLabel(it.set?.load ?: Load.WEIGHT, it.value, perHand)} × ${it.set?.reps ?: 0}",
                        it.date,
                    )
                }
                r.bestE1rm?.let { RecordRow(stringResource(R.string.record_e1rm), stringResource(R.string.kg, kg(it.value)), it.date) }
                r.mostVolume?.let { RecordRow(stringResource(R.string.record_volume), stringResource(R.string.kg, kg(ceil(it.value))), it.date) }
                r.mostSessionReps?.let { RecordRow(stringResource(R.string.record_session_reps), "${it.value.toInt()}", it.date) }
            }
            CardColumn {
                Text(stringResource(R.string.exercise_history), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                state.sessions.forEach { w ->
                    val sets = TrainStats.working(w).filter { it.exerciseId == e.id }
                    val summary = sets.joinToString("  ") { s ->
                        val amount = if (e.measure == Measure.TIME) "${s.seconds ?: 0}s" else "${s.reps ?: 0}"
                        when (s.load) {
                            Load.BODYWEIGHT -> amount
                            Load.WEIGHT -> "${kg(s.weightKg)}×$amount"
                            Load.ADDED -> "+${kg(s.weightKg)}×$amount"
                            Load.ASSISTED -> "−${kg(s.weightKg)}×$amount"
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(Dates.short(w.date), Modifier.width(64.dp), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        Text(summary, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.tabular)
                    }
                }
            }
        }
    }
}

/** Rounds a chart's top up to a tidy number: 14 → 15, 96 → 100. */
private fun niceCeiling(v: Double): Double {
    if (v <= 0) return 1.0
    val step = when {
        v <= 10 -> 2.0
        v <= 30 -> 5.0
        v <= 100 -> 10.0
        else -> 25.0
    }
    return ceil(v / step) * step
}

@Composable
private fun RecordRow(label: String, value: String, date: LocalDate) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(value, style = MaterialTheme.typography.bodyMedium.tabular)
        Text(Dates.short(date), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@ThemePreviews
@Composable
private fun ExerciseDetailPreview() = TapasTheme {
    val e = app.tapas.domain.train.Catalogue.byKey.getValue("pull_up").copy(id = 1)
    val start = LocalDate.of(2026, 6, 1)
    ExerciseDetailScreen(
        ExerciseDetailState(loading = false, exercise = e, progress = (0 until 12).map { start.plusWeeks(it.toLong()) to (6 + it * 0.7) }),
        onBack = {},
    )
}
