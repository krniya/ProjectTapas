package app.tapas

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.tapas.ui.editor.HabitEditorRoute
import app.tapas.ui.manage.ManageHabitsRoute
import app.tapas.ui.today.TodayRoute

@Composable
fun MainNavigation() {
    val backStack = rememberNavBackStack(TodayKey)
    fun back() {
        if (backStack.size > 1) backStack.removeLastOrNull()
    }

    NavDisplay(
        backStack = backStack,
        onBack = ::back,
        entryDecorators = listOf(
            rememberSaveableStateHolderNavEntryDecorator<NavKey>(),
            rememberViewModelStoreNavEntryDecorator<NavKey>(),
        ),
        entryProvider = entryProvider {
            entry<TodayKey> {
                TodayRoute(
                    onAddHabit = { backStack.add(EditorKey()) },
                    onOpenHabit = { backStack.add(EditorKey(it)) },
                    onManage = { backStack.add(ManageKey) },
                )
            }
            entry<EditorKey> { key ->
                HabitEditorRoute(key.habitId, onDone = ::back)
            }
            entry<ManageKey> {
                ManageHabitsRoute(onBack = ::back, onOpenHabit = { backStack.add(EditorKey(it)) })
            }
        },
    )
}
