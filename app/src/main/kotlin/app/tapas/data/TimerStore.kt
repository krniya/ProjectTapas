package app.tapas.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate

/**
 * The one running timer, stored as *when it started* rather than a ticking count, so it
 * survives process death, reboots and the app being closed (SPEC §2.5).
 */
data class RunningTimer(
    val habitId: Long,
    val startedAt: Instant,
    /** The local date the session counts toward, fixed at start (a session past midnight stays here). */
    val startedOn: LocalDate,
    val targetAlerted: Boolean = false,
)

private val Context.timerStore: DataStore<Preferences> by preferencesDataStore("timer")

class TimerStore(context: Context) {
    private val store = context.timerStore
    private val habitKey = longPreferencesKey("habit")
    private val startedAtKey = longPreferencesKey("started_at")
    private val startedOnKey = intPreferencesKey("started_on")
    private val alertedKey = booleanPreferencesKey("target_alerted")

    val running: Flow<RunningTimer?> = store.data.map { prefs ->
        val habit = prefs[habitKey] ?: return@map null
        val startedAt = prefs[startedAtKey] ?: return@map null
        val startedOn = prefs[startedOnKey] ?: return@map null
        RunningTimer(habit, Instant.ofEpochMilli(startedAt), LocalDate.ofEpochDay(startedOn.toLong()), prefs[alertedKey] ?: false)
    }

    suspend fun current(): RunningTimer? = running.first()

    suspend fun save(timer: RunningTimer) = store.edit {
        it[habitKey] = timer.habitId
        it[startedAtKey] = timer.startedAt.toEpochMilli()
        it[startedOnKey] = timer.startedOn.toEpochDay().toInt()
        it[alertedKey] = timer.targetAlerted
    }

    suspend fun clear() = store.edit { it.clear() }
}
