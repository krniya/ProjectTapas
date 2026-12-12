package app.tapas.platform

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.tapas.AppContainer
import app.tapas.TapasApp
import app.tapas.domain.DayPlanner
import app.tapas.domain.GoalType
import app.tapas.domain.ReminderRules
import app.tapas.domain.scheduleOn
import app.tapas.widget.TapasWidgets
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Runs [block] off the main thread while keeping the broadcast alive until it finishes. */
private fun BroadcastReceiver.work(context: Context, block: suspend (AppContainer) -> Unit) {
    val container = (context.applicationContext as TapasApp).container
    val pending = goAsync()
    container.appScope.launch {
        try {
            block(container)
        } finally {
            pending.finish()
        }
    }
}

/** Alarms: habit reminders, the evening summary and the timer's target time. */
class AlarmReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_REMINDER = "app.tapas.REMINDER"
        const val ACTION_SUMMARY = "app.tapas.SUMMARY"
        const val ACTION_TIMER_TARGET = "app.tapas.TIMER_TARGET"
        const val ACTION_MIDNIGHT = "app.tapas.MIDNIGHT"
        const val EXTRA_ID = "id"
    }

    override fun onReceive(context: Context, intent: Intent) = work(context) { c ->
        val today = c.time.today()
        val settings = c.settings.settings.first()
        when (intent.action) {
            ACTION_REMINDER -> {
                val reminder = c.habits.reminder(intent.getLongExtra(EXTRA_ID, -1)) ?: return@work
                val habit = c.habits.habit(reminder.habitId)?.takeIf { it.archivedOn == null } ?: return@work
                c.scheduler.scheduleReminder(reminder) // tomorrow's occurrence
                val log = c.habits.logs.first()[habit.id].orEmpty()
                val rests = c.habits.rests.first()
                if (ReminderRules.shouldRemind(habit, log, rests, today, settings.weekStart)) {
                    c.notifier.reminder(habit, log[today] ?: 0, habit.scheduleOn(today)?.target ?: habit.currentSchedule.target)
                }
            }
            ACTION_SUMMARY -> {
                if (!settings.eveningSummary) return@work
                c.scheduler.scheduleSummary(settings.eveningSummaryMinute)
                val plan = DayPlanner.plan(c.habits.activeHabits.first(), c.habits.logs.first(), c.habits.rests.first(), today, today, settings.weekStart)
                val open = ReminderRules.openItems(plan)
                if (open.isNotEmpty()) c.notifier.summary(open)
            }
            ACTION_TIMER_TARGET -> c.timer.onTargetReached(intent.getLongExtra(EXTRA_ID, -1))
            ACTION_MIDNIGHT -> {
                c.scheduler.scheduleMidnight()
                TapasWidgets.updateAll(context)
            }
        }
    }
}

/** Notification buttons: Done, Add one, Start timer, Pause. */
class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_DONE = "app.tapas.action.DONE"
        const val ACTION_ADD_ONE = "app.tapas.action.ADD_ONE"
        const val ACTION_TIMER_START = "app.tapas.action.TIMER_START"
        const val ACTION_TIMER_PAUSE = "app.tapas.action.TIMER_PAUSE"
        private const val EXTRA_HABIT = "habit"

        fun pending(context: Context, action: String, habitId: Long): PendingIntent = PendingIntent.getBroadcast(
            context, 0,
            Intent(context, ActionReceiver::class.java)
                .setAction(action)
                .setData(Uri.parse("tapas://action/$action/$habitId"))
                .putExtra(EXTRA_HABIT, habitId),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }

    override fun onReceive(context: Context, intent: Intent) = work(context) { c ->
        val habitId = intent.getLongExtra(EXTRA_HABIT, -1)
        val today = c.time.today()
        when (intent.action) {
            ACTION_DONE -> {
                c.habits.habit(habitId)?.takeIf { it.goalType == GoalType.YES_NO } ?: return@work
                c.habits.setValue(habitId, today, 1)
                c.notifier.cancel(Notifier.reminderNotificationId(habitId))
            }
            ACTION_ADD_ONE -> {
                c.habits.adjust(habitId, today, 1)
                c.notifier.cancel(Notifier.reminderNotificationId(habitId))
            }
            ACTION_TIMER_START -> {
                c.timer.start(habitId)
                c.notifier.cancel(Notifier.reminderNotificationId(habitId))
            }
            ACTION_TIMER_PAUSE -> c.timer.pause()
        }
    }
}

/**
 * Alarms don't survive a reboot, and wall-clock times move when the clock or timezone changes:
 * put everything back in place.
 */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) = work(context) { c ->
        c.syncAlarms()
        c.scheduler.scheduleMidnight()
        c.timer.restore()
        TapasWidgets.updateAll(context)
    }
}
