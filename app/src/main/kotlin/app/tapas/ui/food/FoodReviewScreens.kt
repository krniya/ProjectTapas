package app.tapas.ui.food

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapas.R
import app.tapas.domain.food.Diet
import app.tapas.domain.food.Energy
import app.tapas.domain.food.FoodPlan
import app.tapas.domain.food.FoodStats
import app.tapas.domain.food.Meal
import app.tapas.domain.food.MealIdea
import app.tapas.domain.food.Serving
import app.tapas.domain.food.WeekSummary
import app.tapas.ui.Dates
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import app.tapas.ui.train.CardColumn
import java.time.LocalDate
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

// --- Ideas --------------------------------------------------------------------------------

@Composable
fun FoodIdeasRoute(date: LocalDate, meal: Meal, onBack: () -> Unit) {
    val vm = foodVm()
    val data by vm.data.collectAsStateWithLifecycle()
    data?.let { d -> FoodIdeasScreen(d, date, meal, onBack) { vm.log(date, meal, it, onBack) } }
}

@Composable
fun FoodIdeasScreen(data: FoodData, date: LocalDate, meal: Meal, onBack: () -> Unit, onAdd: (List<Serving>) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var diet by rememberSaveable { mutableStateOf(data.diet) }
    val plan = data.plan
    val room = plan?.let { FoodStats.room(FoodStats.day(data.entries, date), it, meal) }
    FoodScaffold(
        stringResource(R.string.food_fits_title, mealName(meal).lowercase()),
        room?.let { stringResource(R.string.food_room, whole(it.kcal), whole(it.protein)) },
        onBack,
    ) {
        if (room == null) {
            Text(stringResource(R.string.food_fits_no_plan), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge)
            return@FoodScaffold
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            DietOrder.forEach { o -> FilterChip(selected = diet == o, onClick = { diet = o }, label = { Text(dietName(o)) }, modifier = Modifier.heightIn(min = 48.dp)) }
        }
        val mine = remember(data.meals, data.byRef) {
            // Saved meals are ideas too, for any meal they're logged at.
            data.meals.map { m -> MealIdea(m.name, Meal.entries.toSet(), m.servings, m.servings.maxOfOrNull { data.byRef[it.ref]?.diet ?: Diet.ANY } ?: Diet.ANY) }
        }
        val ideas = remember(data.ideas, mine, room, diet) { FoodStats.ideas(mine + data.ideas, meal, room, diet).take(8) }
        if (ideas.isEmpty()) Text(stringResource(R.string.food_fits_none), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge)
        ideas.forEach { idea ->
            CardColumn {
                Text(idea.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)
                Text(
                    idea.servings.joinToString(", ") { "${it.name.substringBefore(',')} ${amount(it)}" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.idea_macros, whole(idea.nutrients.kcal), whole(idea.nutrients.protein)), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall.tabular)
                    OutlinedButton(onClick = { onAdd(idea.servings) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = idea.name }) { Text(stringResource(R.string.food_add)) }
                }
            }
        }
        Text(stringResource(R.string.food_fits_note), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}

// --- Week ---------------------------------------------------------------------------------

@Composable
fun FoodWeekRoute(onBack: () -> Unit) {
    val vm = foodVm()
    val data by vm.data.collectAsStateWithLifecycle()
    data?.let { FoodWeekScreen(it, onBack) }
}

@Composable
fun FoodWeekScreen(data: FoodData, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var back by rememberSaveable { mutableIntStateOf(0) }
    val thisWeek = data.today.with(TemporalAdjusters.previousOrSame(data.settings.weekStart))
    val start = thisWeek.minusWeeks(back.toLong())
    val plan = data.plan
    val week = remember(data.entries, start, plan, data.today) { FoodStats.week(data.entries, start, plan, data.today) }
    FoodScaffold(
        stringResource(R.string.food_week),
        null,
        onBack,
    ) {
        Row(Modifier.padding(start = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(Dates.range(start, start.plusDays(6)), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            IconButton(onClick = { back++ }) { Icon(TapasIcons.Back, contentDescription = stringResource(R.string.week_previous)) }
            IconButton(onClick = { back-- }, enabled = back > 0) { Icon(TapasIcons.Forward, contentDescription = stringResource(R.string.week_next)) }
        }
        val avg = week.average
        if (avg == null) {
            Text(stringResource(R.string.week_empty), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            return@FoodScaffold
        }
        CardColumn {
            Text(whole(avg.kcal), style = MaterialTheme.typography.displaySmall.tabular)
            Text(
                if (plan == null) stringResource(R.string.week_average) else stringResource(R.string.week_average_plan, whole(plan.kcal.toDouble())),
                style = MaterialTheme.typography.bodyMedium,
                color = scheme.onSurfaceVariant,
            )
            if (plan != null) {
                val days = week.days.filter { it.logged && !(week.withoutToday && it.date == data.today) }
                val deficit = days.map { Energy.day(plan, data.workouts[it.date] ?: 0.0, it.total.kcal).deficit }.average().roundToInt()
                Text(
                    stringResource(if (deficit < 0) R.string.week_surplus else R.string.week_deficit, whole(abs(deficit).toDouble())),
                    style = MaterialTheme.typography.titleSmall,
                )
            }
            WeekBars(week, plan)
            if (week.withoutToday) Text(stringResource(R.string.week_without_today), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        CardColumn {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                GoalBar(stringResource(R.string.nutrient_protein), avg.protein, plan?.protein, Modifier.weight(1f))
                GoalBar(stringResource(R.string.nutrient_carbs), avg.carbs, plan?.carbs, Modifier.weight(1f))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                GoalBar(stringResource(R.string.nutrient_fat), avg.fat, plan?.fat, Modifier.weight(1f))
                GoalBar(stringResource(R.string.nutrient_fibre), avg.fibre, plan?.fibre, Modifier.weight(1f))
            }
        }
        if (week.topProtein.isNotEmpty()) {
            CardColumn {
                Text(stringResource(R.string.week_protein_from), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                week.topProtein.forEach { (name, g) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Text(stringResource(R.string.grams, whole(g)), style = MaterialTheme.typography.bodyLarge.tabular)
                    }
                }
            }
        }
        if (plan != null) {
            val close = pluralStringResource(R.plurals.week_close, week.loggedDays, week.closeDays, week.loggedDays)
            val short = (plan.protein - avg.protein).roundToInt()
            val advice = if (short >= 8) {
                val fill = stringResource(
                    when (data.diet) {
                        Diet.VEGAN -> R.string.week_fill_VEGAN
                        Diet.VEG -> R.string.week_fill_VEG
                        Diet.EGG -> R.string.week_fill_EGG
                        Diet.ANY -> R.string.week_fill_ANY
                    },
                )
                stringResource(R.string.week_protein_short, short, fill)
            } else {
                stringResource(R.string.week_protein_good)
            }
            Text("$close $advice", Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

/** Calories each day against the plan's dashed line. Days well off plan are paler, never red. */
@Composable
private fun WeekBars(week: WeekSummary, plan: FoodPlan?) {
    val colors = TapasTheme.colors
    val scheme = MaterialTheme.colorScheme
    val top = max(week.days.maxOf { it.total.kcal }, (plan?.kcal ?: 0).toDouble()) * 1.04
    val names = week.days.map { it.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault()) }
    val parts = week.days.mapIndexed { i, d -> if (d.logged) stringResource(R.string.week_bar, names[i], whole(d.total.kcal)) else stringResource(R.string.week_bar_none, names[i]) }
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = parts.joinToString(". ") }) {
        Row(Modifier.fillMaxWidth()) {
            week.days.forEach { d ->
                Text(if (d.logged) whole(d.total.kcal) else "", Modifier.weight(1f), style = MaterialTheme.typography.labelSmall.tabular, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1)
            }
        }
        Canvas(Modifier.fillMaxWidth().padding(top = 6.dp).height(130.dp)) {
            val slot = size.width / 7
            val bar = 26.dp.toPx().coerceAtMost(slot * 0.7f)
            val r = CornerRadius(8.dp.toPx())
            week.days.forEachIndexed { i, d ->
                if (!d.logged) return@forEachIndexed
                val h = (size.height * d.total.kcal / top).toFloat().coerceAtLeast(4f)
                val left = slot * i + (slot - bar) / 2
                val shape = Path().apply { addRoundRect(RoundRect(Rect(left, size.height - h, left + bar, size.height), topLeft = r, topRight = r)) }
                drawPath(shape, if (plan == null || FoodStats.isClose(d.total.kcal, plan.kcal)) colors.heat[4] else colors.heat[2])
            }
            if (plan != null) {
                val y = (size.height * (1 - plan.kcal / top)).toFloat()
                drawLine(colors.guru, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
            week.days.forEach { d ->
                Text(d.date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
        }
    }
}

@ThemePreviews
@Composable
private fun WeekPreview() = TapasTheme { FoodWeekScreen(sampleFoodData()) {} }
