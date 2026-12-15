package app.tapas.ui.food

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.clickable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import app.tapas.domain.food.Diet
import app.tapas.domain.food.Food
import app.tapas.domain.food.FoodSearch
import app.tapas.domain.food.Nutrients
import app.tapas.domain.food.Portion
import app.tapas.domain.food.RecipeItem
import app.tapas.domain.food.Recipes
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.train.CardColumn
import app.tapas.ui.train.NumberCell
import app.tapas.ui.train.kg

private fun num(text: String) = text.toDoubleOrNull()

/** Adds or edits one of the person's own foods: from a label, or as a recipe. */
@Composable
fun OwnFoodRoute(id: Long, recipe: Boolean, onDone: () -> Unit) {
    val vm = foodVm()
    val data by vm.data.collectAsStateWithLifecycle()
    var loaded by rememberSaveable { mutableStateOf(id == 0L) }
    var name by rememberSaveable { mutableStateOf("") }
    var diet by rememberSaveable { mutableStateOf(Diet.VEG) }
    var kcal by rememberSaveable { mutableStateOf("") }
    var protein by rememberSaveable { mutableStateOf("") }
    var carbs by rememberSaveable { mutableStateOf("") }
    var fat by rememberSaveable { mutableStateOf("") }
    var fibre by rememberSaveable { mutableStateOf("") }
    var portionName by rememberSaveable { mutableStateOf("") }
    var portionGrams by rememberSaveable { mutableStateOf("") }
    var cooked by rememberSaveable { mutableStateOf("") }
    val items = remember { mutableStateListOf<RecipeItem>() }
    var picking by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(id) {
        if (id != 0L && (!loaded || (recipe && items.isEmpty()))) {
            val own = vm.own(id) ?: return@LaunchedEffect onDone()
            if (!loaded) {
                val f = own.food
                name = f.name
                diet = f.diet
                kcal = kg(f.per100.kcal)
                protein = kg(f.per100.protein)
                carbs = kg(f.per100.carbs)
                fat = kg(f.per100.fat)
                fibre = kg(f.per100.fibre)
                portionName = f.portions.first().name
                portionGrams = kg(f.portions.first().grams)
                cooked = own.cookedGrams?.let(::kg).orEmpty()
            }
            items.clear()
            items.addAll(own.items)
            loaded = true
        }
    }
    val d = data ?: return
    if (!loaded) return

    val known = items.mapNotNull { i -> d.byRef[i.ref]?.let { it to i.grams } }
    val raw = known.sumOf { it.second }
    val cookedGrams = num(cooked)?.takeIf { it > 0 } ?: raw
    val per100 = if (recipe) {
        if (cookedGrams > 0) Recipes.per100(known, cookedGrams) else Nutrients()
    } else {
        Nutrients(num(kcal) ?: 0.0, num(protein) ?: 0.0, num(carbs) ?: 0.0, num(fat) ?: 0.0, num(fibre) ?: 0.0)
    }
    val grams = num(portionGrams)?.takeIf { it > 0 } ?: if (recipe) 150.0 else 100.0
    val fallback = stringResource(R.string.own_portion_default)
    val portion = Portion(portionName.trim().ifEmpty { if (recipe) "katori" else fallback }, grams)
    val tooDense = !recipe && per100.protein + per100.carbs + per100.fat > 101
    val valid = name.isNotBlank() && !tooDense && if (recipe) known.isNotEmpty() && cookedGrams > 0 else (num(kcal) ?: -1.0) in 0.0..950.0
    val title = stringResource(
        when {
            recipe && id == 0L -> R.string.own_recipe_new
            recipe -> R.string.own_recipe_edit
            id == 0L -> R.string.own_food_new
            else -> R.string.own_food_edit
        },
    )
    val scheme = MaterialTheme.colorScheme
    FoodScaffold(
        title = title,
        subtitle = null,
        onBack = onDone,
        actions = {
            TextButton(
                enabled = valid,
                onClick = {
                    vm.saveFood(
                        id, name, if (recipe) Recipes.diet(known.map { it.first }) else diet, per100, portion,
                        if (recipe) cookedGrams else null, if (recipe) items.toList() else emptyList(), onDone,
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(stringResource(R.string.save)) }
        },
    ) {
        OutlinedTextField(name, { name = it.take(60) }, label = { Text(stringResource(R.string.own_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
        if (recipe) {
            CardColumn {
                Text(stringResource(R.string.own_ingredients), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                items.forEachIndexed { i, item ->
                    val f = d.byRef[item.ref]
                    val label = f?.name ?: item.ref
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        NumberCell(kg(item.grams), { t -> t.toDoubleOrNull()?.takeIf { it in 0.1..20000.0 }?.let { items[i] = item.copy(grams = it) } }, label, Modifier.width(80.dp), decimal = true)
                        Text("g", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                        IconButton(onClick = { items.removeAt(i) }) { Icon(TapasIcons.Close, contentDescription = stringResource(R.string.own_remove_ingredient, label)) }
                    }
                }
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.own_add_ingredient)) }
            }
            if (known.isNotEmpty()) {
                NumberBox(stringResource(R.string.own_cooked), cooked.ifEmpty { whole(raw).filter { it.isDigit() } }, Modifier.fillMaxWidth()) { cooked = it }
                Text(stringResource(R.string.own_cooked_hint), Modifier.padding(horizontal = 4.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
        } else {
            Text(stringResource(R.string.own_label_hint), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberBox(stringResource(R.string.own_kcal), kcal, Modifier.weight(1f)) { kcal = it }
                NumberBox(stringResource(R.string.own_protein), protein, Modifier.weight(1f), error = tooDense) { protein = it }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberBox(stringResource(R.string.own_carbs), carbs, Modifier.weight(1f), error = tooDense) { carbs = it }
                NumberBox(stringResource(R.string.own_fat), fat, Modifier.weight(1f), error = tooDense) { fat = it }
                NumberBox(stringResource(R.string.own_fibre), fibre, Modifier.weight(1f)) { fibre = it }
            }
            if (tooDense) Text(stringResource(R.string.own_too_dense), style = MaterialTheme.typography.bodyMedium, color = scheme.error)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DietOrder.reversed().forEach { o -> FilterChip(selected = diet == o, onClick = { diet = o }, label = { Text(if (o == Diet.ANY) stringResource(R.string.own_nonveg) else dietName(o)) }, modifier = Modifier.heightIn(min = 48.dp)) }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedTextField(portionName, { portionName = it.take(20) }, label = { Text(stringResource(R.string.own_portion_name)) }, placeholder = { Text(portion.name) }, singleLine = true, modifier = Modifier.weight(1f))
            NumberBox(stringResource(R.string.own_portion_grams), portionGrams, Modifier.weight(1f)) { portionGrams = it }
        }
        val one = per100 * (grams / 100)
        Text(stringResource(R.string.own_per_portion, whole(one.kcal), whole(one.protein)), style = MaterialTheme.typography.titleMedium)
        NutrientPanel(one)
        if (id != 0L) {
            TextButton(onClick = { deleting = true }, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.delete), color = scheme.error) }
        }
    }
    if (picking) {
        IngredientSheet(d.foods.filter { it.ref != "c:$id" }, onDismiss = { picking = false }) {
            items.add(RecipeItem(it.ref, it.portions.first().grams))
            picking = false
        }
    }
    if (deleting) {
        AlertDialog(
            onDismissRequest = { deleting = false },
            text = { Text(stringResource(R.string.own_delete_body)) },
            confirmButton = { TextButton(onClick = { deleting = false; vm.archiveFood(id, onDone) }) { Text(stringResource(R.string.delete)) } },
            dismissButton = { TextButton(onClick = { deleting = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

/** Plain ingredients, listed before finished dishes when building a recipe. */
private val RawGroups = setOf("vegetable", "fruit", "protein", "dairy", "nuts", "fat")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun IngredientSheet(foods: List<Food>, onDismiss: () -> Unit, onPick: (Food) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val found = remember(query, foods) { FoodSearch.find(foods, query).sortedBy { if (it.group in RawGroups) 0 else 1 } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = TapasTheme.colors.sheet) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it.take(60) },
            placeholder = { Text(stringResource(R.string.food_search)) },
            leadingIcon = { Icon(TapasIcons.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        )
        LazyColumn(Modifier.navigationBarsPadding()) {
            items(found, key = { it.ref }) { f ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onPick(f) }.padding(horizontal = 24.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(f.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Text(stringResource(R.string.own_per_100, whole(f.per100.kcal)), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
