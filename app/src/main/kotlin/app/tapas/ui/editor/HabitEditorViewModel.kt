package app.tapas.ui.editor

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.tapas.data.HabitDraft
import app.tapas.data.HabitRepository
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import app.tapas.domain.abilities.Abilities
import app.tapas.domain.abilities.Ability
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.DayOfWeek

enum class FrequencyKind { DAILY, WEEKDAYS, WEEKLY }

/** The editor form, kept as raw text where the user types so invalid input can be shown, not lost. */
data class EditorState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val name: String = "",
    val description: String = "",
    val goalType: GoalType = GoalType.YES_NO,
    val targetText: String = "8",
    val minutesText: String = "30",
    val unit: String = "",
    val frequencyKind: FrequencyKind = FrequencyKind.DAILY,
    val weekdays: Set<DayOfWeek> = setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY),
    val timesPerWeek: Int = 3,
    /** Reminder times, minutes after midnight, sorted. */
    val reminders: List<Int> = emptyList(),
    /** Abilities picked by hand; until then they follow a guess from the name. */
    val pickedAbilities: Set<Ability>? = null,
    val showErrors: Boolean = false,
    val finished: Boolean = false,
) {
    val nameValid: Boolean get() = name.isNotBlank()
    val abilities: Set<Ability> get() = pickedAbilities ?: Abilities.guess(name)
    val targetValue: Int? get() = when (goalType) {
        GoalType.YES_NO -> 1
        GoalType.COUNT -> targetText.toIntOrNull()?.takeIf { it in 1..9999 }
        GoalType.DURATION -> minutesText.toIntOrNull()?.takeIf { it in 1..1440 }?.times(60)
    }
    val weekdaysValid: Boolean get() = frequencyKind != FrequencyKind.WEEKDAYS || weekdays.isNotEmpty()
    val valid: Boolean get() = nameValid && targetValue != null && weekdaysValid

    val frequency: Frequency get() = when (frequencyKind) {
        FrequencyKind.DAILY -> Frequency.Daily
        FrequencyKind.WEEKDAYS -> Frequency.Weekdays(weekdays.ifEmpty { setOf(DayOfWeek.MONDAY) })
        FrequencyKind.WEEKLY -> Frequency.TimesPerWeek(timesPerWeek)
    }

    fun toDraft() = HabitDraft(
        name = name,
        description = description,
        goalType = goalType,
        unit = unit.takeIf { goalType == GoalType.COUNT },
        frequency = frequency,
        target = targetValue ?: 1,
        reminders = reminders,
        abilities = abilities,
    )
}

class HabitEditorViewModel(
    private val habitId: Long?,
    private val habits: HabitRepository,
) : ViewModel() {

    private val _state = MutableStateFlow(EditorState(loading = habitId != null, isNew = habitId == null))
    val state: StateFlow<EditorState> = _state.asStateFlow()

    init {
        if (habitId != null) {
            viewModelScope.launch {
                val habit = habits.habit(habitId)
                if (habit == null) {
                    _state.update { it.copy(finished = true) }
                    return@launch
                }
                val schedule = habit.currentSchedule
                _state.value = EditorState(
                    loading = false,
                    isNew = false,
                    name = habit.name,
                    description = habit.description.orEmpty(),
                    goalType = habit.goalType,
                    targetText = if (habit.goalType == GoalType.COUNT) schedule.target.toString() else "8",
                    minutesText = if (habit.goalType == GoalType.DURATION) (schedule.target / 60).toString() else "30",
                    unit = habit.unit.orEmpty(),
                    frequencyKind = when (schedule.frequency) {
                        Frequency.Daily -> FrequencyKind.DAILY
                        is Frequency.Weekdays -> FrequencyKind.WEEKDAYS
                        is Frequency.TimesPerWeek -> FrequencyKind.WEEKLY
                    },
                    weekdays = (schedule.frequency as? Frequency.Weekdays)?.days ?: EditorState().weekdays,
                    timesPerWeek = (schedule.frequency as? Frequency.TimesPerWeek)?.times ?: 3,
                    reminders = habits.reminderMinutes(habitId),
                    pickedAbilities = habits.abilitiesOf(habitId),
                )
            }
        }
    }

    fun edit(transform: (EditorState) -> EditorState) = _state.update(transform)

    fun toggleWeekday(day: DayOfWeek) = _state.update {
        it.copy(weekdays = if (day in it.weekdays) it.weekdays - day else it.weekdays + day)
    }

    fun addReminder(minuteOfDay: Int) = _state.update { it.copy(reminders = (it.reminders + minuteOfDay).distinct().sorted()) }
    fun toggleAbility(ability: Ability) = _state.update {
        val now = it.abilities
        it.copy(pickedAbilities = if (ability in now) now - ability else now + ability)
    }

    fun removeReminder(minuteOfDay: Int) = _state.update { it.copy(reminders = it.reminders - minuteOfDay) }

    fun save() {
        val current = _state.value
        if (!current.valid) {
            _state.update { it.copy(showErrors = true) }
            return
        }
        viewModelScope.launch {
            if (habitId == null) habits.create(current.toDraft()) else habits.update(habitId, current.toDraft())
            _state.update { it.copy(finished = true) }
        }
    }

    fun archive() = finishWith { habitId?.let { habits.archive(it) } }
    fun delete() = finishWith { habitId?.let { habits.delete(it) } }

    private fun finishWith(block: suspend () -> Unit) {
        viewModelScope.launch {
            block()
            _state.update { it.copy(finished = true) }
        }
    }
}
