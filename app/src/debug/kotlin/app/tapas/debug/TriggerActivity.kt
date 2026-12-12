package app.tapas.debug

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import app.tapas.platform.AlarmReceiver

/**
 * Debug-only: fires one of Tapas's alarms immediately, exactly as AlarmManager would.
 *   adb shell am start -n app.tapas/.debug.TriggerActivity --es what summary
 *   adb shell am start -n app.tapas/.debug.TriggerActivity --es what reminder --el id 1
 *   adb shell am start -n app.tapas/.debug.TriggerActivity --es what target --el id 3
 */
class TriggerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getLongExtra("id", -1)
        val action = when (intent.getStringExtra("what")) {
            "summary" -> AlarmReceiver.ACTION_SUMMARY
            "reminder" -> AlarmReceiver.ACTION_REMINDER
            "target" -> AlarmReceiver.ACTION_TIMER_TARGET
            else -> null
        }
        if (action != null) {
            sendBroadcast(
                Intent(this, AlarmReceiver::class.java)
                    .setAction(action)
                    .setData(Uri.parse("tapas://debug/$action/$id"))
                    .putExtra(AlarmReceiver.EXTRA_ID, id),
            )
        }
        finish()
    }
}
