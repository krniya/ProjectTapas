package app.tapas.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import app.tapas.data.backup.BackupFoodProfile
import app.tapas.data.backup.toBackup
import app.tapas.data.backup.toDomain
import app.tapas.domain.food.FoodProfile
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import java.time.DayOfWeek

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val eveningSummary: Boolean = false,
    /** Minutes after local midnight; 21:00 by default. */
    val eveningSummaryMinute: Int = 21 * 60,
)

/** Train settings (SPEC §9.2). [bodyweightKg] is null until the person enters it. */
data class TrainSettings(
    val bodyweightKg: Double? = null,
    val equipment: Set<app.tapas.domain.train.Equipment> = DEFAULT_EQUIPMENT,
    val restSeconds: Int = 90,
) {
    /** Bodyweight work needs a weight to estimate load; 70 kg stands in until one is set. */
    val bodyweightOrDefault: Double get() = bodyweightKg ?: 70.0

    companion object {
        val DEFAULT_EQUIPMENT = setOf(
            app.tapas.domain.train.Equipment.BODYWEIGHT,
            app.tapas.domain.train.Equipment.PULLUP_BAR,
            app.tapas.domain.train.Equipment.DUMBBELL,
        )
    }
}

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore("settings")

class SettingsRepository(context: Context) {
    private val store = context.settingsStore
    private val weekStartKey = stringPreferencesKey("week_start")
    private val themeKey = stringPreferencesKey("theme")
    private val summaryKey = booleanPreferencesKey("evening_summary")
    private val summaryMinuteKey = intPreferencesKey("evening_summary_minute")
    private val welcomedKey = booleanPreferencesKey("welcomed")
    private val bodyweightKey = stringPreferencesKey("bodyweight_kg")
    private val equipmentKey = stringPreferencesKey("equipment")
    private val restKey = intPreferencesKey("rest_seconds")
    private val foodProfileKey = stringPreferencesKey("food_profile")

    /** What the food plan is worked out from; null until the person sets a plan. */
    val foodProfile: Flow<FoodProfile?> = store.data.map { prefs ->
        prefs[foodProfileKey]?.let { text -> runCatching { Json.decodeFromString(BackupFoodProfile.serializer(), text).toDomain() }.getOrNull() }
    }

    suspend fun setFoodProfile(profile: FoodProfile?) = store.edit {
        if (profile == null) it.remove(foodProfileKey) else it[foodProfileKey] = Json.encodeToString(BackupFoodProfile.serializer(), profile.toBackup())
    }

    val train: Flow<TrainSettings> = store.data.map { prefs ->
        TrainSettings(
            bodyweightKg = prefs[bodyweightKey]?.toDoubleOrNull()?.takeIf { it in 20.0..400.0 },
            equipment = prefs[equipmentKey]?.let { text ->
                text.split(',').mapNotNull { name -> app.tapas.domain.train.Equipment.entries.firstOrNull { it.name == name } }.toSet()
            } ?: TrainSettings.DEFAULT_EQUIPMENT,
            restSeconds = prefs[restKey]?.coerceIn(15, 600) ?: 90,
        )
    }

    suspend fun setBodyweight(kg: Double?) = store.edit { if (kg == null) it.remove(bodyweightKey) else it[bodyweightKey] = kg.toString() }
    suspend fun setEquipment(kit: Set<app.tapas.domain.train.Equipment>) = store.edit { it[equipmentKey] = kit.joinToString(",") { e -> e.name } }
    suspend fun setRestSeconds(seconds: Int) = store.edit { it[restKey] = seconds.coerceIn(15, 600) }

    /** Replaces the Train settings at once (used by restore). */
    suspend fun replaceTrain(train: TrainSettings) {
        setBodyweight(train.bodyweightKg)
        setEquipment(train.equipment)
        setRestSeconds(train.restSeconds)
    }

    /** Whether the one-time welcome screen has been seen. */
    val welcomed: Flow<Boolean> = store.data.map { it[welcomedKey] ?: false }
    suspend fun setWelcomed() = store.edit { it[welcomedKey] = true }

    val settings: Flow<Settings> = store.data.map { prefs ->
        Settings(
            weekStart = prefs[weekStartKey]?.let { runCatching { DayOfWeek.valueOf(it) }.getOrNull() } ?: DayOfWeek.MONDAY,
            theme = prefs[themeKey]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
            eveningSummary = prefs[summaryKey] ?: false,
            eveningSummaryMinute = prefs[summaryMinuteKey]?.coerceIn(0, 1439) ?: 21 * 60,
        )
    }

    /** Replaces every setting at once (used by restore). */
    suspend fun replace(settings: Settings) = store.edit {
        it[weekStartKey] = settings.weekStart.name
        it[themeKey] = settings.theme.name
        it[summaryKey] = settings.eveningSummary
        it[summaryMinuteKey] = settings.eveningSummaryMinute.coerceIn(0, 1439)
    }

    suspend fun setWeekStart(day: DayOfWeek) = store.edit { it[weekStartKey] = day.name }
    suspend fun setTheme(mode: ThemeMode) = store.edit { it[themeKey] = mode.name }
    suspend fun setEveningSummary(enabled: Boolean) = store.edit { it[summaryKey] = enabled }
    suspend fun setEveningSummaryMinute(minute: Int) = store.edit { it[summaryMinuteKey] = minute.coerceIn(0, 1439) }
}
