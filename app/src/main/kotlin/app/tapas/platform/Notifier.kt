package app.tapas.platform

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import app.tapas.MainActivity
import app.tapas.R
import app.tapas.domain.DayItem
import app.tapas.domain.GoalType
import app.tapas.domain.Habit
import java.time.Instant

/** Builds and posts every notification Tapas shows. Silently does nothing without permission. */
class Notifier(private val context: Context) {

    companion object {
        const val CHANNEL_REMINDERS = "reminders"
        const val CHANNEL_SUMMARY = "summary"
        const val CHANNEL_TIMER = "timer"
        const val CHANNEL_TIMER_DONE = "timer_done"

        const val ID_SUMMARY = 1
        const val ID_TIMER = 2
        const val ID_TIMER_DONE = 3
        private const val ID_REMINDER_BASE = 10_000

        fun reminderNotificationId(habitId: Long) = ID_REMINDER_BASE + habitId.toInt()
    }

    private val manager = NotificationManagerCompat.from(context)

    fun createChannels() {
        val system = context.getSystemService(NotificationManager::class.java)
        system.createNotificationChannels(
            listOf(
                NotificationChannel(CHANNEL_REMINDERS, context.getString(R.string.channel_reminders), NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_SUMMARY, context.getString(R.string.channel_summary), NotificationManager.IMPORTANCE_DEFAULT),
                NotificationChannel(CHANNEL_TIMER, context.getString(R.string.channel_timer), NotificationManager.IMPORTANCE_LOW).apply {
                    setShowBadge(false)
                },
                NotificationChannel(CHANNEL_TIMER_DONE, context.getString(R.string.channel_timer_done), NotificationManager.IMPORTANCE_HIGH),
            ),
        )
    }

    fun canPost(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
            manager.areNotificationsEnabled()

    private fun openApp(): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun base(channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_notification)
        .setColor(ContextCompat.getColor(context, R.color.tapas_indigo))
        .setContentIntent(openApp())
        .setAutoCancel(true)

    @Suppress("MissingPermission")
    private fun post(id: Int, builder: NotificationCompat.Builder) {
        if (canPost()) manager.notify(id, builder.build())
    }

    fun cancel(id: Int) = manager.cancel(id)

    /** A habit reminder with one quick action matched to the goal type. */
    fun reminder(habit: Habit, value: Int, target: Int) {
        val status = when (habit.goalType) {
            GoalType.YES_NO -> context.getString(R.string.notif_not_yet)
            GoalType.COUNT -> context.getString(R.string.count_progress, value, target, habit.unit ?: context.getString(R.string.count_unit_default))
            GoalType.DURATION -> context.getString(R.string.minutes_progress, value / 60, target / 60)
        }
        val (actionLabel, action) = when (habit.goalType) {
            GoalType.YES_NO -> R.string.notif_action_done to ActionReceiver.ACTION_DONE
            GoalType.COUNT -> R.string.notif_action_add_one to ActionReceiver.ACTION_ADD_ONE
            GoalType.DURATION -> R.string.notif_action_start_timer to ActionReceiver.ACTION_TIMER_START
        }
        val builder = base(CHANNEL_REMINDERS)
            .setContentTitle(habit.name)
            .setContentText(status)
            .addAction(0, context.getString(actionLabel), ActionReceiver.pending(context, action, habit.id))
        post(reminderNotificationId(habit.id), builder)
    }

    /** The evening summary: what's still open today. */
    fun summary(open: List<DayItem>) {
        val names = open.map { it.habit.name }
        val title = context.resources.getQuantityString(R.plurals.notif_summary_title, open.size, open.size)
        val style = NotificationCompat.InboxStyle().also { s -> names.forEach { s.addLine(it) } }
        post(ID_SUMMARY, base(CHANNEL_SUMMARY).setContentTitle(title).setContentText(names.joinToString(", ")).setStyle(style))
    }

    /**
     * The ongoing timer: a live chronometer showing the day's total (already logged plus this
     * session), with a Pause action that saves the time.
     */
    fun timer(habit: Habit, startedAt: Instant, alreadyLoggedSeconds: Int, targetSeconds: Int) {
        val builder = base(CHANNEL_TIMER)
            .setContentTitle(habit.name)
            .setContentText(context.getString(R.string.notif_timer_goal, targetSeconds / 60))
            .setUsesChronometer(true)
            .setShowWhen(true)
            .setWhen(startedAt.toEpochMilli() - alreadyLoggedSeconds * 1000L)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .addAction(0, context.getString(R.string.timer_pause), ActionReceiver.pending(context, ActionReceiver.ACTION_TIMER_PAUSE, habit.id))
        post(ID_TIMER, builder)
    }

    fun targetReached(habit: Habit, targetSeconds: Int) {
        val builder = base(CHANNEL_TIMER_DONE)
            .setContentTitle(context.getString(R.string.notif_target_reached, habit.name))
            .setContentText(context.getString(R.string.notif_target_reached_body, targetSeconds / 60))
            .addAction(0, context.getString(R.string.timer_pause), ActionReceiver.pending(context, ActionReceiver.ACTION_TIMER_PAUSE, habit.id))
        post(ID_TIMER_DONE, builder)
    }
}
