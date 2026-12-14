package app.tapas.ui.share

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tapas.data.HabitRepository
import app.tapas.data.SettingsRepository
import app.tapas.domain.CardKind
import app.tapas.domain.CardLook
import app.tapas.domain.Habit
import app.tapas.domain.ShareCard
import app.tapas.domain.ShareCards
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import java.time.LocalDate

data class ShareChoice(
    val kind: CardKind = CardKind.Streak,
    val look: CardLook = CardLook.Indigo,
    val showName: Boolean = true,
    val habitId: Long? = null,
)

data class ShareUiState(
    val loading: Boolean = true,
    val habits: List<Habit> = emptyList(),
    val choice: ShareChoice = ShareChoice(),
    val card: ShareCard? = null,
) {
    val habit: Habit? get() = habits.firstOrNull { it.id == choice.habitId }
}

class ShareViewModel(
    initialHabit: Long?,
    habits: HabitRepository,
    settings: SettingsRepository,
    today: Flow<LocalDate>,
) : ViewModel() {

    private val choice = MutableStateFlow(ShareChoice(habitId = initialHabit))

    val state: StateFlow<ShareUiState> =
        combine(today, settings.settings, choice, habits.activeHabits, combine(habits.logs, habits.rests, ::Pair)) { t, s, c, active, (logs, rests) ->
            // Fall back to the first habit when none was chosen or the chosen one was archived.
            val pick = c.copy(habitId = c.habitId?.takeIf { id -> active.any { it.id == id } } ?: active.firstOrNull()?.id)
            val habit = active.firstOrNull { it.id == pick.habitId }
            val card = when (pick.kind) {
                CardKind.Week -> active.takeIf { it.isNotEmpty() }?.let { ShareCards.week(it, logs, rests, t, s.weekStart) }
                CardKind.Streak -> habit?.let { ShareCards.streak(it, logs[it.id].orEmpty(), rests, t, s.weekStart) }
                CardKind.Milestone -> habit?.let { ShareCards.milestone(it, logs[it.id].orEmpty(), rests, t, s.weekStart) }
            }
            ShareUiState(loading = false, habits = active, choice = pick, card = card)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ShareUiState(choice = ShareChoice(habitId = initialHabit)))

    fun setKind(kind: CardKind) = choice.update { it.copy(kind = kind) }
    fun setLook(look: CardLook) = choice.update { it.copy(look = look) }
    fun setShowName(show: Boolean) = choice.update { it.copy(showName = show) }
    fun setHabit(id: Long) = choice.update { it.copy(habitId = id) }
}
