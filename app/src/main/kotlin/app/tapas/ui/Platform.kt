package app.tapas.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Notification permission, asked for in context. [granted] refreshes when the app resumes. */
class NotificationPermission(val granted: Boolean, val request: () -> Unit, val openSettings: () -> Unit)

private fun Context.notificationsAllowed() = runCatching {
    ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED &&
        NotificationManagerCompat.from(this).areNotificationsEnabled()
}.getOrDefault(false)

@Composable
fun rememberNotificationPermission(): NotificationPermission {
    // Previews have no notification service: behave as if permission were granted.
    if (LocalInspectionMode.current) return NotificationPermission(granted = true, request = {}, openSettings = {})
    val context = LocalContext.current
    var granted by remember { mutableStateOf(context.notificationsAllowed()) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = context.notificationsAllowed() }
    LifecycleResumeEffect(Unit) {
        granted = context.notificationsAllowed()
        onPauseOrDispose {}
    }
    return NotificationPermission(
        granted = granted,
        request = { if (!context.notificationsAllowed()) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) },
        openSettings = {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        },
    )
}

/** The current instant, ticking once a second while [active]. Used for live timers. */
@Composable
fun rememberTickingNow(active: Boolean): Instant {
    var now by remember { mutableStateOf(Instant.now()) }
    LaunchedEffect(active) {
        while (active) {
            now = Instant.now()
            delay(1000 - System.currentTimeMillis() % 1000)
        }
    }
    return now
}

/** Formats minutes after midnight in the user's 12- or 24-hour preference. */
fun formatMinuteOfDay(context: Context, minuteOfDay: Int): String {
    val pattern = if (android.text.format.DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm a"
    return LocalTime.of(minuteOfDay / 60, minuteOfDay % 60).format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
}

/** "38:12" */
fun formatClock(totalSeconds: Long): String = "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
