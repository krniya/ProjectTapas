package app.tapas.platform

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.tapas.core.time.TimeSource
import app.tapas.data.Reminder
import app.tapas.domain.ReminderRules
import java.time.Instant

/**
 * Inexact alarms (no exact-alarm permission needed) that survive Doze. Each alarm's identity is
 * its data URI, so rescheduling replaces it rather than stacking duplicates. A reminder deleted
 * while its alarm is pending fires once into a receiver that finds nothing and stays quiet.
 */
class AlarmScheduler(private val context: Context, private val time: TimeSource) {
    private val alarms = context.getSystemService(AlarmManager::class.java)

    private fun pending(action: String, uri: String, extra: Long = 0L, create: Boolean = true): PendingIntent? {
        val intent = Intent(context, AlarmReceiver::class.java)
            .setAction(action)
            .setData(Uri.parse(uri))
            .putExtra(AlarmReceiver.EXTRA_ID, extra)
        val flags = PendingIntent.FLAG_IMMUTABLE or if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, 0, intent, flags)
    }

    private fun setAt(at: Instant, intent: PendingIntent) {
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), intent)
    }

    fun scheduleReminder(reminder: Reminder) {
        val at = ReminderRules.nextFire(reminder.minuteOfDay, time.now(), time.zone())
        setAt(at, pending(AlarmReceiver.ACTION_REMINDER, "tapas://reminder/${reminder.id}", reminder.id)!!)
    }

    /** Schedules the evening summary, or cancels it when [minuteOfDay] is null. */
    fun scheduleSummary(minuteOfDay: Int?) {
        if (minuteOfDay == null) {
            pending(AlarmReceiver.ACTION_SUMMARY, "tapas://summary", create = false)?.let { alarms.cancel(it); it.cancel() }
            return
        }
        setAt(ReminderRules.nextFire(minuteOfDay, time.now(), time.zone()), pending(AlarmReceiver.ACTION_SUMMARY, "tapas://summary")!!)
    }

    /** Just after local midnight: widgets roll over to the new day even when the app isn't running. */
    fun scheduleMidnight() {
        val at = app.tapas.core.time.nextMidnight(time.now(), time.zone()).toInstant().plusSeconds(30)
        setAt(at, pending(AlarmReceiver.ACTION_MIDNIGHT, "tapas://midnight")!!)
    }

    fun scheduleTimerTarget(habitId: Long, at: Instant) =
        setAt(at, pending(AlarmReceiver.ACTION_TIMER_TARGET, "tapas://timer", habitId)!!)

    fun cancelTimerTarget() {
        pending(AlarmReceiver.ACTION_TIMER_TARGET, "tapas://timer", create = false)?.let { alarms.cancel(it); it.cancel() }
    }

    /** Brings every alarm in line with the stored reminders and settings. Safe to call often. */
    fun syncAll(reminders: List<Reminder>, activeHabitIds: Set<Long>, summaryMinute: Int?) {
        reminders.filter { it.habitId in activeHabitIds }.forEach(::scheduleReminder)
        scheduleSummary(summaryMinute)
    }
}
