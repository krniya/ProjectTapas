package app.tapas.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [HabitEntity::class, HabitScheduleEntity::class, EntryEntity::class, RestPeriodEntity::class, ReminderEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class TapasDatabase : RoomDatabase() {
    abstract fun habitDao(): HabitDao
    abstract fun entryDao(): EntryDao
    abstract fun restDao(): RestDao
    abstract fun reminderDao(): ReminderDao

    companion object {
        fun create(context: Context): TapasDatabase =
            Room.databaseBuilder(context, TapasDatabase::class.java, "tapas.db").build()
    }
}
