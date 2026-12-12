package app.tapas.platform

import app.tapas.core.time.TimeSource
import app.tapas.data.HabitRepository
import app.tapas.data.RunningTimer
import app.tapas.data.TimerStore
import app.tapas.domain.GoalType
import app.tapas.domain.TimerRules
import app.tapas.domain.scheduleOn
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What screens need from the timer; a fake stands in for it in tests. */
interface TimerControls {
    val running: Flow<RunningTimer?>
    suspend fun start(habitId: Long): Long
    suspend fun pause(): Long
}

/**
 * The single duration timer. Pausing saves the session's time to the entry for the day it
 * started, so there is never a half-saved state to lose; starting again begins a new session.
 * Starting a different habit's timer pauses (and saves) the current one first.
 */
class TimerController(
    private val store: TimerStore,
    private val habits: HabitRepository,
    private val time: TimeSource,
    private val notifier: Notifier,
    private val scheduler: AlarmScheduler,
) : TimerControls {
    private val lock = Mutex()

    override val running: Flow<RunningTimer?> = store.running

    /** Starts timing [habitId] today. Returns the seconds saved for a timer that was paused to make way, if any. */
    override suspend fun start(habitId: Long): Long = lock.withLock {
        val saved = pauseLocked()
        val habit = habits.habit(habitId)?.takeIf { it.goalType == GoalType.DURATION && it.archivedOn == null } ?: return@withLock saved
        val now = time.now()
        val today = time.today()
        val timer = RunningTimer(habitId, now, today)
        store.save(timer)
        showLocked(timer)
        saved
    }

    /** Stops the timer and saves its time. Returns the seconds saved (0 if nothing was running). */
    override suspend fun pause(): Long = lock.withLock { pauseLocked() }

    private suspend fun pauseLocked(): Long {
        val timer = store.current() ?: return 0
        val seconds = TimerRules.elapsedSeconds(timer.startedAt, time.now())
        if (seconds > 0) habits.adjust(timer.habitId, timer.startedOn, seconds.toInt())
        store.clear()
        notifier.cancel(Notifier.ID_TIMER)
        notifier.cancel(Notifier.ID_TIMER_DONE)
        scheduler.cancelTimerTarget()
        return seconds
    }

    /** Re-posts the ongoing notification and target alarm, e.g. after a reboot. */
    suspend fun restore() = lock.withLock {
        val timer = store.current() ?: return@withLock
        if (habits.habit(timer.habitId)?.archivedOn != null) {
            pauseLocked()
        } else {
            showLocked(timer)
        }
    }

    /** The target-time alarm fired: tell the user once, keep counting. */
    suspend fun onTargetReached(habitId: Long) = lock.withLock {
        val timer = store.current()?.takeIf { it.habitId == habitId && !it.targetAlerted } ?: return@withLock
        val habit = habits.habit(habitId) ?: return@withLock
        val target = habit.scheduleOn(timer.startedOn)?.target ?: habit.currentSchedule.target
        notifier.targetReached(habit, target)
        store.save(timer.copy(targetAlerted = true))
    }

    private suspend fun showLocked(timer: RunningTimer) {
        val habit = habits.habit(timer.habitId) ?: return
        val logged = habits.value(timer.habitId, timer.startedOn)
        val target = habit.scheduleOn(timer.startedOn)?.target ?: habit.currentSchedule.target
        notifier.timer(habit, timer.startedAt, logged, target)
        val at = TimerRules.targetAt(timer.startedAt, logged, target)
        if (at != null && !timer.targetAlerted && at.isAfter(time.now())) {
            scheduler.scheduleTimerTarget(timer.habitId, at)
        } else {
            scheduler.cancelTimerTarget()
        }
    }
}
