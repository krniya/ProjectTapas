package app.tapas.data.db

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/*
 * Schema v4: Food (SPEC §9.4). New tables only, so Room migrates v3 automatically. Built-in
 * foods live in assets, not here; rows refer to foods by Food.ref and carry their own copy of
 * the nutrition, so changing a food never changes the past.
 */

/** A food the person added from a label, or worked out as a recipe. */
@Entity(tableName = "food")
data class FoodEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val diet: String,
    /** Nutrition in 100 g. */
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fibre: Double,
    val portionName: String,
    val portionGrams: Double,
    /** Weight of the finished dish; null for foods typed in from a label. */
    val cookedGrams: Double?,
    val archived: Boolean,
)

@Entity(
    tableName = "recipe_item",
    foreignKeys = [ForeignKey(entity = FoodEntity::class, parentColumns = ["id"], childColumns = ["foodId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("foodId")],
)
data class RecipeItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val foodId: Long,
    val ref: String,
    val grams: Double,
)

/** The columns of one serving, shared by the diary and saved meals. */
data class ServingColumns(
    val ref: String?,
    val name: String,
    val portion: String,
    val quantity: Double,
    val grams: Double,
    val kcal: Double,
    val protein: Double,
    val carbs: Double,
    val fat: Double,
    val fibre: Double,
)

@Entity(tableName = "food_entry", indices = [Index("date")])
data class FoodEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Int,
    val meal: String,
    @Embedded val serving: ServingColumns,
)

@Entity(tableName = "saved_meal")
data class SavedMealEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
)

@Entity(
    tableName = "saved_meal_item",
    foreignKeys = [ForeignKey(entity = SavedMealEntity::class, parentColumns = ["id"], childColumns = ["mealId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("mealId")],
)
data class SavedMealItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mealId: Long,
    @Embedded val serving: ServingColumns,
)

/** One weight a day, keyed by local epoch day. */
@Entity(tableName = "weight_entry")
data class WeightEntryEntity(@PrimaryKey val date: Int, val kg: Double)

data class SavedMealWithItems(
    @Embedded val meal: SavedMealEntity,
    @Relation(parentColumn = "id", entityColumn = "mealId")
    val items: List<SavedMealItemEntity>,
)

@Dao
interface FoodDao {
    @Query("SELECT * FROM food ORDER BY name")
    fun observeFoods(): Flow<List<FoodEntity>>

    @Query("SELECT * FROM food ORDER BY id")
    suspend fun foods(): List<FoodEntity>

    /** Returns the new id, or -1 when an existing row was updated. */
    @Upsert
    suspend fun upsertFood(food: FoodEntity): Long

    @Query("UPDATE food SET archived = 1 WHERE id = :id")
    suspend fun archiveFood(id: Long)

    @Query("SELECT * FROM recipe_item ORDER BY foodId, id")
    suspend fun recipeItems(): List<RecipeItemEntity>

    @Query("SELECT * FROM recipe_item WHERE foodId = :foodId ORDER BY id")
    suspend fun recipe(foodId: Long): List<RecipeItemEntity>

    @Query("DELETE FROM recipe_item WHERE foodId = :foodId")
    suspend fun clearRecipe(foodId: Long)

    @Insert
    suspend fun insertRecipeItems(items: List<RecipeItemEntity>)

    @Query("SELECT * FROM food_entry ORDER BY date, id")
    fun observeEntries(): Flow<List<FoodEntryEntity>>

    @Query("SELECT * FROM food_entry ORDER BY date, id")
    suspend fun entries(): List<FoodEntryEntity>

    @Insert
    suspend fun insertEntries(entries: List<FoodEntryEntity>)

    @Update
    suspend fun updateEntry(entry: FoodEntryEntity)

    @Query("DELETE FROM food_entry WHERE id = :id")
    suspend fun deleteEntry(id: Long)

    @Transaction
    @Query("SELECT * FROM saved_meal ORDER BY name")
    fun observeMeals(): Flow<List<SavedMealWithItems>>

    @Transaction
    @Query("SELECT * FROM saved_meal ORDER BY id")
    suspend fun meals(): List<SavedMealWithItems>

    @Insert
    suspend fun insertMeal(meal: SavedMealEntity): Long

    @Insert
    suspend fun insertMealItems(items: List<SavedMealItemEntity>)

    @Query("DELETE FROM saved_meal WHERE id = :id")
    suspend fun deleteMeal(id: Long)

    @Query("SELECT * FROM weight_entry ORDER BY date")
    fun observeWeights(): Flow<List<WeightEntryEntity>>

    @Query("SELECT * FROM weight_entry ORDER BY date")
    suspend fun weights(): List<WeightEntryEntity>

    @Upsert
    suspend fun putWeights(entries: List<WeightEntryEntity>)

    @Query("DELETE FROM weight_entry WHERE date = :date")
    suspend fun deleteWeight(date: Int)

    // Restore
    @Query("DELETE FROM food")
    suspend fun deleteAllFoods()

    @Query("DELETE FROM food_entry")
    suspend fun deleteAllEntries()

    @Query("DELETE FROM saved_meal")
    suspend fun deleteAllMeals()

    @Query("DELETE FROM weight_entry")
    suspend fun deleteAllWeights()
}
