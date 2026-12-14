package app.tapas.ui.train

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tapas.R
import app.tapas.domain.train.Equipment
import app.tapas.domain.train.Exercise
import app.tapas.ui.theme.TapasTheme

private val GroupOrder = listOf(Equipment.PULLUP_BAR, Equipment.DUMBBELL, Equipment.BODYWEIGHT, Equipment.BARBELL, Equipment.MACHINE)

/**
 * Exercises grouped by equipment, kit the person has first. Exercises needing other kit are
 * kept, dimmed, under "Not in your kit", so nothing is ever hidden.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExerciseList(
    exercises: List<Exercise>,
    kit: Set<Equipment>,
    onPick: (Exercise) -> Unit,
    modifier: Modifier = Modifier,
    onKit: ((Set<Equipment>) -> Unit)? = null,
    header: @Composable () -> Unit = {},
) {
    var query by rememberSaveable { mutableStateOf("") }
    val scheme = MaterialTheme.colorScheme
    val found = exercises.filter { !it.archived && (query.isBlank() || it.name.contains(query.trim(), ignoreCase = true)) }
    // Kit first, in the order a home trainee reaches for it.
    val owned = GroupOrder.filter { it in kit }
    val other = found.filter { it.equipment !in kit }
    LazyColumn(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        item { header() }
        item {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                label = { Text(stringResource(R.string.exercises_search)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            )
        }
        if (onKit != null) {
            item {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.exercises_kit), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Equipment.entries.forEach { e ->
                            val on = e in kit
                            FilterChip(
                                selected = on,
                                onClick = { onKit(if (on) kit - e else kit + e) },
                                label = { Text(equipmentName(e)) },
                                modifier = Modifier.heightIn(min = 48.dp),
                            )
                        }
                    }
                }
            }
        }
        for (e in owned) {
            val group = found.filter { it.equipment == e }
            if (group.isEmpty()) continue
            item(key = "h-$e") { GroupHeader(equipmentName(e), group.size) }
            items(group, key = { it.id }) { ExerciseRow(it, onPick) }
        }
        if (other.isNotEmpty()) {
            item(key = "h-other") { GroupHeader(stringResource(R.string.exercises_not_in_kit), other.size) }
            items(other, key = { it.id }) { ExerciseRow(it, onPick, Modifier.alpha(0.6f)) }
        }
        if (found.isEmpty()) {
            item {
                Text(stringResource(R.string.exercises_none), Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center, color = scheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun GroupHeader(name: String, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Bottom,
    ) {
        Text(name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
        Text(pluralStringResource(R.plurals.exercises_count, count, count), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ExerciseRow(exercise: Exercise, onPick: (Exercise) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable { onPick(exercise) }
            .padding(horizontal = 24.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(exercise.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(muscleList(exercise), Modifier.weight(0.8f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, maxLines = 2)
    }
}

/** A sheet to pick one exercise, used by the workout and the routine editor. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExercisePickerSheet(exercises: List<Exercise>, kit: Set<Equipment>, onPick: (Exercise) -> Unit, onDismiss: () -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet, containerColor = TapasTheme.colors.sheet) {
        ExerciseList(
            exercises = exercises,
            kit = kit,
            onPick = { onPick(it); onDismiss() },
            modifier = Modifier.navigationBarsPadding(),
            header = {
                Text(
                    stringResource(R.string.workout_add_exercise),
                    Modifier.padding(horizontal = 24.dp, vertical = 8.dp).semantics { heading() },
                    style = MaterialTheme.typography.headlineSmall,
                )
            },
        )
    }
}
