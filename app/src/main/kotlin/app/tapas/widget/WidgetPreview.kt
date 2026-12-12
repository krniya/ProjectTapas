package app.tapas.widget

import android.content.Context
import android.os.Build
import androidx.glance.appwidget.GlanceAppWidgetManager
import app.tapas.domain.DayPlanner
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import app.tapas.domain.Habit
import app.tapas.domain.HeatDay
import app.tapas.domain.HeatKind
import app.tapas.domain.HeatWeek
import app.tapas.domain.Schedule
import app.tapas.domain.weekStartOf
import java.time.DayOfWeek
import java.time.LocalDate

/** Sample content for the widget picker's previews: what a few weeks of practice look like. */
internal fun sampleSnapshot(today: LocalDate = LocalDate.now()): WidgetSnapshot {
    val start = today.minusDays(60)
    fun h(id: Long, name: String, type: GoalType, target: Int, unit: String? = null) =
        Habit(id, name, null, type, unit, id.toInt(), start, null, listOf(Schedule(start, Frequency.Daily, target)))
    val habits = listOf(
        h(1, "Meditate", GoalType.YES_NO, 1),
        h(2, "Water", GoalType.COUNT, 8, "glasses"),
        h(3, "Study", GoalType.DURATION, 3600),
        h(4, "Stretch", GoalType.YES_NO, 1),
    )
    val logs = mapOf(
        1L to (0L..20L).associate { today.minusDays(it) to 1 },
        2L to mapOf(today to 5),
        3L to mapOf(today to 1800),
    )
    var seed = 11L
    fun next(): Float { seed = (seed * 9301 + 49297) % 233280; return seed / 233280f }
    val firstWeek = weekStartOf(today, DayOfWeek.MONDAY).minusWeeks((WIDGET_MAX_WEEKS - 1).toLong())
    val weeks = List(WIDGET_MAX_WEEKS) { w ->
        val ws = firstWeek.plusWeeks(w.toLong())
        HeatWeek(ws, List(7) { d ->
            val date = ws.plusDays(d.toLong())
            val v = next()
            when {
                date.isAfter(today) -> HeatDay(date, HeatKind.Future)
                w == WIDGET_MAX_WEEKS - 7 && d < 3 -> HeatDay(date, HeatKind.Rest)
                else -> HeatDay(date, HeatKind.Scored, if (v < 0.1f) 0f else if (v < 0.22f) 0.2f else if (v < 0.42f) 0.5f else if (v < 0.68f) 0.75f else 1f, date == today)
            }
        })
    }
    return WidgetSnapshot(
        today = today,
        plan = DayPlanner.plan(habits, logs, emptyList(), today, today, DayOfWeek.MONDAY),
        hasHabits = true,
        weeks = weeks,
        weekRate = 0.85f,
        timer = null,
        weekStart = DayOfWeek.MONDAY,
    )
}

/**
 * Publishes generated previews to the widget picker (Android 15+). The system rate-limits this,
 * so it runs once per install or update.
 */
internal suspend fun publishWidgetPreviews(context: Context, versionCode: Long) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
    val prefs = context.getSharedPreferences("widget_previews", Context.MODE_PRIVATE)
    if (prefs.getLong("version", -1) == versionCode) return
    val manager = GlanceAppWidgetManager(context)
    val ok = runCatching {
        manager.setWidgetPreviews(TodayWidgetReceiver::class)
        manager.setWidgetPreviews(HeatmapWidgetReceiver::class)
    }.isSuccess
    if (ok) prefs.edit().putLong("version", versionCode).apply()
}
