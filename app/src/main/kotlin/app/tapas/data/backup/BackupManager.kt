package app.tapas.data.backup

import androidx.room.withTransaction
import app.tapas.core.time.TimeSource
import app.tapas.data.Settings
import app.tapas.data.SettingsRepository
import app.tapas.data.ThemeMode
import app.tapas.data.db.EntryEntity
import app.tapas.data.db.HabitEntity
import app.tapas.data.db.HabitScheduleEntity
import app.tapas.data.db.ReminderEntity
import app.tapas.data.db.RestPeriodEntity
import app.tapas.data.db.TapasDatabase
import app.tapas.domain.GoalType
import kotlinx.coroutines.flow.first
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate

/** A validated backup and what it holds, ready to show before anything is replaced. */
data class BackupSummary(
    val file: BackupFile,
    val habits: Int,
    val entries: Int,
    val rests: Int,
    val firstDay: LocalDate?,
)

/** Why a file can't be restored; [detail] names the first problem found. */
class BackupInvalid(val reason: Reason, val detail: String = "") : Exception(detail) {
    enum class Reason { NOT_JSON, NOT_TAPAS, TOO_NEW, BROKEN }
}

/**
 * Export and import (SPEC §2.8). Import validates the whole file first and only then replaces
 * all data in one transaction, so a bad file can never leave the app half-restored.
 */
class BackupManager(
    private val db: TapasDatabase,
    private val settings: SettingsRepository,
    private val time: TimeSource,
    private val appVersion: String,
) {
    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true // tolerate fields added by newer minor versions
        encodeDefaults = true
    }

    suspend fun export(): String {
        val habits = db.habitDao().all()
        val reminders = db.reminderDao().all().groupBy { it.habitId }
        val s = settings.settings.first()
        val file = BackupFile(
            format = BACKUP_FORMAT,
            schemaVersion = SCHEMA_VERSION,
            exportedAt = time.now().toString(),
            appVersion = appVersion,
            settings = BackupSettings(s.weekStart.name, s.theme.name, s.eveningSummary, s.eveningSummaryMinute),
            habits = habits.map { h ->
                BackupHabit(
                    id = h.habit.id,
                    name = h.habit.name,
                    description = h.habit.description,
                    icon = h.habit.icon,
                    color = h.habit.color,
                    goalType = h.habit.goalType,
                    unit = h.habit.unit,
                    sortOrder = h.habit.sortOrder,
                    createdOn = h.habit.createdOn.iso(),
                    archivedOn = h.habit.archivedOn?.iso(),
                    schedules = h.schedules.sortedBy { it.effectiveFrom }.map { sc ->
                        BackupSchedule(
                            effectiveFrom = sc.effectiveFrom.iso(),
                            frequency = sc.frequency,
                            weekdays = DayOfWeek.entries.filter { sc.weekdayMask and (1 shl (it.value - 1)) != 0 }.map { it.name },
                            timesPerWeek = sc.timesPerWeek,
                            target = sc.target,
                        )
                    },
                    reminders = reminders[h.habit.id].orEmpty().filter { it.enabled }.map { it.minuteOfDay },
                )
            },
            entries = db.entryDao().all().map { BackupEntry(it.habitId, it.date.iso(), it.value, it.note) },
            rests = db.restDao().all().map { BackupRest(it.habitId, it.startDate.iso(), it.endDate.iso(), it.reason) },
        )
        return json.encodeToString(BackupFile.serializer(), file)
    }

    /** Parses and checks every rule; throws [BackupInvalid] on the first problem. */
    fun read(text: String): BackupSummary {
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text)
        } catch (e: SerializationException) {
            throw BackupInvalid(BackupInvalid.Reason.NOT_JSON, e.message.orEmpty())
        } catch (e: IllegalArgumentException) {
            throw BackupInvalid(BackupInvalid.Reason.NOT_JSON, e.message.orEmpty())
        }
        if (file.format != BACKUP_FORMAT) throw BackupInvalid(BackupInvalid.Reason.NOT_TAPAS)
        if (file.schemaVersion > SCHEMA_VERSION) throw BackupInvalid(BackupInvalid.Reason.TOO_NEW, "version ${file.schemaVersion}")
        if (file.schemaVersion < 1) throw BackupInvalid(BackupInvalid.Reason.BROKEN, "schema version ${file.schemaVersion}")
        validate(file)
        return BackupSummary(
            file = file,
            habits = file.habits.size,
            entries = file.entries.size,
            rests = file.rests.size,
            firstDay = file.habits.minOfOrNull { LocalDate.parse(it.createdOn) },
        )
    }

    private fun broken(detail: String): Nothing = throw BackupInvalid(BackupInvalid.Reason.BROKEN, detail)

    private fun date(text: String, what: String): LocalDate = try {
        LocalDate.parse(text)
    } catch (e: DateTimeException) {
        broken("$what has an invalid date \"$text\"")
    }

    private fun validate(file: BackupFile) {
        val ids = HashSet<Long>()
        for (h in file.habits) {
            if (!ids.add(h.id)) broken("habit id ${h.id} appears twice")
            if (h.name.isBlank()) broken("habit ${h.id} has no name")
            if (h.goalType !in GoalType.entries.map { it.name }) broken("habit \"${h.name}\" has unknown goal type ${h.goalType}")
            val created = date(h.createdOn, "habit \"${h.name}\"")
            h.archivedOn?.let { if (date(it, "habit \"${h.name}\"").isBefore(created)) broken("habit \"${h.name}\" was archived before it was created") }
            if (h.schedules.isEmpty()) broken("habit \"${h.name}\" has no schedule")
            val seen = HashSet<LocalDate>()
            for (s in h.schedules) {
                val from = date(s.effectiveFrom, "a schedule of \"${h.name}\"")
                if (!seen.add(from)) broken("habit \"${h.name}\" has two schedules starting ${s.effectiveFrom}")
                if (s.target < 1) broken("habit \"${h.name}\" has a target below 1")
                when (s.frequency) {
                    "DAILY" -> Unit
                    "WEEKDAYS" -> {
                        if (s.weekdays.isEmpty()) broken("habit \"${h.name}\" has no weekdays")
                        s.weekdays.forEach { d -> if (d !in DayOfWeek.entries.map { it.name }) broken("habit \"${h.name}\" has unknown day $d") }
                    }
                    "TIMES_PER_WEEK" -> if (s.timesPerWeek == null || s.timesPerWeek !in 1..7) broken("habit \"${h.name}\" needs 1 to 7 times per week")
                    else -> broken("habit \"${h.name}\" has unknown frequency ${s.frequency}")
                }
            }
            h.reminders.forEach { if (it !in 0..1439) broken("habit \"${h.name}\" has a reminder at an impossible time") }
        }
        val entryKeys = HashSet<Pair<Long, String>>()
        for (e in file.entries) {
            if (e.habitId !in ids) broken("an entry belongs to missing habit ${e.habitId}")
            date(e.date, "an entry")
            if (e.value < 0) broken("an entry on ${e.date} is negative")
            if (!entryKeys.add(e.habitId to e.date)) broken("habit ${e.habitId} has two entries on ${e.date}")
        }
        for (r in file.rests) {
            if (r.habitId != null && r.habitId !in ids) broken("a rest period belongs to missing habit ${r.habitId}")
            if (date(r.end, "a rest period").isBefore(date(r.start, "a rest period"))) broken("a rest period ends before it starts")
        }
        runCatching { DayOfWeek.valueOf(file.settings.weekStart) }.getOrElse { broken("unknown week start ${file.settings.weekStart}") }
        runCatching { ThemeMode.valueOf(file.settings.theme) }.getOrElse { broken("unknown theme ${file.settings.theme}") }
    }

    /** Replaces everything with the backup's contents, atomically. Call only with a summary from [read]. */
    suspend fun restore(summary: BackupSummary) {
        val file = summary.file
        val now = time.now().toEpochMilli()
        db.withTransaction {
            db.habitDao().deleteAll()
            db.restDao().deleteAll()
            for (h in file.habits) {
                db.habitDao().insert(
                    HabitEntity(
                        id = h.id, name = h.name.trim(), description = h.description, icon = h.icon, color = h.color,
                        goalType = h.goalType, unit = h.unit, sortOrder = h.sortOrder,
                        createdOn = LocalDate.parse(h.createdOn).day(), archivedOn = h.archivedOn?.let { LocalDate.parse(it).day() },
                    ),
                )
                for (s in h.schedules) {
                    db.habitDao().putSchedule(
                        HabitScheduleEntity(
                            habitId = h.id,
                            effectiveFrom = LocalDate.parse(s.effectiveFrom).day(),
                            frequency = s.frequency,
                            weekdayMask = s.weekdays.fold(0) { m, d -> m or (1 shl (DayOfWeek.valueOf(d).value - 1)) },
                            timesPerWeek = s.timesPerWeek,
                            target = s.target,
                        ),
                    )
                }
                db.reminderDao().insertAll(h.reminders.distinct().map { ReminderEntity(habitId = h.id, minuteOfDay = it, enabled = true) })
            }
            db.entryDao().insertAll(file.entries.map { EntryEntity(it.habitId, LocalDate.parse(it.date).day(), it.value, it.note, now) })
            db.restDao().insertAll(file.rests.map { RestPeriodEntity(habitId = it.habitId, startDate = LocalDate.parse(it.start).day(), endDate = LocalDate.parse(it.end).day(), reason = it.reason) })
        }
        settings.replace(
            Settings(
                weekStart = DayOfWeek.valueOf(file.settings.weekStart),
                theme = ThemeMode.valueOf(file.settings.theme),
                eveningSummary = file.settings.eveningSummary,
                eveningSummaryMinute = file.settings.eveningSummaryMinute,
            ),
        )
    }

    private fun Int.iso(): String = LocalDate.ofEpochDay(toLong()).toString()
    private fun LocalDate.day(): Int = toEpochDay().toInt()
}
