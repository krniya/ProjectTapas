package app.tapas

import androidx.compose.runtime.Composable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator
import androidx.navigation3.ui.NavDisplay
import app.tapas.ui.components.TapasNavigationBar
import app.tapas.ui.components.TopLevelDestination
import app.tapas.ui.detail.HabitDetailRoute
import app.tapas.ui.editor.HabitEditorRoute
import app.tapas.ui.history.HistoryRoute
import app.tapas.ui.manage.ManageHabitsRoute
import app.tapas.ui.settings.SettingsRoute
import app.tapas.ui.today.TodayRoute

/** Top-level tabs available so far; Insights joins in phase 4. */
private val Tabs = listOf(TopLevelDestination.Today, TopLevelDestination.History)

@Composable
fun MainNavigation() {
    val backStack = rememberNavBackStack(TodayKey)
    fun back() {
        if (backStack.size > 1) backStack.removeLastOrNull()
    }
    fun selectTab(dest: TopLevelDestination) {
        val key: NavKey = if (dest == TopLevelDestination.History) HistoryKey else TodayKey
        if (backStack.lastOrNull() == key) return
        backStack.clear()
        backStack.add(TodayKey)
        if (key != TodayKey) backStack.add(key)
    }
    val bottomBar: @Composable (TopLevelDestination) -> Unit = { current ->
        TapasNavigationBar(current, ::selectTab, destinations = Tabs)
    }
    val openHabit: (Long) -> Unit = { backStack.add(DetailKey(it)) }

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
                    onOpenHabit = openHabit,
                    onManage = { backStack.add(SettingsKey) },
                    onOpenHistory = { selectTab(TopLevelDestination.History) },
                    bottomBar = { bottomBar(TopLevelDestination.Today) },
                )
            }
            entry<HistoryKey> {
                HistoryRoute(onOpenHabit = openHabit, bottomBar = { bottomBar(TopLevelDestination.History) })
            }
            entry<DetailKey> { key ->
                HabitDetailRoute(key.habitId, onBack = ::back, onEdit = { backStack.add(EditorKey(key.habitId)) })
            }
            entry<EditorKey> { key ->
                HabitEditorRoute(key.habitId, onDone = ::back)
            }
            entry<SettingsKey> {
                SettingsRoute(onBack = ::back, onHabits = { backStack.add(ManageKey) })
            }
            entry<ManageKey> {
                ManageHabitsRoute(onBack = ::back, onOpenHabit = openHabit)
            }
        },
    )
}
