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

/*
 * Schema v2: Train (SPEC §9.2). Added as new tables only, so Room migrates v1 automatically.
 * Lists of muscles are stored as comma-separated enum names; enums are stored by name.
 */

@Entity(tableName = "exercise", indices = [Index(value = ["key"], unique = true)])
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Stable key of a built-in exercise; null for the person's own. */
    val key: String?,
    val name: String,
    val equipment: String,
    val primaryMuscles: String,
    val secondaryMuscles: String,
    val measure: String,
    val bodyweightShare: Float,
    val perHand: Boolean,
    val archived: Boolean,
)

@Entity(tableName = "routine")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Bit 0 = Monday … bit 6 = Sunday; 0 means any day. */
    val dayMask: Int,
    val sortOrder: Int,
)

@Entity(
    tableName = "routine_item",
    foreignKeys = [
        ForeignKey(entity = RoutineEntity::class, parentColumns = ["id"], childColumns = ["routineId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ExerciseEntity::class, parentColumns = ["id"], childColumns = ["exerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("routineId"), Index("exerciseId")],
)
data class RoutineItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineId: Long,
    val exerciseId: Long,
    val position: Int,
    val sets: Int,
    val reps: Int?,
    val seconds: Int?,
    val load: String,
    val weightKg: Double,
    val restSeconds: Int,
)

@Entity(
    tableName = "workout",
    foreignKeys = [ForeignKey(entity = RoutineEntity::class, parentColumns = ["id"], childColumns = ["routineId"], onDelete = ForeignKey.SET_NULL)],
    indices = [Index("routineId"), Index("date")],
)
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineId: Long?,
    val name: String,
    /** Local epoch day the workout started on. */
    val date: Int,
    val startedAt: Long,
    /** Null while the workout is in progress. */
    val endedAt: Long?,
)

@Entity(
    tableName = "workout_set",
    foreignKeys = [
        ForeignKey(entity = WorkoutEntity::class, parentColumns = ["id"], childColumns = ["workoutId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = ExerciseEntity::class, parentColumns = ["id"], childColumns = ["exerciseId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("workoutId"), Index("exerciseId")],
)
data class WorkoutSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val exerciseId: Long,
    val position: Int,
    val warmup: Boolean,
    val load: String,
    val weightKg: Double,
    val reps: Int?,
    val seconds: Int?,
    val rir: Int?,
    val done: Boolean,
)

data class RoutineWithItems(
    @Embedded val routine: RoutineEntity,
    @Relation(parentColumn = "id", entityColumn = "routineId")
    val items: List<RoutineItemEntity>,
)

data class WorkoutWithSets(
    @Embedded val workout: WorkoutEntity,
    @Relation(parentColumn = "id", entityColumn = "workoutId")
    val sets: List<WorkoutSetEntity>,
)

/** Schema v3: which abilities a habit builds (SPEC §9.3). Ability enum names. */
@Entity(
    tableName = "habit_ability",
    primaryKeys = ["habitId", "ability"],
    foreignKeys = [ForeignKey(entity = HabitEntity::class, parentColumns = ["id"], childColumns = ["habitId"], onDelete = ForeignKey.CASCADE)],
)
data class HabitAbilityEntity(val habitId: Long, val ability: String)
