package app.tapas.widget

import android.content.Context
import android.os.SystemClock
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.first
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontFamily
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.tapas.MainActivity
import app.tapas.R
import app.tapas.domain.DayItem
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import app.tapas.domain.StreakUnit
import app.tapas.domain.TimerRules
import java.time.Instant
import java.time.format.TextStyle as DateTextStyle
import java.util.Locale

/**
 * The Today widget (4×3, resizable): today's due habits with the same one-tap logging as the
 * app. Yes/no beads toggle, counts take +1, time habits start and pause the timer.
 */
class TodayWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshots = widgetSnapshots(context)
        val first = snapshots.first()
        provideContent {
            val snapshot by snapshots.collectAsState(first)
            TodayContent(context, snapshot)
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        provideContent { TodayContent(context, sampleSnapshot()) }
    }
}

class TodayWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = TodayWidget()
}

private val openApp: Action @Composable get() = actionStartActivity<MainActivity>()

@Composable
private fun TodayContent(context: Context, s: WidgetSnapshot) {
    val plan = s.plan
    // Due habits, plus the habit whose timer is running if it isn't due today.
    val items = plan.due + plan.other.filter { s.timer?.habitId == it.habit.id && plan.due.none { d -> d.habit.id == it.habit.id } }
    val weekday = s.today.dayOfWeek.getDisplayName(DateTextStyle.FULL, Locale.getDefault())
    Column(
        GlanceModifier.fillMaxSize().cornerRadius(28.dp).background(WidgetColors.sheet).padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
    ) {
        Row(GlanceModifier.fillMaxWidth().clickable(openApp), verticalAlignment = Alignment.CenterVertically) {
            Column(GlanceModifier.defaultWeight()) {
                Text(weekday, style = TextStyle(color = WidgetColors.ink, fontSize = 22.sp, fontFamily = FontFamily.Serif))
                Text(
                    if (plan.due.isEmpty()) context.getString(R.string.today_label) else context.getString(R.string.kept_of, plan.kept, plan.due.size),
                    style = TextStyle(color = WidgetColors.muted, fontSize = 12.sp),
                )
            }
            Strand(plan.beads.take(8))
        }
        Spacer(GlanceModifier.height(6.dp))
        when {
            !s.hasHabits -> Message(context.getString(R.string.widget_no_habits))
            items.isEmpty() -> Message(context.getString(R.string.nothing_due))
            else -> LazyColumn(GlanceModifier.fillMaxSize()) {
                items(items, itemId = { it.habit.id }) { item -> HabitWidgetRow(context, item, s) }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Box(GlanceModifier.fillMaxSize().clickable(openApp), contentAlignment = Alignment.Center) {
        Text(text, style = TextStyle(color = WidgetColors.muted, fontSize = 14.sp))
    }
}

/** The mala strand in miniature: one bead per due habit, then the guru bead. */
@Composable
private fun Strand(beads: List<Float>) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        beads.forEach { f ->
            val kind = if (f >= 1f) BeadKind.Level(4) else if (f > 0f) BeadKind.Level(2) else BeadKind.Ring(rest = false)
            WidgetBead(kind, 11.dp, GlanceModifier.padding(start = 4.dp))
        }
        if (beads.isNotEmpty()) {
            Box(GlanceModifier.padding(start = 4.dp)) {
                Box(GlanceModifier.width(7.dp).height(11.dp).cornerRadius(3.dp).background(WidgetColors.guru)) {}
            }
        }
    }
}

@Composable
private fun HabitWidgetRow(context: Context, item: DayItem, s: WidgetSnapshot) {
    val habit = item.habit
    val running = s.timer?.habitId == habit.id && s.timer.startedOn == item.date
    val status = statusText(context, item)
    Row(GlanceModifier.fillMaxWidth().height(56.dp), verticalAlignment = Alignment.CenterVertically) {
        Lead(context, item, running, status)
        Column(GlanceModifier.defaultWeight().padding(start = 10.dp).clickable(openApp)) {
            Text(habit.name, maxLines = 1, style = TextStyle(color = WidgetColors.ink, fontSize = 15.sp, fontWeight = FontWeight.Medium))
            if (running && s.timer != null) {
                LiveStatus(context, item, s.timer.startedAt)
            } else {
                Text(status, maxLines = 1, style = TextStyle(color = WidgetColors.muted, fontSize = 12.sp))
            }
        }
        when (habit.goalType) {
            GoalType.YES_NO -> Unit
            GoalType.COUNT -> Pill("+1", context.getString(R.string.add_amount, context.getString(R.string.one_unit)) + ", " + habit.name, addOneAction(habit.id), WidgetColors.track, WidgetColors.ink)
            GoalType.DURATION -> Pill(
                context.getString(if (running) R.string.timer_pause else R.string.timer_start),
                context.getString(if (running) R.string.pause_timer_named else R.string.start_timer_named, habit.name),
                timerAction(habit.id),
                if (running) WidgetColors.ink else WidgetColors.track,
                if (running) WidgetColors.sheet else WidgetColors.ink,
            )
        }
    }
}

/** The leading bead: a 48dp target holding a 36dp bead. */
@Composable
private fun Lead(context: Context, item: DayItem, running: Boolean, status: String) {
    val habit = item.habit
    val bead = 36.dp
    val label: String
    val action: Action
    if (habit.goalType == GoalType.YES_NO) {
        label = context.getString(R.string.habit_checkbox, habit.name, status)
        action = toggleAction(habit.id, !item.complete)
    } else {
        label = context.getString(R.string.set_exact_value) + ", " + habit.name + ", " + status
        action = openApp
    }
    Box(
        GlanceModifier.size(48.dp).clickable(action).semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        val shown = if (habit.goalType == GoalType.DURATION) (item.value / 60).toString() else item.value.toString()
        when {
            item.complete -> Box(GlanceModifier.size(bead).cornerRadius(bead / 2).background(WidgetColors.primary), contentAlignment = Alignment.Center) {
                Text("✓", style = TextStyle(color = WidgetColors.onPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold))
            }
            running -> Box(GlanceModifier.size(bead).cornerRadius(bead / 2).background(WidgetColors.guru), contentAlignment = Alignment.Center) {
                Text(shown, style = TextStyle(color = WidgetColors.onGuru, fontSize = 13.sp, fontWeight = FontWeight.Bold))
            }
            habit.goalType == GoalType.YES_NO -> WidgetBead(BeadKind.Ring(rest = false), bead)
            else -> Box(GlanceModifier.size(bead).cornerRadius(bead / 2).background(WidgetColors.track), contentAlignment = Alignment.Center) {
                Text(shown, style = TextStyle(color = WidgetColors.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold))
            }
        }
    }
}

@Composable
private fun Pill(text: String, label: String, action: Action, background: androidx.glance.unit.ColorProvider, content: androidx.glance.unit.ColorProvider) {
    Box(GlanceModifier.height(48.dp).clickable(action).semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(GlanceModifier.height(36.dp).cornerRadius(18.dp).background(background).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
            Text(text, style = TextStyle(color = content, fontSize = 13.sp, fontWeight = FontWeight.Medium))
        }
    }
}

/**
 * A running timer's status: a system Chronometer (ticks on the home screen without waking the
 * app) showing today's total, then "of 60 min, running".
 */
@Composable
private fun LiveStatus(context: Context, item: DayItem, startedAt: Instant) {
    val elapsedMs = (item.value + TimerRules.elapsedSeconds(startedAt, Instant.now())) * 1000L
    val views = RemoteViews(context.packageName, R.layout.widget_chronometer).apply {
        setChronometer(R.id.widget_chronometer, SystemClock.elapsedRealtime() - elapsedMs, null, true)
        setColorInt(R.id.widget_chronometer, "setTextColor", Color(0xFF1C2A5C).toArgb(), Color(0xFFC3D0F5).toArgb())
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        AndroidRemoteViews(views)
        Text(" " + context.getString(R.string.widget_of_minutes_running, item.target / 60), maxLines = 1, style = TextStyle(color = WidgetColors.primary, fontSize = 12.sp))
    }
}

private fun statusText(context: Context, item: DayItem): String {
    val habit = item.habit
    if (item.resting) return context.getString(R.string.resting)
    val weekly = habit.currentSchedule.frequency is Frequency.TimesPerWeek
    return when {
        weekly -> context.getString(R.string.week_progress, item.weekDone, item.weekTarget)
        habit.goalType == GoalType.COUNT -> context.getString(R.string.count_progress, item.value, item.target, habit.unit ?: context.getString(R.string.count_unit_default))
        habit.goalType == GoalType.DURATION -> context.getString(R.string.minutes_progress, item.value / 60, item.target / 60)
        item.streak.current >= 2 -> context.resources.getQuantityString(
            if (item.streak.unit == StreakUnit.WEEKS) R.plurals.streak_weeks else R.plurals.streak_days,
            item.streak.current, item.streak.current,
        )
        item.complete -> context.getString(R.string.kept)
        else -> context.getString(R.string.not_yet)
    }
}
