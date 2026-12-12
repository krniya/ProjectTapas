package app.tapas.widget

import android.content.Context
import app.tapas.AppContainer
import app.tapas.TapasApp
import app.tapas.data.RunningTimer
import app.tapas.domain.DayPlan
import app.tapas.domain.DayPlanner
import app.tapas.domain.HeatWeek
import app.tapas.domain.Heatmap
import app.tapas.domain.Review
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.DayOfWeek
import java.time.LocalDate

/** The most weeks the heatmap widget can show; narrower widgets show the newest ones. */
const val WIDGET_MAX_WEEKS = 26

/** Everything both widgets draw, read once per update. */
data class WidgetSnapshot(
    val today: LocalDate,
    val plan: DayPlan,
    val hasHabits: Boolean,
    val weeks: List<HeatWeek>,
    val weekRate: Float?,
    val timer: RunningTimer?,
    val weekStart: DayOfWeek,
)

internal val Context.tapas: AppContainer get() = (applicationContext as TapasApp).container

/**
 * Live widget data. Glance keeps a session open for a while after each update and recomposes
 * within it without calling provideGlance again, so widgets must observe this stream rather
 * than a one-off read, or a tap would redraw stale data.
 */
fun widgetSnapshots(context: Context): Flow<WidgetSnapshot> {
    val c = context.tapas
    val data = combine(c.habits.activeHabits, c.habits.allHabits, c.habits.logs, c.habits.rests) { active, all, logs, rests ->
        Data(active, all, logs, rests)
    }
    return combine(data, c.settings.settings, c.timer.running) { d, settings, timer ->
        val today = c.time.today()
        val (from, to) = Heatmap.recentRange(today, settings.weekStart, WIDGET_MAX_WEEKS)
        WidgetSnapshot(
            today = today,
            plan = DayPlanner.plan(d.active, d.logs, d.rests, today, today, settings.weekStart),
            hasHabits = d.active.isNotEmpty(),
            weeks = Heatmap.weeks(from, to, settings.weekStart) { Heatmap.overallDay(d.all, d.logs, d.rests, it, today) },
            weekRate = Review.week(d.all, d.logs, d.rests, today, today, settings.weekStart).rate,
            timer = timer,
            weekStart = settings.weekStart,
        )
    }
}

private data class Data(
    val active: List<app.tapas.domain.Habit>,
    val all: List<app.tapas.domain.Habit>,
    val logs: Map<Long, app.tapas.domain.HabitLog>,
    val rests: List<app.tapas.domain.RestPeriod>,
)
