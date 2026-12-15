package app.tapas.ui.food

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tapas.R
import app.tapas.domain.food.DaySummary
import app.tapas.domain.food.Diet
import app.tapas.domain.food.Food
import app.tapas.domain.food.FoodPlan
import app.tapas.domain.food.Meal
import app.tapas.domain.food.Nutrients
import app.tapas.domain.food.Portion
import app.tapas.domain.food.Serving
import app.tapas.domain.food.total
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import app.tapas.ui.train.NumberCell
import app.tapas.ui.train.kg
import java.text.NumberFormat
import kotlin.math.roundToInt

// --- Labels -------------------------------------------------------------------------------

// Spelled out rather than looked up by name, so release resource shrinking keeps every string.

@Composable
fun mealName(m: Meal): String = stringResource(
    when (m) {
        Meal.BREAKFAST -> R.string.meal_BREAKFAST
        Meal.LUNCH -> R.string.meal_LUNCH
        Meal.SNACKS -> R.string.meal_SNACKS
        Meal.DINNER -> R.string.meal_DINNER
    },
)

@Composable
fun dietName(d: Diet): String = stringResource(
    when (d) {
        Diet.ANY -> R.string.diet_ANY
        Diet.VEG -> R.string.diet_VEG
        Diet.EGG -> R.string.diet_EGG
        Diet.VEGAN -> R.string.diet_VEGAN
    },
)

/** Groups that are mostly home-cooked dishes, whose numbers come from typical recipes. */
private val Cooked = setOf("bread", "rice", "dal", "sabzi", "paneer", "meat", "egg", "breakfast", "snack", "side", "sweet")

/** Chips from widest to strictest, the order people think of them in. */
val DietOrder = listOf(Diet.ANY, Diet.EGG, Diet.VEG, Diet.VEGAN)

/** 2150.4 → "2,150" in the phone's own number style. */
fun whole(value: Double): String = NumberFormat.getIntegerInstance().format(value.roundToInt())

/** 1.5 → "1½"; amounts people say out loud, for household measures. */
fun quantity(value: Double): String {
    val n = value.toInt()
    val mark = when (((value - n) * 100).roundToInt()) {
        25 -> "¼"
        50 -> "½"
        75 -> "¾"
        0 -> ""
        else -> return kg(value)
    }
    return if (n == 0 && mark.isNotEmpty()) mark else "$n$mark"
}

private const val GRAMS = "g"

/** The ref of a stand-in food for a quick add, which has calories but no known weight. */
const val UNWEIGHED = "quick"

/** "1½ katori", "120 g", or nothing for a quick add. */
fun amount(s: Serving): String = when {
    s.grams <= 0 -> ""
    s.portion == GRAMS -> "${kg(s.grams)} g"
    else -> "${quantity(s.quantity)} ${unit(s.portion, s.quantity)}"
}

private val Plurals = listOf("piece", "egg", "white", "yolk", "slice", "cup", "bowl", "plate", "cube", "scoop", "roll", "handful", "square", "mug", "ball", "stalk", "clove", "bar", "can", "pack", "serving")
    .associateWith { "${it}s" } + mapOf("glass" to "glasses", "sandwich" to "sandwiches")

/** "2 eggs", but "2 katori" and "2 medium", as people say them. */
fun unit(portion: String, quantity: Double): String = if (quantity > 1) Plurals[portion] ?: portion else portion

// --- Screen frame ----------------------------------------------------------------------------

/** The frame of a Food sub-screen: back arrow, title, then scrolling content. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoodScaffold(
    title: String,
    subtitle: String?,
    onBack: () -> Unit,
    actions: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Scaffold(
        containerColor = scheme.background,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = { IconButton(onClick = onBack) { Icon(TapasIcons.Back, contentDescription = stringResource(R.string.back)) } },
                actions = { actions() },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = scheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp)) {
                Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant) }
            }
            content()
        }
    }
}

// --- Thali -----------------------------------------------------------------------------------

private const val W = 366f
private const val H = 276f
private const val PLATE = 136f
private const val BOWL = 34f
private const val REACH = 66.5f

/**
 * The day as a thali seen from above: four bowls, one a meal, each dyed as full as the meal is
 * against its share of the plan. Tapping a bowl adds to that meal. [next] wears the turmeric rim.
 */
@Composable
fun Thali(day: DaySummary, plan: FoodPlan?, next: Meal?, onMeal: (Meal) -> Unit, modifier: Modifier = Modifier) {
    val colors = TapasTheme.colors
    val scheme = MaterialTheme.colorScheme
    val eaten = day.total.kcal
    val left = plan?.let { it.kcal - eaten }
    val number = whole(if (left == null) eaten else kotlin.math.abs(left))
    val unit = stringResource(
        when {
            left == null -> R.string.food_kcal_eaten
            left < 0 -> R.string.food_kcal_over
            else -> R.string.food_kcal_left
        },
    )
    val summary = stringResource(R.string.food_thali, number, unit)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val u = maxWidth / W
        Box(Modifier.fillMaxWidth().height(u * H)) {
            Canvas(Modifier.fillMaxSize()) {
                val c = Offset(size.width / 2, size.height / 2)
                val s = size.width / W
                drawCircle(colors.sheet, PLATE * s, c)
                drawCircle(colors.heat[1].copy(alpha = 0.6f), PLATE * s, c, style = Stroke(1.2f * s))
                drawCircle(colors.hairline, (PLATE - 9) * s, c, style = Stroke(1f * s))
                Meal.entries.forEach { meal ->
                    val (dx, dy) = place(meal)
                    val centre = Offset(c.x + dx * REACH * s, c.y + dy * REACH * s)
                    val r = BOWL * s
                    val fraction = fill(day, plan, meal)
                    val empty = day.byMeal[meal].orEmpty().isEmpty()
                    drawCircle(if (empty) colors.sheet else colors.beadTrack, r, centre)
                    if (fraction > 0) {
                        val box = Rect(centre, r)
                        clipPath(Path().apply { addOval(box) }) {
                            drawRect(colors.heat[4], Offset(box.left, box.bottom - box.height * fraction), Size(box.width, box.height * fraction))
                        }
                    }
                    if (meal == next) drawCircle(colors.guru, r, centre, style = Stroke(3f * s))
                    else drawCircle(colors.heat[1], r + 2 * s, centre, style = Stroke(1.2f * s))
                }
            }
            Column(
                Modifier.align(Alignment.Center).width(u * 130).clearAndSetSemantics { contentDescription = summary },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(number, style = MaterialTheme.typography.displaySmall.tabular, maxLines = 1)
                Text(unit, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center, maxLines = 1)
            }
            Meal.entries.forEach { meal ->
                val (dx, dy) = place(meal)
                val kcal = day.meal(meal).kcal
                val empty = day.byMeal[meal].orEmpty().isEmpty()
                val name = mealName(meal)
                val label = stringResource(R.string.food_bowl, name, whole(kcal))
                Box(
                    Modifier
                        .align(Alignment.Center)
                        .offset(u * (dx * REACH), u * (dy * REACH))
                        .size(u * (BOWL * 2))
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { onMeal(meal) }
                        .clearAndSetSemantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    if (empty) Icon(TapasIcons.Plus, contentDescription = null, tint = scheme.onSurface)
                    else Text(
                        whole(kcal),
                        style = MaterialTheme.typography.titleMedium.tabular,
                        // The number sits at the middle, so it's over dye once the bowl is past half.
                        color = if (fill(day, plan, meal) >= 0.58f) colors.sheet else scheme.onSurface,
                    )
                }
                val share = plan?.mealKcal(meal)
                Column(
                    Modifier
                        .align(
                            when (meal) {
                                Meal.BREAKFAST -> Alignment.TopStart
                                Meal.LUNCH -> Alignment.TopEnd
                                Meal.SNACKS -> Alignment.BottomStart
                                Meal.DINNER -> Alignment.BottomEnd
                            },
                        )
                        .padding(horizontal = 6.dp)
                        .clearAndSetSemantics {},
                    horizontalAlignment = if (dx < 0) Alignment.Start else Alignment.End,
                ) {
                    Text(name, style = MaterialTheme.typography.labelLarge)
                    if (share != null) {
                        val text = whole(share.toDouble())
                        Text(
                            stringResource(if (empty) R.string.food_planned else R.string.food_of, text),
                            style = MaterialTheme.typography.labelSmall.tabular,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

private fun place(meal: Meal): Pair<Float, Float> = when (meal) {
    Meal.BREAKFAST -> -1f to -1f
    Meal.LUNCH -> 1f to -1f
    Meal.SNACKS -> -1f to 1f
    Meal.DINNER -> 1f to 1f
}

private fun fill(day: DaySummary, plan: FoodPlan?, meal: Meal): Float {
    if (day.byMeal[meal].orEmpty().isEmpty()) return 0f
    val share = plan?.mealKcal(meal) ?: return 1f
    return (day.meal(meal).kcal / share).toFloat().coerceIn(0.04f, 1f)
}

// --- Nutrients --------------------------------------------------------------------------------

/** Protein, carbs and fat against the plan, or plain amounts without one. */
@Composable
fun MacroBars(n: Nutrients, plan: FoodPlan?, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        GoalBar(stringResource(R.string.nutrient_protein), n.protein, plan?.protein, Modifier.weight(1f))
        GoalBar(stringResource(R.string.nutrient_carbs), n.carbs, plan?.carbs, Modifier.weight(1f))
        GoalBar(stringResource(R.string.nutrient_fat), n.fat, plan?.fat, Modifier.weight(1f))
    }
}

@Composable
fun GoalBar(name: String, value: Double, goal: Int?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val colors = TapasTheme.colors
    val amount = if (goal == null) stringResource(R.string.grams, whole(value)) else whole(value)
    val of = goal?.let { stringResource(R.string.nutrient_of_goal, it) }.orEmpty()
    Column(modifier.clearAndSetSemantics { contentDescription = "$name, $amount $of" }) {
        Text(name, style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(amount, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleSmall.tabular, maxLines = 1)
            Text(of, Modifier.alignByBaseline(), style = MaterialTheme.typography.labelSmall.tabular, color = scheme.onSurfaceVariant, maxLines = 1)
        }
        if (goal != null) {
            Box(Modifier.padding(top = 6.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(colors.beadTrack)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth((value / goal.coerceAtLeast(1)).toFloat().coerceIn(0f, 1f)).clip(CircleShape).background(colors.heat[3]))
            }
        }
    }
}

// --- Portion sheet ------------------------------------------------------------------------------

/**
 * Chooses how much of [food]: a household measure in halves, or grams. [start] fills in an
 * amount chosen earlier. Adding may also bring a serving of ghee, so [onDone] takes a list.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PortionSheet(
    food: Food,
    start: Serving?,
    ghee: Food?,
    confirm: @Composable (Nutrients) -> String,
    onDone: (List<Serving>) -> Unit,
    onDismiss: () -> Unit,
    onRemove: (() -> Unit)? = null,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = TapasTheme.colors.sheet,
    ) { PortionContent(food, start, ghee, confirm, onDone, onRemove) }
}

@Composable
private fun PortionContent(
    food: Food,
    start: Serving?,
    ghee: Food?,
    confirm: @Composable (Nutrients) -> String,
    onDone: (List<Serving>) -> Unit,
    onRemove: (() -> Unit)?,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = TapasTheme.colors
    val weighed = food.ref != UNWEIGHED
    val options = if (weighed) food.portions + Portion(GRAMS, 1.0) else food.portions
    // A portion that no longer exists (an edited food) falls back to grams, keeping the weight.
    val known = options.firstOrNull { it.name == start?.portion && it.grams * (start.quantity) in (start.grams - 0.5)..(start.grams + 0.5) }
    var portion by remember(food.ref) { mutableStateOf(known ?: if (start != null && start.grams > 0) options.last() else options.first()) }
    var count by remember(food.ref) { mutableDoubleStateOf(if (start == null) 1.0 else if (known != null) start.quantity else start.grams) }
    var extra by remember(food.ref) { mutableIntStateOf(0) }
    val inGrams = portion.name == GRAMS
    val step = if (inGrams) 10.0 else 0.5
    val least = if (inGrams) 5.0 else 0.5
    val servings = listOf(Serving.of(food, portion, count)) +
        if (extra > 0 && ghee != null) listOf(Serving.of(ghee, ghee.portions.first(), extra.toDouble())) else emptyList()
    val n = servings.map { it.nutrients }.total()
    Column(
        Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 20.dp).navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Text(food.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { p ->
                FilterChip(
                    selected = p == portion,
                    onClick = {
                        if (p != portion) {
                            val grams = portion.grams * count
                            count = if (p.name == GRAMS) (grams / 5).roundToInt() * 5.0 else 1.0
                            if (count < 5 && p.name == GRAMS) count = 5.0
                            portion = p
                        }
                    },
                    label = { Text(if (p.name == GRAMS) stringResource(R.string.food_grams_unit) else p.name.replaceFirstChar { it.uppercase() }) },
                    modifier = Modifier.heightIn(min = 48.dp),
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepButton(TapasIcons.Minus, stringResource(R.string.food_less), count - step >= least) { count -= step }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                if (inGrams) {
                    NumberCell(kg(count), { t -> t.toDoubleOrNull()?.takeIf { it in 1.0..5000.0 }?.let { count = it } }, stringResource(R.string.food_amount), Modifier.width(120.dp), decimal = true)
                    Text(stringResource(R.string.food_grams_unit), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                } else {
                    Text(quantity(count), style = MaterialTheme.typography.displayMedium)
                    Text(
                        if (weighed) stringResource(R.string.food_portion_about, unit(portion.name, count), whole(portion.grams * count)) else portion.name,
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            StepButton(TapasIcons.Plus, stringResource(R.string.food_more), count + step <= if (inGrams) 5000.0 else 20.0) { count += step }
        }
        NutrientPanel(n)
        if (ghee != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.food_extra_fat), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                (0..2).forEach { tsp ->
                    FilterChip(
                        selected = extra == tsp,
                        onClick = { extra = tsp },
                        label = { Text(if (tsp == 0) stringResource(R.string.food_extra_none) else stringResource(R.string.food_extra_tsp, tsp)) },
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }
        Button(onClick = { onDone(servings) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(confirm(n)) }
        if (onRemove != null) {
            TextButton(onClick = onRemove, modifier = Modifier.align(Alignment.CenterHorizontally).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.food_remove), color = scheme.error)
            }
        }
        if (food.group in Cooked) {
            Text(stringResource(R.string.food_estimate), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun StepButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(60.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = TapasTheme.colors.ground),
    ) { Icon(icon, contentDescription = label) }
}

/** kcal, protein, carbs, fat and fibre side by side. */
@Composable
fun NutrientPanel(n: Nutrients, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(TapasTheme.colors.ground).padding(14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        listOf(
            whole(n.kcal) to "kcal",
            stringResource(R.string.grams, whole(n.protein)) to stringResource(R.string.nutrient_protein),
            stringResource(R.string.grams, whole(n.carbs)) to stringResource(R.string.nutrient_carbs),
            stringResource(R.string.grams, whole(n.fat)) to stringResource(R.string.nutrient_fat),
            stringResource(R.string.grams, whole(n.fibre)) to stringResource(R.string.nutrient_fibre),
        ).forEach { (value, name) ->
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(value, style = MaterialTheme.typography.titleMedium.tabular)
                Text(name, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
            }
        }
    }
}
