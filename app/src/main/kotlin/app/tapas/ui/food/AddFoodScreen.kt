package app.tapas.ui.food

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapas.R
import app.tapas.domain.food.Food
import app.tapas.domain.food.FoodEntry
import app.tapas.domain.food.FoodSearch
import app.tapas.domain.food.FoodStats
import app.tapas.domain.food.Meal
import app.tapas.domain.food.Nutrients
import app.tapas.domain.food.SavedMeal
import app.tapas.domain.food.Serving
import app.tapas.domain.food.total
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import java.time.LocalDate

private enum class AddTab { USUAL, MEALS, OWN, ALL }

/** Foods logged before, most used for [meal] first, each with the amount used last time. */
internal fun usual(entries: List<FoodEntry>, byRef: Map<String, Food>, meal: Meal): List<Pair<Food, Serving>> =
    entries.filter { it.serving.ref in byRef }
        .groupBy { it.serving.ref!! }
        .map { (ref, list) -> Triple(byRef.getValue(ref), list.maxBy { it.id }.serving, list.sumOf { if (it.meal == meal) 3.0 else 1.0 }) }
        .sortedByDescending { it.third }
        .take(30)
        .map { it.first to it.second }

@Composable
fun AddFoodRoute(date: LocalDate, meal: Meal, onClose: () -> Unit, onOwnFood: (Long, Boolean) -> Unit) {
    val vm = foodVm()
    val data by vm.data.collectAsStateWithLifecycle()
    data?.let { d ->
        AddFoodScreen(
            data = d,
            date = date,
            meal = meal,
            onClose = onClose,
            onAdd = { vm.log(date, meal, it, onClose) },
            onOwnFood = onOwnFood,
            onDeleteMeal = { vm.deleteMeal(it) },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddFoodScreen(
    data: FoodData,
    date: LocalDate,
    meal: Meal,
    onClose: () -> Unit,
    onAdd: (List<Serving>) -> Unit,
    onOwnFood: (Long, Boolean) -> Unit,
    onDeleteMeal: (SavedMeal) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = TapasTheme.colors
    var query by rememberSaveable { mutableStateOf("") }
    var tab by rememberSaveable { mutableStateOf(AddTab.USUAL) }
    var quick by rememberSaveable { mutableStateOf(false) }
    // Picked foods by ref; a list because an amount can bring its own ghee.
    var picked by remember { mutableStateOf(linkedMapOf<String, List<Serving>>()) }
    var portionFor by remember { mutableStateOf<Food?>(null) }
    val often = remember(data.entries, data.foods, meal) { usual(data.entries, data.byRef, meal) }
    val lastUsed = remember(often) { often.associate { it.first.ref to it.second } }
    val everything = remember(data.foods, data.diet) { FoodSearch.find(data.foods, "", data.diet) }
    val found = remember(query, data.foods, data.diet) {
        // A search looks everywhere, but foods that suit the person's diet come first.
        if (query.isBlank()) emptyList() else FoodSearch.find(data.foods, query).sortedBy { if (data.diet.accepts(it.diet)) 0 else 1 }
    }
    val shown: List<Food> = when {
        query.isNotBlank() -> found
        tab == AddTab.USUAL -> often.map { it.first }.ifEmpty { everything }
        tab == AddTab.OWN -> data.foods.filter { it.own }
        tab == AddTab.ALL -> everything
        else -> emptyList()
    }
    fun starting(food: Food): List<Serving> = listOf(lastUsed[food.ref]?.let { s -> s.takeIf { it.grams > 0 }?.let { Serving(food.ref, food.name, it.portion, it.quantity, it.grams, food.nutrients(it.grams)) } } ?: Serving.of(food, food.portions.first(), 1.0))
    fun pick(key: String, servings: List<Serving>?) {
        val next = LinkedHashMap(picked)
        if (servings == null) next.remove(key) else next[key] = servings
        picked = next
    }

    Scaffold(
        containerColor = scheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.food_add_to, mealName(meal).lowercase()), style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = { IconButton(onClick = onClose) { Icon(TapasIcons.Close, contentDescription = stringResource(R.string.close)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = scheme.background),
            )
        },
        bottomBar = {
            if (picked.isNotEmpty()) {
                val servings = picked.values.flatten()
                val n = servings.map { it.nutrients }.total()
                val left = data.plan?.let { it.kcal - FoodStats.day(data.entries, date).total.kcal - n.kcal }
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                        .background(colors.sheet)
                        .imePadding()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(pluralStringResource(R.plurals.food_picked, servings.size, servings.size, whole(n.kcal)), style = MaterialTheme.typography.titleMedium)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.food_picked_protein, whole(n.protein)), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                        if (left != null) {
                            Text(
                                if (left >= 0) stringResource(R.string.food_left_after, whole(left)) else stringResource(R.string.food_over_after, whole(-left)),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                    Button(onClick = { onAdd(servings) }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                        Text(stringResource(R.string.food_add_to, mealName(meal).lowercase()))
                    }
                }
            }
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding)) {
            item(key = "search") {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(60) },
                    placeholder = { Text(stringResource(R.string.food_search)) },
                    leadingIcon = { Icon(TapasIcons.Search, contentDescription = null) },
                    trailingIcon = if (query.isEmpty()) null else ({ IconButton(onClick = { query = "" }) { Icon(TapasIcons.Close, contentDescription = stringResource(R.string.close)) } }),
                    singleLine = true,
                    shape = CircleShape,
                    colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = colors.sheet, unfocusedContainerColor = colors.sheet, unfocusedBorderColor = colors.hairline),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                )
            }
            item(key = "tabs") {
                Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (query.isBlank()) {
                        listOf(
                            AddTab.USUAL to R.string.food_tab_usual, AddTab.MEALS to R.string.food_tab_meals,
                            AddTab.OWN to R.string.food_tab_own, AddTab.ALL to R.string.food_tab_all,
                        ).forEach { (t, label) ->
                            FilterChip(selected = tab == t, onClick = { tab = t }, label = { Text(stringResource(label)) }, modifier = Modifier.heightIn(min = 48.dp))
                        }
                    }
                }
            }
            val note = when {
                query.isNotBlank() -> R.string.food_no_match.takeIf { found.isEmpty() }
                tab == AddTab.USUAL && often.isEmpty() -> R.string.food_usual_empty
                tab == AddTab.MEALS && data.meals.isEmpty() -> R.string.food_meals_empty
                tab == AddTab.OWN && shown.isEmpty() -> R.string.food_own_empty
                else -> null
            }
            if (note != null) {
                item(key = "note") {
                    // Only the no-match text uses the query; the others ignore it.
                    Text(stringResource(note, query.trim()), Modifier.padding(horizontal = 24.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
            if (query.isNotBlank() || tab == AddTab.OWN) {
                item(key = "make") {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onOwnFood(0, false) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.food_new_food)) }
                        OutlinedButton(onClick = { onOwnFood(0, true) }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.food_new_recipe)) }
                    }
                }
            }
            if (query.isBlank() && tab == AddTab.MEALS) {
                items(data.meals, key = { "m${it.id}" }) { m ->
                    val key = "meal:${m.id}"
                    PickRow(
                        name = m.name,
                        detail = m.servings.joinToString(", ") { it.name },
                        kcal = m.nutrients.kcal,
                        picked = key in picked,
                        onToggle = { pick(key, if (key in picked) null else m.servings) },
                        onOpen = null,
                        onDelete = { onDeleteMeal(m) },
                    )
                }
            } else {
                items(shown, key = { it.ref }) { f ->
                    val servings = picked[f.ref] ?: starting(f)
                    PickRow(
                        name = f.name,
                        detail = servings.joinToString(", ") { if (it.ref == f.ref) amount(it) else "${it.name} ${amount(it)}" },
                        kcal = servings.sumOf { it.nutrients.kcal },
                        picked = f.ref in picked,
                        onToggle = { pick(f.ref, if (f.ref in picked) null else servings) },
                        onOpen = { portionFor = f },
                        onEdit = if (f.own && tab == AddTab.OWN && query.isBlank()) ({ onOwnFood(f.ref.removePrefix("c:").toLong(), f.recipe) }) else null,
                    )
                }
            }
            item(key = "quick") {
                TextButton(onClick = { quick = true }, modifier = Modifier.padding(horizontal = 12.dp).heightIn(min = 48.dp)) { Text(stringResource(R.string.food_quick_title)) }
            }
        }
    }

    portionFor?.let { f ->
        val before = picked[f.ref]
        PortionSheet(
            food = f,
            start = (before ?: starting(f)).first(),
            ghee = data.byRef["b:ghee"]?.takeIf { f.group in WithGhee },
            confirm = { stringResource(R.string.food_add_kcal, whole(it.kcal)) },
            onDone = {
                pick(f.ref, it)
                portionFor = null
            },
            onDismiss = { portionFor = null },
        )
    }
    if (quick) {
        val fallback = stringResource(R.string.food_quick_default)
        QuickAddDialog(onDismiss = { quick = false }) { name, n ->
            val label = name.ifBlank { fallback }
            pick("quick:${picked.size}:$label", listOf(Serving(null, label, "serving", 1.0, 100.0, n)))
            quick = false
        }
    }
}

/** Home dishes people finish with a spoon of ghee. */
private val WithGhee = setOf("bread", "rice", "dal", "sabzi", "breakfast", "own")

@Composable
private fun PickRow(
    name: String,
    detail: String,
    kcal: Double,
    picked: Boolean,
    onToggle: () -> Unit,
    onOpen: (() -> Unit)?,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val colors = TapasTheme.colors
    Row(
        Modifier
            .fillMaxWidth()
            .background(colors.sheet)
            .clickable(onClick = onOpen ?: onToggle)
            .heightIn(min = 60.dp)
            .padding(start = 24.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 2)
        }
        if (onEdit != null) TextButton(onClick = onEdit, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.edit)) }
        if (onDelete != null) TextButton(onClick = onDelete, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.delete)) }
        Text(whole(kcal), style = MaterialTheme.typography.bodyLarge.tabular)
        val label = stringResource(if (picked) R.string.food_unpick else R.string.food_pick, name)
        IconButton(onClick = onToggle, modifier = Modifier.size(48.dp).semantics { contentDescription = label }) {
            Box(
                Modifier.size(36.dp).clip(CircleShape)
                    .background(if (picked) colors.heat[4] else colors.sheet)
                    .border(2.dp, if (picked) colors.heat[4] else colors.beadOutline, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(if (picked) TapasIcons.Check else TapasIcons.Plus, contentDescription = null, tint = if (picked) colors.sheet else scheme.onSurface, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
private fun QuickAddDialog(onDismiss: () -> Unit, onAdd: (String, Nutrients) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var kcal by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    val energy = kcal.toDoubleOrNull()?.takeIf { it in 1.0..5000.0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.food_quick_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberBox(stringResource(R.string.own_kcal), kcal) { kcal = it }
                NumberBox(stringResource(R.string.own_protein), protein) { protein = it }
                OutlinedTextField(name, { name = it.take(60) }, label = { Text(stringResource(R.string.food_quick_name)) }, singleLine = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { energy?.let { onAdd(name.trim(), Nutrients(it, protein.toDoubleOrNull() ?: 0.0)) } }, enabled = energy != null) { Text(stringResource(R.string.food_add)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** An outlined number field; commas become points so both keyboards work. */
@Composable
fun NumberBox(label: String, value: String, modifier: Modifier = Modifier, error: Boolean = false, onValue: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = { new -> onValue(new.replace(',', '.').filter { it.isDigit() || it == '.' }.take(7)) },
        label = { Text(label) },
        singleLine = true,
        isError = error,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = modifier,
    )
}

@ThemePreviews
@Composable
private fun AddFoodPreview() = TapasTheme {
    val data = sampleFoodData()
    AddFoodScreen(data, data.today, Meal.DINNER, {}, {}, { _, _ -> }, {})
}
