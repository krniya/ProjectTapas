package app.tapas.data.backup

import kotlinx.serialization.Serializable

/*
 * The backup file (SPEC §2.8): one human-readable JSON document. Dates are ISO strings
 * ("2026-12-12") so the file stays legible and independent of any timezone.
 * Bump SCHEMA_VERSION when the shape changes, and keep reading every older version.
 */

const val BACKUP_FORMAT = "tapas-backup"
/** 2 added Train: exercises, routines, workouts and their settings. 3 added habit abilities. 4 added Food. */
const val SCHEMA_VERSION = 4

@Serializable
data class BackupFile(
    val format: String,
    val schemaVersion: Int,
    val exportedAt: String,
    val appVersion: String = "",
    val settings: BackupSettings = BackupSettings(),
    val habits: List<BackupHabit> = emptyList(),
    val entries: List<BackupEntry> = emptyList(),
    val rests: List<BackupRest> = emptyList(),
    val train: BackupTrain = BackupTrain(),
    val food: BackupFood = BackupFood(),
)

@Serializable
data class BackupTrain(
    val bodyweightKg: Double? = null,
    val equipment: List<String> = listOf("BODYWEIGHT", "PULLUP_BAR", "DUMBBELL"),
    val restSeconds: Int = 90,
    val exercises: List<BackupExercise> = emptyList(),
    val routines: List<BackupRoutine> = emptyList(),
    val workouts: List<BackupWorkout> = emptyList(),
)

@Serializable
data class BackupExercise(
    val id: Long,
    val key: String? = null,
    val name: String,
    val equipment: String,
    val primary: List<String> = emptyList(),
    val secondary: List<String> = emptyList(),
    val measure: String = "REPS",
    val bodyweightShare: Float = 0f,
    val perHand: Boolean = false,
    val archived: Boolean = false,
)

@Serializable
data class BackupRoutine(
    val name: String,
    val days: List<String> = emptyList(),
    val items: List<BackupRoutineItem> = emptyList(),
    val id: Long = 0,
)

@Serializable
data class BackupRoutineItem(
    val exerciseId: Long,
    val sets: Int,
    val reps: Int? = null,
    val seconds: Int? = null,
    val load: String,
    val weightKg: Double = 0.0,
    val restSeconds: Int = 90,
)

@Serializable
data class BackupWorkout(
    val name: String,
    val date: String,
    /** ISO instants. */
    val startedAt: String,
    val endedAt: String? = null,
    val routineId: Long? = null,
    val sets: List<BackupSet> = emptyList(),
)

@Serializable
data class BackupSet(
    val exerciseId: Long,
    val position: Int,
    val load: String,
    val weightKg: Double = 0.0,
    val reps: Int? = null,
    val seconds: Int? = null,
    val rir: Int? = null,
    val warmup: Boolean = false,
    val done: Boolean = true,
)

@Serializable
data class BackupSettings(
    val weekStart: String = "MONDAY",
    val theme: String = "SYSTEM",
    val eveningSummary: Boolean = false,
    val eveningSummaryMinute: Int = 21 * 60,
)

@Serializable
data class BackupHabit(
    val id: Long,
    val name: String,
    val description: String? = null,
    val icon: String? = null,
    val color: String = "indigo",
    val goalType: String,
    val unit: String? = null,
    val sortOrder: Int = 0,
    val createdOn: String,
    val archivedOn: String? = null,
    val schedules: List<BackupSchedule>,
    val reminders: List<Int> = emptyList(),
    /** Abilities the habit builds; null when never tagged, so the app keeps guessing from the name. */
    val abilities: List<String>? = null,
)

@Serializable
data class BackupSchedule(
    val effectiveFrom: String,
    val frequency: String,
    /** ISO day names, for WEEKDAYS: ["MONDAY", "FRIDAY"]. */
    val weekdays: List<String> = emptyList(),
    val timesPerWeek: Int? = null,
    val target: Int,
)

@Serializable
data class BackupEntry(val habitId: Long, val date: String, val value: Int, val note: String? = null)

@Serializable
data class BackupRest(val habitId: Long? = null, val start: String, val end: String, val reason: String? = null)
