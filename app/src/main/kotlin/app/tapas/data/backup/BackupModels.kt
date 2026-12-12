package app.tapas.data.backup

import kotlinx.serialization.Serializable

/*
 * The backup file (SPEC §2.8): one human-readable JSON document. Dates are ISO strings
 * ("2026-12-12") so the file stays legible and independent of any timezone.
 * Bump SCHEMA_VERSION when the shape changes, and keep reading every older version.
 */

const val BACKUP_FORMAT = "tapas-backup"
const val SCHEMA_VERSION = 1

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
