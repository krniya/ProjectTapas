package app.tapas.data.db

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        HabitEntity::class, HabitScheduleEntity::class, EntryEntity::class, RestPeriodEntity::class, ReminderEntity::class,
        ExerciseEntity::class, RoutineEntity::class, RoutineItemEntity::class, WorkoutEntity::class, WorkoutSetEntity::class,
        HabitAbilityEntity::class,
        FoodEntity::class, RecipeItemEntity::class, FoodEntryEntity::class, SavedMealEntity::class, SavedMealItemEntity::class,
        WeightEntryEntity::class,
    ],
    version = 4,
    exportSchema = true,
    // v2 adds Train, v3 habit_ability and v4 Food: new tables only, so Room migrates by itself.
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4)],
)
abstract class TapasDatabase : RoomDatabase() {
    abstract fun habitDao(): HabitDao
    abstract fun entryDao(): EntryDao
    abstract fun restDao(): RestDao
    abstract fun reminderDao(): ReminderDao
    abstract fun trainDao(): TrainDao
    abstract fun abilityDao(): AbilityDao
    abstract fun foodDao(): FoodDao

    companion object {
        fun create(context: Context): TapasDatabase =
            Room.databaseBuilder(context, TapasDatabase::class.java, "tapas.db").build()
    }
}
