package app.tapas.ui.manage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.tapas.R
import app.tapas.data.HabitRepository
import app.tapas.domain.Frequency
import app.tapas.domain.Habit
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.tapasViewModel
import app.tapas.ui.theme.TapasTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

data class ManageState(val active: List<Habit> = emptyList(), val archived: List<Habit> = emptyList())

class ManageHabitsViewModel(private val habits: HabitRepository) : ViewModel() {
    val state: StateFlow<ManageState> = combine(habits.activeHabits, habits.archivedHabits, ::ManageState)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ManageState())

    fun commitOrder(ids: List<Long>) = viewModelScope.launch { habits.reorder(ids) }
    fun restore(id: Long) = viewModelScope.launch { habits.unarchive(id) }
}

@Composable
fun ManageHabitsRoute(onBack: () -> Unit, onOpenHabit: (Long) -> Unit) {
    val vm = tapasViewModel { ManageHabitsViewModel(it.habits) }
    val state by vm.state.collectAsStateWithLifecycle()
    ManageHabitsScreen(state, onBack, onOpenHabit, vm::commitOrder, vm::restore)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ManageHabitsScreen(
    state: ManageState,
    onBack: () -> Unit,
    onOpenHabit: (Long) -> Unit,
    onCommitOrder: (List<Long>) -> Unit,
    onRestore: (Long) -> Unit,
) {
    // Local copy while dragging, so the list moves under the finger before the database catches up.
    var order by remember { mutableStateOf(state.active) }
    LaunchedEffect(state.active) { order = state.active }
    val haptics = LocalHapticFeedback.current
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(listState) { from, to ->
        val fromIndex = order.indexOfFirst { it.id == from.key }
        val toIndex = order.indexOfFirst { it.id == to.key }
        if (fromIndex >= 0 && toIndex >= 0) {
            order = order.toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
            haptics.performHapticFeedback(HapticFeedbackType.SegmentFrequentTick)
        }
    }
    fun move(index: Int, by: Int) {
        val target = index + by
        if (target !in order.indices) return
        order = order.toMutableList().apply { add(target, removeAt(index)) }
        onCommitOrder(order.map { it.id })
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.manage_title), style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(TapasIcons.Back, contentDescription = stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding() + 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            item(key = "hint") {
                Text(
                    stringResource(R.string.manage_hint),
                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            items(order, key = { it.id }) { habit ->
                ReorderableItem(reorder, key = habit.id) { dragging ->
                    val index = order.indexOf(habit)
                    val moveUp = stringResource(R.string.move_up)
                    val moveDown = stringResource(R.string.move_down)
                    Surface(
                        shape = MaterialTheme.shapes.medium,
                        color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHigh else TapasTheme.colors.sheet,
                        shadowElevation = if (dragging) 6.dp else 0.dp,
                        modifier = Modifier.semantics {
                            customActions = listOf(
                                CustomAccessibilityAction(moveUp) { move(index, -1); true },
                                CustomAccessibilityAction(moveDown) { move(index, 1); true },
                            )
                        },
                    ) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 4.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {},
                                modifier = Modifier.draggableHandle(
                                    onDragStarted = { haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate) },
                                    onDragStopped = { onCommitOrder(order.map { it.id }) },
                                ),
                            ) { Icon(TapasIcons.DragHandle, contentDescription = stringResource(R.string.drag_handle, habit.name)) }
                            TextButton(onClick = { onOpenHabit(habit.id) }, modifier = Modifier.weight(1f)) {
                                Column(Modifier.fillMaxWidth()) {
                                    Text(habit.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                                    Text(frequencySummary(habit), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            if (state.archived.isNotEmpty()) {
                item(key = "archived-title") {
                    Text(
                        stringResource(R.string.archived_section),
                        Modifier.padding(start = 12.dp, top = 24.dp, bottom = 8.dp).semantics { heading() },
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(state.archived, key = { "archived-${it.id}" }) { habit ->
                    Column {
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(habit.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            val label = stringResource(R.string.restore_named, habit.name)
                            TextButton(onClick = { onRestore(habit.id) }, modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = label }) {
                                Text(stringResource(R.string.restore))
                            }
                        }
                        HorizontalDivider(color = TapasTheme.colors.hairline)
                    }
                }
            }
        }
    }
}

@Composable
private fun frequencySummary(habit: Habit): String = when (val f = habit.currentSchedule.frequency) {
    Frequency.Daily -> stringResource(R.string.freq_summary_daily)
    is Frequency.Weekdays -> DayOfWeek.entries.filter { it in f.days }.joinToString(", ") { it.getDisplayName(TextStyle.SHORT, Locale.getDefault()) }
    is Frequency.TimesPerWeek -> stringResource(R.string.freq_summary_weekly, f.times)
}

@ThemePreviews
@Composable
private fun ManagePreview() = TapasTheme {
    val start = LocalDate.of(2026, 11, 1)
    fun h(id: Long, name: String, f: Frequency, archived: LocalDate? = null) =
        Habit(id, name, null, app.tapas.domain.GoalType.YES_NO, null, id.toInt(), start, archived, listOf(app.tapas.domain.Schedule(start, f, 1)))
    ManageHabitsScreen(
        ManageState(
            active = listOf(h(1, "Meditate", Frequency.Daily), h(2, "Stretch", Frequency.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY))), h(3, "Run", Frequency.TimesPerWeek(3))),
            archived = listOf(h(4, "No sugar", Frequency.Daily, LocalDate.of(2026, 12, 1))),
        ),
        {}, {}, {}, {},
    )
}
