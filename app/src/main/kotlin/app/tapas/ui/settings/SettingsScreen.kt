package app.tapas.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.tapas.R
import app.tapas.data.Settings
import app.tapas.data.SettingsRepository
import app.tapas.data.ThemeMode
import app.tapas.ui.components.HabitSheet
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.editor.TimeDialog
import app.tapas.ui.formatMinuteOfDay
import app.tapas.ui.rememberNotificationPermission
import app.tapas.ui.tapasViewModel
import app.tapas.ui.theme.TapasTheme
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

class SettingsViewModel(private val repo: SettingsRepository) : ViewModel() {
    val settings: StateFlow<Settings?> = repo.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    fun setTheme(mode: ThemeMode) = viewModelScope.launch { repo.setTheme(mode) }
    fun setWeekStart(day: DayOfWeek) = viewModelScope.launch { repo.setWeekStart(day) }
    fun setSummary(enabled: Boolean) = viewModelScope.launch { repo.setEveningSummary(enabled) }
    fun setSummaryMinute(minute: Int) = viewModelScope.launch { repo.setEveningSummaryMinute(minute) }
}

data class SettingsActions(
    val onBack: () -> Unit = {},
    val onTheme: (ThemeMode) -> Unit = {},
    val onWeekStart: (DayOfWeek) -> Unit = {},
    val onSummary: (Boolean) -> Unit = {},
    val onSummaryMinute: (Int) -> Unit = {},
    val onHabits: () -> Unit = {},
)

@Composable
fun SettingsRoute(onBack: () -> Unit, onHabits: () -> Unit, extra: @Composable ColumnScope.() -> Unit = {}) {
    val vm = tapasViewModel { SettingsViewModel(it.settings) }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val permission = rememberNotificationPermission()
    settings?.let {
        SettingsScreen(
            it,
            SettingsActions(
                onBack = onBack,
                onTheme = vm::setTheme,
                onWeekStart = vm::setWeekStart,
                onSummary = { on -> if (on) permission.request(); vm.setSummary(on) },
                onSummaryMinute = vm::setSummaryMinute,
                onHabits = onHabits,
            ),
            notificationsGranted = permission.granted,
            onOpenNotificationSettings = permission.openSettings,
            extra = extra,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: Settings,
    actions: SettingsActions,
    notificationsGranted: Boolean = true,
    onOpenNotificationSettings: () -> Unit = {},
    extra: @Composable ColumnScope.() -> Unit = {},
) {
    val context = LocalContext.current
    var pickingTime by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall) },
                navigationIcon = { IconButton(onClick = actions.onBack) { Icon(TapasIcons.Back, contentDescription = stringResource(R.string.back)) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section(R.string.settings_appearance)
            val themes = listOf(ThemeMode.SYSTEM to R.string.theme_system, ThemeMode.LIGHT to R.string.theme_light, ThemeMode.DARK to R.string.theme_dark)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                themes.forEachIndexed { i, (mode, label) ->
                    SegmentedButton(
                        selected = settings.theme == mode,
                        onClick = { actions.onTheme(mode) },
                        shape = SegmentedButtonDefaults.itemShape(i, themes.size),
                    ) { Text(stringResource(label)) }
                }
            }

            Section(R.string.settings_week_start)
            val days = listOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY, DayOfWeek.SATURDAY)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                days.forEachIndexed { i, day ->
                    SegmentedButton(
                        selected = settings.weekStart == day,
                        onClick = { actions.onWeekStart(day) },
                        shape = SegmentedButtonDefaults.itemShape(i, days.size),
                    ) { Text(day.getDisplayName(TextStyle.FULL, Locale.getDefault())) }
                }
            }

            Section(R.string.settings_notifications)
            HabitSheet {
                val time = formatMinuteOfDay(context, settings.eveningSummaryMinute)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(settings.eveningSummary, role = Role.Switch, onValueChange = actions.onSummary)
                        .heightIn(min = 72.dp)
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.evening_summary), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.evening_summary_desc, time), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(checked = settings.eveningSummary, onCheckedChange = null)
                }
                if (settings.eveningSummary) {
                    HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = TapasTheme.colors.hairline)
                    TextButton(onClick = { pickingTime = true }, modifier = Modifier.padding(start = 8.dp).heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.evening_summary_time))
                    }
                }
            }
            if (settings.eveningSummary && !notificationsGranted) {
                Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.notifications_off), Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = onOpenNotificationSettings, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.open_notification_settings)) }
                }
            }

            HabitSheet(Modifier.padding(top = 8.dp)) {
                Row(
                    Modifier.fillMaxWidth().clickable(onClick = actions.onHabits).heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.settings_habits), style = MaterialTheme.typography.titleMedium)
                        Text(stringResource(R.string.settings_habits_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(TapasIcons.Forward, contentDescription = null)
                }
            }
            extra()
            Row(Modifier.heightIn(min = 24.dp)) {}
        }
    }
    if (pickingTime) {
        TimeDialog(settings.eveningSummaryMinute, onDismiss = { pickingTime = false }) {
            actions.onSummaryMinute(it)
            pickingTime = false
        }
    }
}

@Composable
private fun Section(label: Int) {
    Text(
        stringResource(label),
        Modifier.padding(start = 12.dp, top = 12.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@ThemePreviews
@Composable
private fun SettingsPreview() = TapasTheme { SettingsScreen(Settings(eveningSummary = true), SettingsActions()) }
