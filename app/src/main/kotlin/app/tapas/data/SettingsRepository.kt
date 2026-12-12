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
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val eveningSummary: Boolean = false,
    /** Minutes after local midnight; 21:00 by default. */
    val eveningSummaryMinute: Int = 21 * 60,
)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore("settings")

class SettingsRepository(context: Context) {
    private val store = context.settingsStore
    private val weekStartKey = stringPreferencesKey("week_start")
    private val themeKey = stringPreferencesKey("theme")
    private val summaryKey = booleanPreferencesKey("evening_summary")
    private val summaryMinuteKey = intPreferencesKey("evening_summary_minute")
    private val welcomedKey = booleanPreferencesKey("welcomed")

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
