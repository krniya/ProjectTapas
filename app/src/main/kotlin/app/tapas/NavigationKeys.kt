package app.tapas

import androidx.navigation3.runtime.NavKey
import kotlinx.serialization.Serializable

@Serializable data object TodayKey : NavKey

@Serializable data object HistoryKey : NavKey

@Serializable data class DetailKey(val habitId: Long) : NavKey

/** [habitId] null creates a new habit. */
@Serializable data class EditorKey(val habitId: Long? = null) : NavKey

@Serializable data object ManageKey : NavKey

@Serializable data object SettingsKey : NavKey

@Serializable data object InsightsKey : NavKey
