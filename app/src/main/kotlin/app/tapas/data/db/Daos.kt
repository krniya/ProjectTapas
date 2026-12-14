package app.tapas.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface HabitDao {
    @Transaction
    @Query("SELECT * FROM habit WHERE archivedOn IS NULL ORDER BY sortOrder, id")
    fun observeActive(): Flow<List<HabitWithSchedules>>

    @Transaction
    @Query("SELECT * FROM habit WHERE archivedOn IS NOT NULL ORDER BY archivedOn DESC, id")
    fun observeArchived(): Flow<List<HabitWithSchedules>>

    /** Every habit, archived included: history and heatmaps keep archived habits' past. */
    @Transaction
    @Query("SELECT * FROM habit ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<HabitWithSchedules>>

    @Transaction
    @Query("SELECT * FROM habit WHERE id = :id")
    suspend fun get(id: Long): HabitWithSchedules?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM habit")
    suspend fun nextSortOrder(): Int

    @Insert
    suspend fun insert(habit: HabitEntity): Long

    @Update
    suspend fun update(habit: HabitEntity)

    @Query("UPDATE habit SET sortOrder = :order WHERE id = :id")
    suspend fun setSortOrder(id: Long, order: Int)

    @Query("UPDATE habit SET archivedOn = :day WHERE id = :id")
    suspend fun setArchivedOn(id: Long, day: Int?)

    @Query("DELETE FROM habit WHERE id = :id")
    suspend fun delete(id: Long)

    /** Removes every habit; schedules, entries, reminders and habit rests go with them. */
    @Query("DELETE FROM habit")
    suspend fun deleteAll()

    @Transaction
    @Query("SELECT * FROM habit ORDER BY sortOrder, id")
    suspend fun all(): List<HabitWithSchedules>

    /** One schedule version per habit per day: editing twice in a day replaces that day's version. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSchedule(schedule: HabitScheduleEntity)

    @Transaction
    suspend fun reorder(ids: List<Long>) {
        ids.forEachIndexed { index, id -> setSortOrder(id, index) }
    }
}

@Dao
interface EntryDao {
    @Query("SELECT * FROM entry")
    fun observeAll(): Flow<List<EntryEntity>>

    @Query("SELECT * FROM entry WHERE habitId = :habitId AND date = :date")
    suspend fun get(habitId: Long, date: Int): EntryEntity?

    @Upsert
    suspend fun upsert(entry: EntryEntity)

    @Insert
    suspend fun insertAll(entries: List<EntryEntity>)

    @Query("SELECT * FROM entry ORDER BY habitId, date")
    suspend fun all(): List<EntryEntity>

    @Query("DELETE FROM entry WHERE habitId = :habitId AND date = :date")
    suspend fun delete(habitId: Long, date: Int)
}

@Dao
interface RestDao {
    @Query("SELECT * FROM rest_period ORDER BY startDate")
    fun observeAll(): Flow<List<RestPeriodEntity>>

    @Insert
    suspend fun insert(rest: RestPeriodEntity): Long

    @Insert
    suspend fun insertAll(rests: List<RestPeriodEntity>)

    @Query("DELETE FROM rest_period")
    suspend fun deleteAll()

    @Query("SELECT * FROM rest_period ORDER BY startDate")
    suspend fun all(): List<RestPeriodEntity>

    @Query("DELETE FROM rest_period WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("UPDATE rest_period SET endDate = :endDate WHERE id = :id")
    suspend fun setEnd(id: Long, endDate: Int)

    @Query("SELECT * FROM rest_period WHERE id = :id")
    suspend fun get(id: Long): RestPeriodEntity?
}

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminder ORDER BY habitId, minuteOfDay")
    fun observeAll(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminder WHERE id = :id")
    suspend fun get(id: Long): ReminderEntity?

    @Query("SELECT * FROM reminder ORDER BY habitId, minuteOfDay")
    suspend fun all(): List<ReminderEntity>

    @Query("SELECT * FROM reminder WHERE habitId = :habitId ORDER BY minuteOfDay")
    suspend fun forHabit(habitId: Long): List<ReminderEntity>

    @Query("DELETE FROM reminder WHERE habitId = :habitId")
    suspend fun deleteForHabit(habitId: Long)

    @Insert
    suspend fun insertAll(reminders: List<ReminderEntity>)

    @Transaction
    suspend fun replaceForHabit(habitId: Long, minutes: List<Int>) {
        deleteForHabit(habitId)
        insertAll(minutes.distinct().sorted().map { ReminderEntity(habitId = habitId, minuteOfDay = it, enabled = true) })
    }
}

@Dao
interface TrainDao {
    // Exercises
    @Query("SELECT * FROM exercise ORDER BY name")
    fun observeExercises(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercise ORDER BY id")
    suspend fun exercises(): List<ExerciseEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExercises(list: List<ExerciseEntity>)

    @Insert
    suspend fun insertExercise(exercise: ExerciseEntity): Long

    @Update
    suspend fun updateExercise(exercise: ExerciseEntity)

    // Routines
    @Transaction
    @Query("SELECT * FROM routine ORDER BY sortOrder, id")
    fun observeRoutines(): Flow<List<RoutineWithItems>>

    @Transaction
    @Query("SELECT * FROM routine ORDER BY sortOrder, id")
    suspend fun routines(): List<RoutineWithItems>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM routine")
    suspend fun nextRoutineOrder(): Int

    @Insert
    suspend fun insertRoutine(routine: RoutineEntity): Long

    @Update
    suspend fun updateRoutine(routine: RoutineEntity)

    @Query("DELETE FROM routine WHERE id = :id")
    suspend fun deleteRoutine(id: Long)

    @Query("DELETE FROM routine_item WHERE routineId = :routineId")
    suspend fun clearRoutineItems(routineId: Long)

    @Insert
    suspend fun insertRoutineItems(items: List<RoutineItemEntity>)

    // Workouts
    @Transaction
    @Query("SELECT * FROM workout ORDER BY startedAt")
    fun observeWorkouts(): Flow<List<WorkoutWithSets>>

    @Transaction
    @Query("SELECT * FROM workout ORDER BY startedAt")
    suspend fun workouts(): List<WorkoutWithSets>

    @Insert
    suspend fun insertWorkout(workout: WorkoutEntity): Long

    @Query("UPDATE workout SET endedAt = :endedAt WHERE id = :id")
    suspend fun finishWorkout(id: Long, endedAt: Long)

    @Query("DELETE FROM workout WHERE id = :id")
    suspend fun deleteWorkout(id: Long)

    @Insert
    suspend fun insertSets(sets: List<WorkoutSetEntity>)

    @Insert
    suspend fun insertSet(set: WorkoutSetEntity): Long

    @Update
    suspend fun updateSet(set: WorkoutSetEntity)

    @Query("DELETE FROM workout_set WHERE id = :id")
    suspend fun deleteSet(id: Long)

    @Query("DELETE FROM workout_set WHERE workoutId = :workoutId AND done = 0")
    suspend fun dropUnfinishedSets(workoutId: Long)

    // Restore
    @Query("DELETE FROM workout")
    suspend fun deleteAllWorkouts()

    @Query("DELETE FROM routine")
    suspend fun deleteAllRoutines()

    @Query("DELETE FROM exercise")
    suspend fun deleteAllExercises()
}

@Dao
interface AbilityDao {
    @Query("SELECT * FROM habit_ability")
    fun observeAll(): Flow<List<HabitAbilityEntity>>

    @Query("SELECT * FROM habit_ability")
    suspend fun all(): List<HabitAbilityEntity>

    @Query("DELETE FROM habit_ability WHERE habitId = :habitId")
    suspend fun deleteForHabit(habitId: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(rows: List<HabitAbilityEntity>)

    @Transaction
    suspend fun replaceForHabit(habitId: Long, abilities: List<String>) {
        deleteForHabit(habitId)
        insertAll(abilities.distinct().map { HabitAbilityEntity(habitId, it) })
    }
}
