package app.tapas

import android.app.Application
import app.tapas.core.time.DayTicker
import app.tapas.core.time.SystemTimeSource
import app.tapas.core.time.TimeSource
import app.tapas.data.FoodRepository
import app.tapas.data.HabitRepository
import app.tapas.data.SettingsRepository
import app.tapas.data.TimerStore
import app.tapas.data.TrainRepository
import app.tapas.data.backup.BackupManager
import app.tapas.data.db.TapasDatabase
import app.tapas.platform.AlarmScheduler
import app.tapas.platform.Notifier
import app.tapas.platform.TimerController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import app.tapas.widget.TapasWidgets
import app.tapas.widget.publishWidgetPreviews
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Manual dependency container: the app is small enough that a DI framework would only add build risk. */
class AppContainer(app: Application) {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val time: TimeSource = SystemTimeSource
    val database: TapasDatabase by lazy { TapasDatabase.create(app) }
    val habits: HabitRepository by lazy { HabitRepository(database, time) }
    val train: TrainRepository by lazy { TrainRepository(database, time) }
    val food: FoodRepository by lazy {
        FoodRepository(database, settings) { app.assets.open("food/foods.json").bufferedReader().use { it.readText() } }
    }
    val settings: SettingsRepository by lazy { SettingsRepository(app) }
    val dayTicker: DayTicker by lazy { DayTicker(app, time, appScope) }
    val notifier: Notifier by lazy { Notifier(app) }
    val scheduler: AlarmScheduler by lazy { AlarmScheduler(app, time) }
    val timer: TimerController by lazy { TimerController(TimerStore(app), habits, time, notifier, scheduler) }
    val backup: BackupManager by lazy {
        val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: ""
        BackupManager(database, settings, time, version)
    }

    /** Puts every reminder and the evening summary alarm in place from the stored data. */
    suspend fun syncAlarms() {
        val s = settings.settings.first()
        scheduler.syncAll(
            habits.reminders.first(),
            habits.activeHabits.first().map { it.id }.toSet(),
            s.eveningSummaryMinute.takeIf { s.eveningSummary },
        )
    }

    /**
     * Keeps home screen widgets current: any change to habits, entries, rest, settings or the
     * timer (from the app, a notification or a widget) redraws them. Debounced so a burst of
     * writes is one redraw.
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    fun watchWidgets(app: Application) {
        appScope.launch {
            combine(habits.activeHabits, habits.logs, habits.rests, settings.settings, timer.running) { a, b, c, d, e -> listOf(a, b, c, d, e) }
                .distinctUntilChanged()
                .debounce(300)
                .collect { runCatching { TapasWidgets.updateAll(app) } }
        }
        appScope.launch {
            val version = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).lastUpdateTime }.getOrDefault(0L)
            publishWidgetPreviews(app, version)
        }
    }

    /** Keeps alarms in step with reminders, habits and settings for as long as the process lives. */
    fun watchAlarms() {
        appScope.launch {
            combine(habits.reminders, habits.activeHabits, settings.settings) { reminders, active, s ->
                Triple(reminders, active.map { it.id }.toSet(), s.eveningSummaryMinute.takeIf { s.eveningSummary })
            }
                .distinctUntilChanged()
                .collect { (reminders, active, summary) ->
                    scheduler.syncAll(reminders, active, summary)
                    scheduler.scheduleMidnight()
                }
        }
    }
}

class TapasApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        container.notifier.createChannels()
        container.watchAlarms()
        container.watchWidgets(this)
        // Built-in exercises are added on first run and whenever an update brings new ones.
        container.appScope.launch { container.train.ensureCatalogue() }
    }
}
