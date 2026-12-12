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

    @Query("DELETE FROM entry WHERE habitId = :habitId AND date = :date")
    suspend fun delete(habitId: Long, date: Int)
}

@Dao
interface RestDao {
    @Query("SELECT * FROM rest_period ORDER BY startDate")
    fun observeAll(): Flow<List<RestPeriodEntity>>
}
