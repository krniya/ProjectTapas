package app.tapas.core.time

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate

/**
 * Emits the current local date and re-emits whenever it changes: at local midnight, when the
 * user changes the clock or timezone, and when the app returns to the foreground (a sleeping
 * phone can delay timers, so [refresh] is called from the activity's onResume).
 */
class DayTicker(
    context: Context,
    private val timeSource: TimeSource,
    scope: CoroutineScope,
) {
    private val refreshes = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    private val systemChanges = callbackFlow {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                trySend(timeSource.today())
            }
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_DATE_CHANGED)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        trySend(timeSource.today())
        val midnightLoop = launch {
            while (true) {
                val now = timeSource.now()
                val wait = Duration.between(now, nextMidnight(now, timeSource.zone()).toInstant())
                delay(wait.toMillis().coerceAtLeast(0) + 500)
                trySend(timeSource.today())
            }
        }
        val refreshLoop = launch { refreshes.collect { trySend(timeSource.today()) } }
        awaitClose {
            midnightLoop.cancel()
            refreshLoop.cancel()
            context.unregisterReceiver(receiver)
        }
    }

    val today: StateFlow<LocalDate> = systemChanges
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), timeSource.today())

    fun refresh() {
        refreshes.tryEmit(Unit)
    }
}
