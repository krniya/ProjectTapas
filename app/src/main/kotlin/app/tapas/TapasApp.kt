package app.tapas

import android.app.Application
import app.tapas.core.time.DayTicker
import app.tapas.core.time.SystemTimeSource
import app.tapas.core.time.TimeSource
import app.tapas.data.HabitRepository
import app.tapas.data.SettingsRepository
import app.tapas.data.db.TapasDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers

/** Manual dependency container: the app is small enough that a DI framework would only add build risk. */
class AppContainer(app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val time: TimeSource = SystemTimeSource
    val database: TapasDatabase by lazy { TapasDatabase.create(app) }
    val habits: HabitRepository by lazy { HabitRepository(database, time) }
    val settings: SettingsRepository by lazy { SettingsRepository(app) }
    val dayTicker: DayTicker by lazy { DayTicker(app, time, appScope) }
}

class TapasApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
