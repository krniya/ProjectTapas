package app.tapas.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/*
 * Schema v1 (SPEC §4). Dates are LocalDate epoch days (Int), so stored history never
 * depends on the timezone it was recorded in. All tables exist from v1, including the
 * ones later phases use (rest_period, reminder), so the first release needs no migration.
 */

@Entity(tableName = "habit")
data class HabitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val description: String?,
    /** Key into a curated icon set; unused until icons are surfaced in the UI. */
    val icon: String?,
    /** Key into the Tapas palette (never raw ARGB, so themes can restyle it). */
    val color: String,
    val goalType: String,
    val unit: String?,
    val sortOrder: Int,
    val createdOn: Int,
    val archivedOn: Int?,
)

@Entity(
    tableName = "habit_schedule",
    foreignKeys = [ForeignKey(entity = HabitEntity::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index(value = ["habitId", "effectiveFrom"], unique = true)],
)
data class HabitScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val effectiveFrom: Int,
    val frequency: String,
    /** Bit 0 = Monday … bit 6 = Sunday. */
    val weekdayMask: Int,
    val timesPerWeek: Int?,
    val target: Int,
)

@Entity(
    tableName = "entry",
    primaryKeys = ["habitId", "date"],
    foreignKeys = [ForeignKey(entity = HabitEntity::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("date")],
)
data class EntryEntity(
    val habitId: Long,
    val date: Int,
    val value: Int,
    val note: String?,
    val updatedAt: Long,
)

@Entity(
    tableName = "rest_period",
    foreignKeys = [ForeignKey(entity = HabitEntity::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("habitId")],
)
data class RestPeriodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long?,
    val startDate: Int,
    val endDate: Int,
    val reason: String?,
)

@Entity(
    tableName = "reminder",
    foreignKeys = [ForeignKey(entity = HabitEntity::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("habitId")],
)
data class ReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val habitId: Long,
    val minuteOfDay: Int,
    val enabled: Boolean,
)

data class HabitWithSchedules(
    @Embedded val habit: HabitEntity,
    @Relation(parentColumn = "id", entityColumn = "habitId")
    val schedules: List<HabitScheduleEntity>,
)
