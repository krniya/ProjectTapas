package app.tapas.ui.rest

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tapas.R
import app.tapas.domain.RestCancel
import app.tapas.domain.RestPeriod
import app.tapas.ui.Dates
import app.tapas.ui.components.Bead
import app.tapas.ui.components.BeadLook
import app.tapas.ui.components.HabitDivider
import app.tapas.ui.components.HabitSheet
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** A rest period with the name to show for it ("All habits" or the habit's name). */
data class RestItem(val rest: RestPeriod, val label: String?)

/**
 * Current and upcoming rest, each with the one action that's still honest: cancel (not started)
 * or end now (in progress). Past rest isn't listed and can't be changed.
 */
@Composable
fun RestSection(
    items: List<RestItem>,
    today: LocalDate,
    onPlan: () -> Unit,
    onCancel: (Long) -> Unit,
    modifier: Modifier = Modifier,
    planLabel: String = stringResource(R.string.plan_rest),
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            stringResource(R.string.rest_section),
            Modifier.padding(horizontal = 12.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        if (items.isEmpty()) {
            Text(
                stringResource(R.string.rest_none),
                Modifier.padding(horizontal = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            HabitSheet {
                items.forEachIndexed { i, item ->
                    if (i > 0) HabitDivider()
                    RestRow(item, today, onCancel)
                }
            }
        }
        FilledTonalButton(onClick = onPlan, modifier = Modifier.padding(horizontal = 12.dp).heightIn(min = 48.dp)) {
            Text(planLabel)
        }
    }
}

@Composable
private fun RestRow(item: RestItem, today: LocalDate, onCancel: (Long) -> Unit) {
    val name = item.label ?: stringResource(R.string.rest_all_habits)
    val range = Dates.range(item.rest.start, item.rest.end)
    val ongoing = !item.rest.start.isAfter(today)
    val change = RestCancel.of(item.rest, today)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Bead(BeadLook.Rest, size = 24.dp, modifier = Modifier.padding(horizontal = 12.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium)
            Text(
                if (ongoing) stringResource(R.string.rest_ongoing) + ", " + range else range,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (change != RestCancel.Keep) {
            val label = if (change == RestCancel.Delete) stringResource(R.string.rest_cancel) else stringResource(R.string.rest_end_now)
            val spoken = if (change == RestCancel.Delete) {
                stringResource(R.string.rest_cancel_named, name, range)
            } else {
                stringResource(R.string.rest_end_named, name, range)
            }
            TextButton(
                onClick = { onCancel(item.rest.id) },
                modifier = Modifier.heightIn(min = 48.dp).semantics { contentDescription = spoken },
            ) { Text(label) }
        }
    }
}

/** Picks a rest range starting today or later. A single tapped day is a one-day rest. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RestPlannerDialog(
    title: String,
    today: LocalDate,
    onPlan: (LocalDate, LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    val selectable = remember(today) {
        object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = !utcTimeMillis.toDate().isBefore(today)
            override fun isSelectableYear(year: Int) = year >= today.year
        }
    }
    val state = rememberDateRangePickerState(
        initialDisplayedMonthMillis = today.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        selectableDates = selectable,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            val start = state.selectedStartDateMillis
            TextButton(
                enabled = start != null,
                onClick = {
                    val s = start!!.toDate()
                    onPlan(s, state.selectedEndDateMillis?.toDate() ?: s)
                },
            ) { Text(stringResource(R.string.plan_rest)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DateRangePicker(
            state = state,
            modifier = Modifier.weight(1f),
            title = {
                Column(Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp)) {
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        stringResource(R.string.rest_picker_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
        )
    }
}

private fun Long.toDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
