package app.tapas.ui.settings

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.tapas.AppContainer
import app.tapas.R
import app.tapas.data.backup.BackupInvalid
import app.tapas.data.backup.BackupSummary
import app.tapas.ui.Dates
import app.tapas.ui.components.HabitSheet
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.tapasViewModel
import app.tapas.ui.theme.TapasTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Where the backup flow is: idle, a file ready to confirm, or a result to report. */
sealed interface BackupState {
    data object Idle : BackupState
    data object Working : BackupState
    data class Confirm(val summary: BackupSummary) : BackupState
    data class Exported(val habits: Int) : BackupState
    data class Restored(val habits: Int) : BackupState
    data class Failed(val reason: BackupInvalid.Reason?, val detail: String) : BackupState
}

class BackupViewModel(private val container: AppContainer) : ViewModel() {
    private val _state = MutableStateFlow<BackupState>(BackupState.Idle)
    val state: StateFlow<BackupState> = _state.asStateFlow()

    fun export(context: Context, uri: Uri) = viewModelScope.launch {
        _state.value = BackupState.Working
        _state.value = runCatching {
            val text = container.backup.export()
            withContext(Dispatchers.IO) {
                context.contentResolver.openOutputStream(uri, "wt")?.use { it.write(text.toByteArray()) } ?: error("Couldn't open the file")
            }
            BackupState.Exported(container.habits.allHabits.first().size)
        }.getOrElse { BackupState.Failed(null, it.message.orEmpty()) }
    }

    fun open(context: Context, uri: Uri) = viewModelScope.launch {
        _state.value = BackupState.Working
        _state.value = try {
            val text = withContext(Dispatchers.IO) {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) } ?: error("Couldn't open the file")
            }
            BackupState.Confirm(withContext(Dispatchers.Default) { container.backup.read(text) })
        } catch (e: BackupInvalid) {
            BackupState.Failed(e.reason, e.detail)
        } catch (e: Exception) {
            BackupState.Failed(null, e.message.orEmpty())
        }
    }

    fun restore(summary: BackupSummary) = viewModelScope.launch {
        _state.value = BackupState.Working
        _state.value = runCatching {
            container.timer.pause() // a running timer belongs to the data being replaced
            container.backup.restore(summary)
            container.syncAlarms()
            BackupState.Restored(summary.habits)
        }.getOrElse { BackupState.Failed(null, it.message.orEmpty()) }
    }

    fun dismiss() {
        _state.value = BackupState.Idle
    }
}

/** Backup & restore plus About: shown at the bottom of Settings. */
@Composable
fun ColumnScope.BackupAndAbout(today: java.time.LocalDate) {
    val vm = tapasViewModel { BackupViewModel(it) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val exporter = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) vm.export(context, uri)
    }
    val opener = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.open(context, uri)
    }
    var showLicences by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }

    SectionHeading(R.string.backup_section)
    Text(
        stringResource(R.string.backup_explainer),
        Modifier.padding(horizontal = 12.dp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    HabitSheet {
        ActionRow(R.string.backup_export, R.string.backup_export_desc) { exporter.launch("tapas-backup-$today.json") }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = TapasTheme.colors.hairline)
        ActionRow(R.string.backup_restore, R.string.backup_restore_desc) { opener.launch(arrayOf("application/json", "text/plain", "application/octet-stream")) }
    }
    val status = when (val s = state) {
        BackupState.Working -> stringResource(R.string.backup_working)
        is BackupState.Exported -> pluralStringResource(R.plurals.backup_exported, s.habits, s.habits)
        is BackupState.Restored -> pluralStringResource(R.plurals.backup_restored, s.habits, s.habits)
        else -> null
    }
    if (status != null) {
        Text(status, Modifier.padding(horizontal = 12.dp).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.bodyMedium)
    }

    SectionHeading(R.string.about_section)
    HabitSheet {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(stringResource(R.string.about_version, versionName(context)), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.about_privacy), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = TapasTheme.colors.hairline)
        ActionRow(R.string.about_licences, R.string.about_licences_desc) { showLicences = true }
    }

    when (val s = state) {
        is BackupState.Confirm -> AlertDialog(
            onDismissRequest = vm::dismiss,
            title = { Text(stringResource(R.string.restore_title)) },
            text = {
                Text(
                    stringResource(
                        R.string.restore_body,
                        pluralStringResource(R.plurals.restore_habits, s.summary.habits, s.summary.habits),
                        pluralStringResource(R.plurals.restore_entries, s.summary.entries, s.summary.entries),
                        s.summary.firstDay?.let { Dates.long(it) } ?: "–",
                    ),
                )
            },
            confirmButton = { TextButton(onClick = { vm.restore(s.summary) }) { Text(stringResource(R.string.restore_confirm), color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = vm::dismiss) { Text(stringResource(R.string.cancel)) } },
        )
        is BackupState.Failed -> AlertDialog(
            onDismissRequest = vm::dismiss,
            title = { Text(stringResource(R.string.backup_failed_title)) },
            text = {
                Text(
                    when (s.reason) {
                        BackupInvalid.Reason.NOT_JSON -> stringResource(R.string.backup_not_json)
                        BackupInvalid.Reason.NOT_TAPAS -> stringResource(R.string.backup_not_tapas)
                        BackupInvalid.Reason.TOO_NEW -> stringResource(R.string.backup_too_new)
                        BackupInvalid.Reason.BROKEN -> stringResource(R.string.backup_broken, s.detail)
                        null -> stringResource(R.string.backup_io_failed, s.detail)
                    },
                )
            },
            confirmButton = { TextButton(onClick = vm::dismiss) { Text(stringResource(R.string.ok)) } },
        )
        else -> Unit
    }
    if (showLicences) LicencesDialog { showLicences = false }
}

private fun versionName(context: Context): String =
    runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "1.0"

@Composable
private fun SectionHeading(label: Int) {
    Text(
        stringResource(label),
        Modifier.padding(start = 12.dp, top = 20.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun ActionRow(title: Int, description: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(description), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(TapasIcons.Forward, contentDescription = null)
    }
}

/** The licence texts bundled in assets/licenses, shown in a scrolling dialog. */
@Composable
private fun LicencesDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val text = androidx.compose.runtime.remember {
        val assets = context.assets
        buildString {
            append(context.getString(R.string.licences_intro))
            assets.list("licenses").orEmpty().sorted().forEach { name ->
                append("\n\n— ").append(name.removeSuffix(".txt")).append(" —\n\n")
                append(assets.open("licenses/$name").bufferedReader().use { it.readText() }.trim())
            }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.about_licences)) },
        text = { Text(text, Modifier.verticalScroll(rememberScrollState()), style = MaterialTheme.typography.bodySmall) },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.ok)) } },
    )
}
