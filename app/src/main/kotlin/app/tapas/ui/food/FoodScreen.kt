package app.tapas.ui.food

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapas.R
import app.tapas.data.Settings
import app.tapas.domain.food.DayEnergy
import app.tapas.domain.food.DaySummary
import app.tapas.domain.food.Energy
import app.tapas.domain.food.FoodEntry
import app.tapas.domain.food.FoodPlan
import app.tapas.domain.food.FoodProfile
import app.tapas.domain.food.FoodStats
import app.tapas.domain.food.Food
import app.tapas.domain.food.Meal
import app.tapas.domain.food.Nutrients
import app.tapas.domain.food.Portion
import app.tapas.domain.food.Serving
import app.tapas.ui.Dates
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import app.tapas.ui.train.CardColumn
import app.tapas.ui.train.kg
import kotlinx.coroutines.launch
import java.time.LocalDate
import kotlin.math.abs

data class FoodActions(
    val onDate: (LocalDate) -> Unit = {},
    val onAdd: (Meal) -> Unit = {},
    val onIdeas: (Meal) -> Unit = {},
    val onEdit: (FoodEntry) -> Unit = {},
    val onSaveMeal: (String, List<Serving>) -> Unit = { _, _ -> },
    val onPlan: () -> Unit = {},
    val onWeek: () -> Unit = {},
    val onWeight: () -> Unit = {},
    val onOpenHabit: (Long) -> Unit = {},
)

@Composable
fun FoodRoute(
    onAdd: (LocalDate, Meal) -> Unit,
    onIdeas: (LocalDate, Meal) -> Unit,
    onPlan: () -> Unit,
    onWeek: () -> Unit,
    onWeight: () -> Unit,
    onOpenHabit: (Long) -> Unit,
    bottomBar: @Composable () -> Unit,
) {
    val vm = foodVm()
    val data by vm.data.collectAsStateWithLifecycle()
    // 0 means "today", so leaving the app overnight comes back to the new day.
    var picked by rememberSaveable { mutableLongStateOf(0L) }
    var editing by remember { mutableStateOf<FoodEntry?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val saved = stringResource(R.string.food_meal_saved)
    val d = data
    val date = if (picked == 0L) d?.today else LocalDate.ofEpochDay(picked)
    FoodScreen(
        data = d,
        date = date ?: LocalDate.MIN,
        hour = vm.hour(),
        actions = FoodActions(
            onDate = { picked = if (it == d?.today) 0L else it.toEpochDay() },
            onAdd = { date?.let { day -> onAdd(day, it) } },
            onIdeas = { date?.let { day -> onIdeas(day, it) } },
            onEdit = { editing = it },
            onSaveMeal = { name, servings ->
                vm.saveMeal(name, servings)
                scope.launch { snackbar.showSnackbar(saved) }
            },
            onPlan = onPlan,
            onWeek = onWeek,
            onWeight = onWeight,
            onOpenHabit = onOpenHabit,
        ),
        snackbar = snackbar,
        bottomBar = bottomBar,
    )
    editing?.let { entry ->
        PortionSheet(
            food = d?.byRef?.get(entry.serving.ref) ?: entry.serving.asFood(),
            start = entry.serving,
            ghee = null,
            confirm = { stringResource(R.string.food_update) },
            onDone = { list ->
                vm.update(entry.copy(serving = list.first().copy(ref = entry.serving.ref)))
                editing = null
            },
            onDismiss = { editing = null },
            onRemove = {
                vm.delete(entry)
                editing = null
            },
        )
    }
}

/** A stand-in for a food that's gone, so an old entry can still be changed or removed. */
private fun Serving.asFood(): Food {
    val weight = if (grams > 0) grams else 100.0
    val one = if (quantity > 0) weight / quantity else weight
    return Food(ref ?: UNWEIGHED, name, app.tapas.domain.food.Diet.ANY, "own", nutrients * (100 / weight), listOf(Portion(portion, one)))
}

@Composable
fun FoodScreen(
    data: FoodData?,
    date: LocalDate,
    hour: Int,
    actions: FoodActions,
    snackbar: SnackbarHostState = remember { SnackbarHostState() },
    bottomBar: @Composable () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    var naming by remember { mutableStateOf<List<Serving>?>(null) }
    Scaffold(containerColor = scheme.background, bottomBar = bottomBar, snackbarHost = { SnackbarHost(snackbar) }) { padding ->
        if (data == null) return@Scaffold
        val day = remember(data.entries, date) { FoodStats.day(data.entries, date) }
        val isToday = date == data.today
        val next = if (isToday) FoodStats.nextMeal(day, hour) else Meal.entries.firstOrNull { day.byMeal[it].orEmpty().isEmpty() }
        val offered = next?.takeIf { day.byMeal[it].orEmpty().isEmpty() }
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.food_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                    Text(Dates.weekdayDayMonth(date), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                }
                IconButton(onClick = { actions.onDate(date.minusDays(1)) }) { Icon(TapasIcons.Back, contentDescription = stringResource(R.string.previous_day)) }
                IconButton(onClick = { actions.onDate(date.plusDays(1)) }, enabled = !isToday) { Icon(TapasIcons.Forward, contentDescription = stringResource(R.string.next_day)) }
            }
            Thali(day, data.plan, offered, actions.onAdd)
            MacroBars(day.total, data.plan, Modifier.padding(horizontal = 12.dp))
            if (data.plan == null) {
                CardColumn {
                    Text(stringResource(R.string.food_set_plan_title), style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.food_set_plan_body), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    Button(onClick = actions.onPlan, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(R.string.food_set_plan)) }
                }
            }
            if (offered != null) NextMealCard(offered, day, data.plan, actions)
            data.plan?.let { EnergyCard(it, Energy.day(it, data.workouts[date] ?: 0.0, day.total.kcal), day, isToday) }
            Meal.entries.forEach { meal ->
                val entries = day.byMeal[meal].orEmpty()
                if (entries.isNotEmpty()) MealCard(meal, entries, actions) { naming = entries.map { it.serving } }
            }
            CardColumn {
                data.water?.let { w ->
                    LinkRow(
                        stringResource(R.string.food_water),
                        stringResource(R.string.total_units, w.on(date), stringResource(R.string.food_of, "${w.target} ${w.habit.unit.orEmpty()}").trim()),
                    ) { actions.onOpenHabit(w.habit.id) }
                }
                val weight = data.weights.lastOrNull()?.kg ?: data.bodyweight
                LinkRow(stringResource(R.string.food_weight), weight?.let { stringResource(R.string.kg, kg(it)) } ?: stringResource(R.string.food_weight_none), actions.onWeight)
                LinkRow(stringResource(R.string.food_week), "", actions.onWeek)
                data.plan?.let { LinkRow(stringResource(R.string.food_plan_open), stringResource(R.string.food_kcal, whole(it.kcal.toDouble())), actions.onPlan) }
            }
        }
    }
    naming?.let { servings ->
        NameDialog(
            title = stringResource(R.string.food_save_as_meal),
            label = stringResource(R.string.food_meal_name),
            onDismiss = { naming = null },
        ) {
            actions.onSaveMeal(it, servings)
            naming = null
        }
    }
}

@Composable
private fun NextMealCard(meal: Meal, day: DaySummary, plan: FoodPlan?, actions: FoodActions) {
    val scheme = MaterialTheme.colorScheme
    CardColumn {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(mealName(meal), style = MaterialTheme.typography.titleMedium)
                val room = plan?.let { FoodStats.room(day, it, meal) }
                Text(
                    if (room == null) stringResource(R.string.food_nothing_logged) else stringResource(R.string.food_room, whole(room.kcal), whole(room.protein)),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
            if (plan != null) OutlinedButton(onClick = { actions.onIdeas(meal) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.food_ideas)) }
            Button(onClick = { actions.onAdd(meal) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.food_add)) }
        }
    }
}

@Composable
private fun MealCard(meal: Meal, entries: List<FoodEntry>, actions: FoodActions, onSave: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    CardColumn {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(mealName(meal), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.food_kcal, whole(entries.sumOf { it.serving.nutrients.kcal })),
                style = MaterialTheme.typography.bodyMedium.tabular,
                color = scheme.onSurfaceVariant,
            )
        }
        Column {
            entries.forEach { e ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { actions.onEdit(e) },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(e.serving.name, style = MaterialTheme.typography.bodyLarge)
                        amount(e.serving).takeIf { it.isNotEmpty() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
                    }
                    Text(whole(e.serving.nutrients.kcal), style = MaterialTheme.typography.bodyLarge.tabular)
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = { actions.onAdd(meal) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.food_add)) }
            if (entries.size > 1) TextButton(onClick = onSave, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.food_save_as_meal)) }
        }
    }
}

/** Used against eaten for the day. Workouts are the ones finished in Train. */
@Composable
private fun EnergyCard(plan: FoodPlan, e: DayEnergy, day: DaySummary, isToday: Boolean) {
    val scheme = MaterialTheme.colorScheme
    CardColumn {
        Text(stringResource(R.string.energy_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
        EnergyRow(stringResource(R.string.energy_resting), e.resting)
        EnergyRow(stringResource(R.string.energy_everyday), e.everyday)
        EnergyRow(stringResource(R.string.energy_workouts), e.workouts)
        EnergyRow(stringResource(if (isToday) R.string.energy_used_today else R.string.energy_used), e.used, strong = true)
        if (day.logged) {
            EnergyRow(stringResource(R.string.energy_eaten), e.eaten)
            val label = when {
                e.deficit < 0 -> R.string.energy_surplus
                isToday -> R.string.energy_deficit_today
                else -> R.string.energy_deficit
            }
            EnergyRow(stringResource(label), abs(e.deficit), strong = true)
        }
        val aim = plan.maintenance - plan.kcal
        val note = when {
            isToday && day.logged && e.deficit > 0 && aim >= 50 -> stringResource(R.string.energy_note_aim, whole(aim.toDouble()))
            isToday && day.logged && e.deficit > 0 -> stringResource(R.string.energy_note_today)
            !isToday && e.eaten < LOW_DAY && day.byMeal.count { it.value.isNotEmpty() } >= 3 -> stringResource(R.string.energy_note_low)
            else -> null
        }
        if (note != null) Text(note, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
    }
}

/** Under the lowest plan Tapas makes for anyone. */
private const val LOW_DAY = 1200

@Composable
private fun EnergyRow(label: String, kcal: Int, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge)
        Text(stringResource(R.string.food_kcal, whole(kcal.toDouble())), style = (if (strong) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyLarge).tabular)
    }
}

@Composable
private fun LinkRow(label: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyMedium.tabular, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Icon(TapasIcons.Forward, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun NameDialog(title: String, label: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(name, { name = it.take(60) }, label = { Text(label) }, singleLine = true) },
        confirmButton = { TextButton(onClick = { onSave(name) }, enabled = name.isNotBlank()) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

internal fun sampleFoodData(): FoodData {
    val today = LocalDate.of(2026, 12, 15)
    fun e(id: Long, meal: Meal, name: String, portion: String, kcal: Double, protein: Double) =
        FoodEntry(id, today, meal, Serving(null, name, portion, 1.0, 150.0, Nutrients(kcal, protein, kcal / 8, kcal / 30, 4.0)))
    return FoodData(
        today, Settings(), FoodProfile(), FoodPlan(2150, 115, 287, 60, 30, 2590, -0.4, resting = 1672, everyday = 836, training = 82), emptyList(), emptyList(),
        listOf(
            e(1, Meal.BREAKFAST, "Poha", "bowl", 280.0, 5.0), e(2, Meal.BREAKFAST, "Boiled egg", "egg", 78.0, 6.0),
            e(3, Meal.LUNCH, "Roti, no ghee", "medium", 206.0, 6.0), e(4, Meal.LUNCH, "Dal tadka", "katori", 145.0, 7.0),
        ),
        emptyList(), emptyList(), 72.0, null,
    )
}

@ThemePreviews
@Composable
private fun FoodPreview() = TapasTheme {
    val data = sampleFoodData()
    FoodScreen(data, data.today, hour = 19, actions = FoodActions())
}
