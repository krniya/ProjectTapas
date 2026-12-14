package app.tapas.data

import androidx.room.withTransaction
import app.tapas.core.time.TimeSource
import app.tapas.data.db.EntryEntity
import app.tapas.data.db.HabitEntity
import app.tapas.data.db.RestPeriodEntity
import app.tapas.data.db.TapasDatabase
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import app.tapas.domain.Habit
import app.tapas.domain.HabitLog
import app.tapas.domain.RestCancel
import app.tapas.domain.RestPeriod
import app.tapas.domain.canPlanRest
import app.tapas.domain.Schedule
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate

/** What the habit editor produces. [target] is in the goal's unit: 1, units, or seconds. */
data class HabitDraft(
    val name: String,
    val description: String?,
    val goalType: GoalType,
    val unit: String?,
    val frequency: Frequency,
    val target: Int,
    /** Reminder times as minutes after local midnight. */
    val reminders: List<Int> = emptyList(),
    /** Abilities this habit builds (SPEC §9.3). */
    val abilities: Set<app.tapas.domain.abilities.Ability> = emptySet(),
)

/** Stored when a habit is deliberately tagged with no abilities. */
const val NO_ABILITY = "NONE"

/** A reminder joined with the habit it belongs to. */
data class Reminder(val id: Long, val habitId: Long, val minuteOfDay: Int)

class HabitRepository(
    private val db: TapasDatabase,
    private val time: TimeSource,
) {
    private val habits = db.habitDao()
    private val entries = db.entryDao()

    val activeHabits: Flow<List<Habit>> = habits.observeActive().map { list -> list.map { it.toDomain() } }
    val allHabits: Flow<List<Habit>> = habits.observeAll().map { list -> list.map { it.toDomain() } }
    val archivedHabits: Flow<List<Habit>> = habits.observeArchived().map { list -> list.map { it.toDomain() } }

    /** Every logged value, grouped by habit. Small enough to hold whole for years of use. */
    val logs: Flow<Map<Long, HabitLog>> = entries.observeAll().map { rows ->
        rows.groupBy { it.habitId }.mapValues { (_, list) -> list.associate { it.date.toDate() to it.value } }
    }

    val rests: Flow<List<RestPeriod>> = db.restDao().observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun habit(id: Long): Habit? = habits.get(id)?.toDomain()

    suspend fun create(draft: HabitDraft): Long = db.withTransaction {
        val today = time.today()
        val id = habits.insert(
            HabitEntity(
                name = draft.name.trim(),
                description = draft.description?.trim()?.ifEmpty { null },
                icon = null,
                color = "indigo",
                goalType = draft.goalType.name,
                unit = draft.unit?.trim()?.ifEmpty { null },
                sortOrder = habits.nextSortOrder(),
                createdOn = today.toDay(),
                archivedOn = null,
            ),
        )
        habits.putSchedule(Schedule(today, draft.frequency, draft.target).toEntity(id))
        db.reminderDao().replaceForHabit(id, draft.reminders)
        db.abilityDao().replaceForHabit(id, abilityRows(draft.abilities))
        id
    }

    /**
     * Saves edits. Name and description change everywhere; a changed frequency or target
     * becomes a new schedule version effective today (SPEC §2.1), leaving the past intact.
     */
    suspend fun update(id: Long, draft: HabitDraft) = db.withTransaction {
        val current = habits.get(id) ?: return@withTransaction
        habits.update(
            current.habit.copy(
                name = draft.name.trim(),
                description = draft.description?.trim()?.ifEmpty { null },
                unit = draft.unit?.trim()?.ifEmpty { null },
            ),
        )
        val latest = current.toDomain().currentSchedule
        if (latest.frequency != draft.frequency || latest.target != draft.target) {
            val today = time.today()
            val from = maxOf(today, current.habit.createdOn.toDate())
            habits.putSchedule(Schedule(from, draft.frequency, draft.target).toEntity(id))
        }
        db.reminderDao().replaceForHabit(id, draft.reminders)
        db.abilityDao().replaceForHabit(id, abilityRows(draft.abilities))
    }

    /** A chosen empty set is stored as NONE, so it isn't mistaken for "never tagged". */
    private fun abilityRows(set: Set<app.tapas.domain.abilities.Ability>) = set.map { it.name }.ifEmpty { listOf(NO_ABILITY) }

    /** Abilities each habit builds, by habit id. Habits never tagged are missing from the map. */
    val abilities: Flow<Map<Long, Set<app.tapas.domain.abilities.Ability>>> = db.abilityDao().observeAll().map { rows ->
        rows.groupBy { it.habitId }.mapValues { (_, list) ->
            list.mapNotNull { r -> app.tapas.domain.abilities.Ability.entries.firstOrNull { it.name == r.ability } }.toSet()
        }
    }

    suspend fun abilitiesOf(habitId: Long): Set<app.tapas.domain.abilities.Ability>? =
        db.abilityDao().all().filter { it.habitId == habitId }.takeIf { it.isNotEmpty() }
            ?.mapNotNull { r -> app.tapas.domain.abilities.Ability.entries.firstOrNull { it.name == r.ability } }?.toSet()

    val reminders: Flow<List<Reminder>> = db.reminderDao().observeAll().map { list ->
        list.filter { it.enabled }.map { Reminder(it.id, it.habitId, it.minuteOfDay) }
    }

    suspend fun reminder(id: Long): Reminder? = db.reminderDao().get(id)?.takeIf { it.enabled }?.let { Reminder(it.id, it.habitId, it.minuteOfDay) }

    suspend fun reminderMinutes(habitId: Long): List<Int> = db.reminderDao().forHabit(habitId).map { it.minuteOfDay }

    suspend fun value(habitId: Long, date: LocalDate): Int = entries.get(habitId, date.toDay())?.value ?: 0

    suspend fun setValue(habitId: Long, date: LocalDate, value: Int) {
        val day = date.toDay()
        if (value <= 0) {
            entries.delete(habitId, day)
        } else {
            val note = entries.get(habitId, day)?.note
            entries.upsert(EntryEntity(habitId, day, value, note, time.now().toEpochMilli()))
        }
    }

    suspend fun adjust(habitId: Long, date: LocalDate, delta: Int) = db.withTransaction {
        val current = entries.get(habitId, date.toDay())?.value ?: 0
        setValue(habitId, date, (current + delta).coerceAtLeast(0))
    }

    /**
     * Plans rest from [start] to [end] for one habit, or all when [habitId] is null.
     * Returns false (and stores nothing) if it would start in the past (SPEC §2.3).
     */
    suspend fun planRest(habitId: Long?, start: LocalDate, end: LocalDate, reason: String? = null): Boolean {
        if (!canPlanRest(start, time.today()) || end.isBefore(start)) return false
        db.restDao().insert(RestPeriodEntity(habitId = habitId, startDate = start.toDay(), endDate = end.toDay(), reason = reason?.trim()?.ifEmpty { null }))
        return true
    }

    /** Cancels rest without touching days already rested: see [RestCancel]. */
    suspend fun cancelRest(id: Long) = db.withTransaction {
        val rest = db.restDao().get(id)?.toDomain() ?: return@withTransaction
        when (val change = RestCancel.of(rest, time.today())) {
            RestCancel.Delete -> db.restDao().delete(id)
            is RestCancel.EndOn -> db.restDao().setEnd(id, change.date.toDay())
            RestCancel.Keep -> Unit
        }
    }

    suspend fun archive(id: Long) = habits.setArchivedOn(id, time.today().toDay())
    suspend fun unarchive(id: Long) = db.withTransaction {
        habits.setArchivedOn(id, null)
        habits.setSortOrder(id, habits.nextSortOrder())
    }
    suspend fun delete(id: Long) = habits.delete(id)
    suspend fun reorder(ids: List<Long>) = habits.reorder(ids)
}
