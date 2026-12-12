package app.tapas.ui.showcase

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import app.tapas.R
import app.tapas.ui.components.BeadHeatmap
import app.tapas.ui.components.CompletionBead
import app.tapas.ui.components.DayHeader
import app.tapas.ui.components.HabitDivider
import app.tapas.ui.components.HabitRow
import app.tapas.ui.components.HabitSheet
import app.tapas.ui.components.HeatLegend
import app.tapas.ui.components.InkPillButton
import app.tapas.ui.components.MalaStrand
import app.tapas.ui.components.ProgressBead
import app.tapas.ui.components.Stepper
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.TapasMark
import app.tapas.ui.components.TapasNavigationBar
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.components.TopLevelDestination
import app.tapas.ui.components.sampleHeatWeeks
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import kotlinx.coroutines.delay

/**
 * A working sample of the Today screen built only from the design-system components,
 * so the look, motion and haptics can be tried on a phone before phase 1 adds real data.
 */
@Composable
fun DesignShowcaseScreen() {
    var meditate by rememberSaveable { mutableStateOf(true) }
    var stretch by rememberSaveable { mutableStateOf(false) }
    var water by rememberSaveable { mutableIntStateOf(5) }
    var studySeconds by rememberSaveable { mutableIntStateOf(38 * 60 + 12) }
    var running by rememberSaveable { mutableStateOf(true) }
    var tab by remember { mutableStateOf(TopLevelDestination.Today) }

    LaunchedEffect(running) {
        while (running) {
            delay(1000)
            studySeconds++
        }
    }

    val studyTarget = 60 * 60
    val progress = listOf(
        if (meditate) 1f else 0f,
        water / 8f,
        studySeconds / studyTarget.toFloat(),
        if (stretch) 1f else 0f,
    )
    val kept = progress.count { it >= 1f }
    val clock = "%d:%02d".format(studySeconds / 60, studySeconds % 60)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = { TapasNavigationBar(tab, { tab = it }) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 24.dp)),
        ) {
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                TapasMark(Modifier.weight(1f))
                FilledTonalIconButton(
                    onClick = {},
                    modifier = Modifier.size(48.dp),
                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = TapasTheme.colors.beadTrack),
                ) { Icon(TapasIcons.Settings, contentDescription = stringResource(R.string.action_settings)) }
            }
            DayHeader(
                stringResource(R.string.showcase_day),
                stringResource(R.string.showcase_subtitle),
                Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp),
            )
            Row(Modifier.padding(start = 12.dp, end = 12.dp, top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                MalaStrand(progress, Modifier.weight(1f))
                Spacer(Modifier.width(12.dp))
                Text(stringResource(R.string.showcase_kept, kept, progress.size), style = MaterialTheme.typography.titleSmall)
            }
            Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 24.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.showcase_heatmap_caption), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                BeadHeatmap(sampleHeatWeeks())
                HeatLegend()
            }
            HabitSheet(Modifier.padding(top = 20.dp)) {
                HabitRow(
                    stringResource(R.string.showcase_meditate),
                    stringResource(R.string.showcase_meditate_status),
                    leading = { CompletionBead(meditate, { meditate = it }, stringResource(R.string.showcase_meditate)) },
                    onOpen = {}, openLabel = stringResource(R.string.open_details),
                )
                HabitDivider()
                HabitRow(
                    stringResource(R.string.showcase_water),
                    stringResource(R.string.showcase_water_status, water),
                    leading = { ProgressBead(water / 8f, water.toString()) },
                    onOpen = {}, openLabel = stringResource(R.string.open_details),
                    trailing = {
                        Stepper(
                            onDecrement = { if (water > 0) water-- },
                            onIncrement = { water++ },
                            decrementLabel = stringResource(R.string.showcase_water_less),
                            incrementLabel = stringResource(R.string.showcase_water_more),
                            decrementEnabled = water > 0,
                        )
                    },
                )
                HabitDivider()
                HabitRow(
                    stringResource(R.string.showcase_study),
                    stringResource(if (running) R.string.showcase_study_status_running else R.string.showcase_study_status, clock),
                    statusHighlighted = running,
                    leading = { ProgressBead(studySeconds / studyTarget.toFloat(), (studySeconds / 60).toString(), running = running) },
                    onOpen = {}, openLabel = stringResource(R.string.open_details),
                    trailing = {
                        InkPillButton(
                            text = stringResource(if (running) R.string.timer_pause else R.string.timer_start),
                            icon = if (running) TapasIcons.Pause else TapasIcons.Play,
                            onClick = { running = !running },
                            stateLabel = stringResource(if (running) R.string.timer_running else R.string.timer_paused),
                        )
                    },
                )
                HabitDivider()
                HabitRow(
                    stringResource(R.string.showcase_stretch),
                    stringResource(R.string.showcase_stretch_status),
                    leading = { CompletionBead(stretch, { stretch = it }, stringResource(R.string.showcase_stretch)) },
                    onOpen = {}, openLabel = stringResource(R.string.open_details),
                )
            }
        }
    }
}

@ThemePreviews
@Composable
private fun DesignShowcasePreview() = TapasTheme { DesignShowcaseScreen() }

@Preview(name = "Phone", device = "spec:width=411dp,height=891dp", showSystemUi = true)
@Composable
private fun DesignShowcasePhonePreview() = TapasTheme { DesignShowcaseScreen() }
