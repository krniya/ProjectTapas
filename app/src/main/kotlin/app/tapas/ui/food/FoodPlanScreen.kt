package app.tapas.ui.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapas.R
import app.tapas.domain.food.Activity
import app.tapas.domain.food.Diet
import app.tapas.domain.food.FoodPlan
import app.tapas.domain.food.FoodPlanner
import app.tapas.domain.food.FoodProfile
import app.tapas.domain.food.Goal
import app.tapas.domain.food.PlanNote
import app.tapas.domain.food.Sex
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import app.tapas.ui.train.CardColumn
import app.tapas.ui.train.kg
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun FoodPlanRoute(onBack: () -> Unit) {
    val vm = foodVm()
    val data by vm.data.collectAsStateWithLifecycle()
    data?.let { d ->
        FoodPlanScreen(d, onBack, onSave = { profile, weight -> vm.savePlan(profile, weight, onBack) }, onRemove = { vm.removePlan(onBack) })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodPlanScreen(data: FoodData, onBack: () -> Unit, onSave: (FoodProfile, Double) -> Unit, onRemove: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val p = data.profile
    var goal by rememberSaveable { mutableStateOf(p?.goal ?: Goal.LOSE) }
    var weight by rememberSaveable { mutableStateOf((data.weights.lastOrNull()?.kg ?: data.bodyweight)?.let(::kg).orEmpty()) }
    var goalKg by rememberSaveable { mutableStateOf(p?.goalKg?.let(::kg).orEmpty()) }
    var height by rememberSaveable { mutableStateOf(p?.heightCm?.toString().orEmpty()) }
    var birth by rememberSaveable { mutableStateOf(p?.birthYear?.toString().orEmpty()) }
    var sex by rememberSaveable { mutableStateOf(p?.sex) }
    var activity by rememberSaveable { mutableStateOf(p?.activity ?: Activity.LIGHT) }
    var pace by rememberSaveable { mutableDoubleStateOf(p?.paceKg ?: 0.4) }
    var diet by rememberSaveable { mutableStateOf(p?.diet ?: Diet.ANY) }

    val w = weight.toDoubleOrNull()?.takeIf { it in 20.0..400.0 }
    val h = height.toDoubleOrNull()?.roundToInt()?.takeIf { it in 100..250 }
    val b = birth.toIntOrNull()?.takeIf { it in (data.today.year - 110)..(data.today.year - 10) }
    val profile = if (h == null || b == null || sex == null) null else {
        FoodProfile(goal, sex!!, b, h, activity, goalKg.toDoubleOrNull()?.takeIf { goal != Goal.KEEP && it in 20.0..400.0 }, pace, diet)
    }
    val plan = if (w == null || profile == null) null else FoodPlanner.plan(profile, w, data.today, data.training)

    FoodScaffold(stringResource(R.string.plan_title), stringResource(R.string.plan_subtitle), onBack) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            Goal.entries.forEachIndexed { i, g ->
                SegmentedButton(goal == g, { goal = g }, SegmentedButtonDefaults.itemShape(i, Goal.entries.size), icon = {}) {
                    Text(stringResource(when (g) { Goal.LOSE -> R.string.goal_LOSE; Goal.KEEP -> R.string.goal_KEEP; Goal.GAIN -> R.string.goal_GAIN }))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberBox(stringResource(R.string.plan_weight), weight, Modifier.weight(1f), error = weight.isNotEmpty() && w == null) { weight = it }
            if (goal != Goal.KEEP) NumberBox(stringResource(R.string.plan_goal_weight), goalKg, Modifier.weight(1f)) { goalKg = it }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            NumberBox(stringResource(R.string.plan_height), height, Modifier.weight(1f)) { height = it }
            NumberBox(stringResource(R.string.plan_birth_year), birth, Modifier.weight(1f)) { birth = it.filter(Char::isDigit).take(4) }
        }
        Choices(stringResource(R.string.plan_sex), Sex.entries, sex, { stringResource(if (it == Sex.MALE) R.string.sex_MALE else R.string.sex_FEMALE) }) { sex = it }
        Choices(stringResource(R.string.plan_activity), Activity.entries, activity, {
            stringResource(
                when (it) {
                    Activity.LOW -> R.string.activity_LOW
                    Activity.LIGHT -> R.string.activity_LIGHT
                    Activity.MODERATE -> R.string.activity_MODERATE
                    Activity.HIGH -> R.string.activity_HIGH
                },
            )
        }) { activity = it }
        Choices(stringResource(R.string.food_diet), DietOrder, diet, { dietName(it) }) { diet = it }
        if (goal != Goal.KEEP) {
            CardColumn {
                val label = stringResource(R.string.plan_pace)
                val value = stringResource(R.string.plan_pace_value, kg(pace))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(label, style = MaterialTheme.typography.titleMedium)
                    Text(value, style = MaterialTheme.typography.bodyLarge.tabular)
                }
                Slider(
                    value = pace.toFloat(),
                    onValueChange = { pace = (it * 10).roundToInt() / 10.0 },
                    valueRange = FoodPlanner.MIN_PACE.toFloat()..FoodPlanner.MAX_PACE.toFloat(),
                    steps = 3,
                    modifier = Modifier.semantics { contentDescription = "$label, $value" },
                )
            }
        }
        if (plan == null) {
            Text(stringResource(R.string.plan_incomplete), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
        } else {
            PlanCard(plan, profile!!)
        }
        Text(stringResource(R.string.plan_safety), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        Button(onClick = { onSave(profile!!, w!!) }, enabled = plan != null, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.plan_use)) }
        if (data.profile != null) {
            TextButton(onClick = onRemove, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.plan_remove)) }
        }
    }
}

@Composable
private fun PlanCard(plan: FoodPlan, profile: FoodProfile) {
    val scheme = MaterialTheme.colorScheme
    CardColumn {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(whole(plan.kcal.toDouble()), Modifier.alignByBaseline().semantics { heading() }, style = MaterialTheme.typography.displayMedium.tabular)
            Text(stringResource(R.string.plan_a_day), Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
        }
        Text(stringResource(R.string.plan_macros, plan.protein, plan.carbs, plan.fat), style = MaterialTheme.typography.bodyLarge)
        Text(
            stringResource(R.string.plan_maintenance, whole(plan.maintenance.toDouble()), whole(plan.resting.toDouble()), whole(plan.everyday.toDouble()), whole(plan.training.toDouble())),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
        )
        plan.notes.forEach { note ->
            Text(
                when (note) {
                    PlanNote.UNDER_AGE -> stringResource(R.string.plan_note_UNDER_AGE)
                    PlanNote.GOAL_UNDERWEIGHT -> stringResource(R.string.plan_note_GOAL_UNDERWEIGHT, kg(FoodPlanner.lightestGoal(profile.heightCm)))
                    PlanNote.ALREADY_UNDERWEIGHT -> stringResource(R.string.plan_note_ALREADY_UNDERWEIGHT)
                    PlanNote.FLOOR_REACHED -> stringResource(R.string.plan_note_FLOOR_REACHED, whole(FoodPlanner.floor(profile.sex).toDouble()), kg(abs(plan.weeklyKg)))
                    PlanNote.PACE_LIMITED -> stringResource(R.string.plan_note_PACE_LIMITED)
                },
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun <T> Choices(title: String, options: List<T>, selected: T?, name: @Composable (T) -> String, onPick: (T) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { o -> FilterChip(selected = o == selected, onClick = { onPick(o) }, label = { Text(name(o)) }, modifier = Modifier.heightIn(min = 48.dp)) }
        }
    }
}

@ThemePreviews
@Composable
private fun PlanPreview() = TapasTheme {
    FoodPlanScreen(sampleFoodData().copy(profile = FoodProfile(Goal.LOSE, Sex.MALE, 1998, 174, Activity.MODERATE, 68.0)), {}, { _, _ -> }, {})
}
