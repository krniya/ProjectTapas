package app.tapas.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek

enum class ThemeMode { SYSTEM, LIGHT, DARK }

data class Settings(
    val weekStart: DayOfWeek = DayOfWeek.MONDAY,
    val theme: ThemeMode = ThemeMode.SYSTEM,
)

private val Context.settingsStore: DataStore<Preferences> by preferencesDataStore("settings")

class SettingsRepository(context: Context) {
    private val store = context.settingsStore
    private val weekStartKey = stringPreferencesKey("week_start")
    private val themeKey = stringPreferencesKey("theme")

    val settings: Flow<Settings> = store.data.map { prefs ->
        Settings(
            weekStart = prefs[weekStartKey]?.let { runCatching { DayOfWeek.valueOf(it) }.getOrNull() } ?: DayOfWeek.MONDAY,
            theme = prefs[themeKey]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() } ?: ThemeMode.SYSTEM,
        )
    }

    suspend fun setWeekStart(day: DayOfWeek) = store.edit { it[weekStartKey] = day.name }
    suspend fun setTheme(mode: ThemeMode) = store.edit { it[themeKey] = mode.name }
}
