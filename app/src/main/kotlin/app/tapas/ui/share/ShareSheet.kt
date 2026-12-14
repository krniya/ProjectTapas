package app.tapas.ui.share

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapas.R
import app.tapas.domain.CardKind
import app.tapas.domain.CardLook
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import app.tapas.domain.Habit
import app.tapas.domain.MilestoneCard
import app.tapas.domain.Schedule
import app.tapas.domain.ShareCard
import app.tapas.domain.StreakCard
import app.tapas.domain.StreakUnit
import app.tapas.domain.WeekCard
import app.tapas.platform.CardText
import app.tapas.platform.ShareCardRenderer
import app.tapas.platform.ShareImages
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.tapasViewModel
import app.tapas.ui.theme.TapasTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

data class ShareActions(
    val onKind: (CardKind) -> Unit = {},
    val onLook: (CardLook) -> Unit = {},
    val onShowName: (Boolean) -> Unit = {},
    val onHabit: (Long) -> Unit = {},
    val onInstagram: () -> Unit = {},
    val onShare: () -> Unit = {},
    val onSave: () -> Unit = {},
)

/** The bottom sheet that makes a story image (SPEC §9.1). [habitId] preselects a habit. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(habitId: Long?, onDismiss: () -> Unit) {
    val vm = tapasViewModel(key = "share-$habitId") { ShareViewModel(habitId, it.habits, it.settings, it.dayTicker.today) }
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val renderer = remember { ShareCardRenderer(context) }
    val text = cardText(state)
    val card = displayedCard(state)
    // The preview is the real image, so what you see is exactly what gets shared.
    val bitmap by produceState<Bitmap?>(null, card, state.choice.look, text) {
        value = card?.let { c -> withContext(Dispatchers.Default) { renderer.render(c, state.choice.look, text) } }
    }
    val instagram = remember { ShareImages.isInstalled(context, ShareImages.INSTAGRAM) }

    fun send(pkg: String?) {
        val image = bitmap ?: return
        scope.launch {
            val uri = ShareImages.write(context, image)
            val intent = ShareImages.sendIntent(uri, pkg)
            runCatching {
                context.startActivity(if (pkg == null) Intent.createChooser(intent, context.getString(R.string.share_chooser)) else intent)
            }
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, containerColor = TapasTheme.colors.sheet) {
        ShareSheetContent(
            state = state,
            preview = bitmap?.asImageBitmap(),
            instagram = instagram,
            actions = ShareActions(
                onKind = vm::setKind,
                onLook = vm::setLook,
                onShowName = vm::setShowName,
                onHabit = vm::setHabit,
                onInstagram = { send(ShareImages.INSTAGRAM) },
                onShare = { send(null) },
                onSave = {
                    bitmap?.let { image ->
                        val name = "tapas-${state.choice.kind.name.lowercase()}-${card?.today}"
                        scope.launch { saved(context, ShareImages.saveToPictures(context, image, name)) }
                    }
                },
            ),
        )
    }
}

private fun saved(context: Context, ok: Boolean) {
    Toast.makeText(context, if (ok) R.string.share_saved else R.string.share_save_failed, Toast.LENGTH_SHORT).show()
}

/** The week card names habits only when the person chooses to. */
@Composable
private fun displayedCard(state: ShareUiState): ShareCard? {
    val card = state.card
    if (card !is WeekCard || state.choice.showName) return card
    val hidden = card.rows.indices.map { stringResource(R.string.share_habit_hidden, it + 1) }
    return card.copy(rows = card.rows.mapIndexed { i, row -> row.copy(name = hidden[i]) })
}

@Composable
private fun cardText(state: ShareUiState): CardText {
    val footer = stringResource(R.string.share_footer)
    val named = state.choice.showName
    val dayMonth = DateTimeFormatter.ofPattern("d MMMM", Locale.getDefault())
    val full = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault())
    return when (val card = state.card) {
        is StreakCard -> {
            val days = card.unit == StreakUnit.DAYS
            val headline = when {
                card.count == 0 -> stringResource(R.string.share_streak_none)
                named && days -> pluralStringResource(R.plurals.share_streak_days_named, card.count, card.habitName, card.count)
                named -> pluralStringResource(R.plurals.share_streak_weeks_named, card.count, card.habitName, card.count)
                days -> pluralStringResource(R.plurals.share_streak_days, card.count, card.count)
                else -> pluralStringResource(R.plurals.share_streak_weeks, card.count, card.count)
            }
            CardText(headline, card.since?.let { stringResource(R.string.share_since, it.format(dayMonth)) }, footer)
        }
        is MilestoneCard -> {
            val days = card.unit == StreakUnit.DAYS
            val unit = stringResource(if (days) R.string.share_unit_days else R.string.share_unit_weeks)
            val mala = card.count == 108 && days
            val headline = when {
                card.count == 0 -> stringResource(R.string.share_streak_none)
                mala && named -> stringResource(R.string.share_full_mala_named, card.habitName)
                mala -> stringResource(R.string.share_full_mala)
                named && days -> pluralStringResource(R.plurals.share_ring_named, card.count, card.habitName, card.count)
                named -> pluralStringResource(R.plurals.share_ring_weeks_named, card.count, card.habitName, card.count)
                card.reached != null -> stringResource(R.string.share_ring_past, card.reached, unit)
                else -> stringResource(R.string.share_ring)
            }
            CardText(
                headline = headline,
                subline = card.since?.let { stringResource(R.string.share_range, it.format(dayMonth), card.today.format(full)) },
                footer = footer,
                unit = unit,
            )
        }
        is WeekCard -> CardText(
            headline = stringResource(R.string.share_kind_week),
            subline = if (card.due > 0) pluralStringResource(R.plurals.share_week_kept, card.due, card.kept, card.due) else null,
            footer = footer,
            more = stringResource(R.string.share_week_more),
        )
        null -> CardText("", null, footer)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheetContent(state: ShareUiState, preview: ImageBitmap?, instagram: Boolean, actions: ShareActions) {
    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 24.dp)
            .navigationBarsPadding(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.share_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineSmall)

        val kinds = CardKind.entries
        val kindLabels = listOf(R.string.share_kind_streak, R.string.share_kind_milestone, R.string.share_kind_week)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            kinds.forEachIndexed { i, kind ->
                SegmentedButton(
                    selected = state.choice.kind == kind,
                    onClick = { actions.onKind(kind) },
                    shape = SegmentedButtonDefaults.itemShape(i, kinds.size),
                    icon = {},
                ) { Text(stringResource(kindLabels[i]), maxLines = 1) }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CardPreview(preview, Modifier.width(150.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                if (state.choice.kind != CardKind.Week) HabitPicker(state, actions.onHabit)
                LookPicker(state.choice.look, actions.onLook)
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .toggleable(state.choice.showName, role = Role.Switch, onValueChange = actions.onShowName),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.share_show_name), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = state.choice.showName, onCheckedChange = null)
                }
            }
        }

        val ready = preview != null
        if (instagram) {
            Button(onClick = actions.onInstagram, enabled = ready, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) {
                Text(stringResource(R.string.share_instagram))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val shareButton: @Composable (Modifier) -> Unit = { m ->
                if (instagram) {
                    OutlinedButton(onClick = actions.onShare, enabled = ready, modifier = m) { Text(stringResource(R.string.share_other)) }
                } else {
                    Button(onClick = actions.onShare, enabled = ready, modifier = m) { Text(stringResource(R.string.share_other)) }
                }
            }
            shareButton(Modifier.weight(1f).heightIn(min = 48.dp))
            OutlinedButton(onClick = actions.onSave, enabled = ready, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(stringResource(R.string.share_save))
            }
        }
        Text(
            stringResource(R.string.share_privacy),
            Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun CardPreview(preview: ImageBitmap?, modifier: Modifier) {
    val description = stringResource(R.string.share_preview)
    Box(
        modifier
            .aspectRatio(9f / 16f)
            .clip(RoundedCornerShape(14.dp))
            .background(TapasTheme.colors.beadTrack)
            .semantics { contentDescription = description },
    ) {
        if (preview != null) Image(preview, contentDescription = null, Modifier.fillMaxWidth())
    }
}

@Composable
private fun HabitPicker(state: ShareUiState, onHabit: (Long) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.share_habit), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Box {
            OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(state.habit?.name.orEmpty(), Modifier.weight(1f), maxLines = 1)
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                state.habits.forEach { habit ->
                    DropdownMenuItem(text = { Text(habit.name) }, onClick = { onHabit(habit.id); open = false })
                }
            }
        }
    }
}

private val Swatches = mapOf(
    CardLook.Indigo to Color(0xFF1C2A5C),
    CardLook.Paper to Color(0xFFEDEFF3),
    CardLook.Night to Color(0xFF0F1426),
)

@Composable
private fun LookPicker(look: CardLook, onLook: (CardLook) -> Unit) {
    val names = mapOf(
        CardLook.Indigo to stringResource(R.string.share_look_indigo),
        CardLook.Paper to stringResource(R.string.share_look_paper),
        CardLook.Night to stringResource(R.string.share_look_night),
    )
    Column {
        Text(stringResource(R.string.share_look), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            CardLook.entries.forEach { option ->
                val selected = option == look
                Box(
                    Modifier
                        .size(48.dp)
                        .selectable(selected, role = Role.RadioButton, onClick = { onLook(option) })
                        .semantics { contentDescription = names.getValue(option) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        Modifier
                            .size(36.dp)
                            .then(if (selected) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, CircleShape) else Modifier)
                            .padding(if (selected) 4.dp else 0.dp)
                            .clip(CircleShape)
                            .background(Swatches.getValue(option))
                            .border(1.dp, TapasTheme.colors.hairline, CircleShape),
                    )
                }
            }
        }
    }
}

@ThemePreviews
@Composable
private fun ShareSheetPreview() = TapasTheme {
    val habit = Habit(1, "Meditate", null, GoalType.DURATION, null, 0, LocalDate.of(2026, 1, 1), null,
        listOf(Schedule(LocalDate.of(2026, 1, 1), Frequency.Daily, 600)))
    Surface(color = TapasTheme.colors.sheet) {
        ShareSheetContent(
            state = ShareUiState(loading = false, habits = listOf(habit), choice = ShareChoice(habitId = 1)),
            preview = null,
            instagram = true,
            actions = ShareActions(),
        )
    }
}
