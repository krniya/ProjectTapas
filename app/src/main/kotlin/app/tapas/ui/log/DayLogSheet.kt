package app.tapas.ui.log

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tapas.R
import app.tapas.domain.DayPlan
import app.tapas.domain.EditWindow
import app.tapas.ui.Dates
import app.tapas.ui.components.HabitDivider
import app.tapas.ui.components.HabitSheet
import app.tapas.ui.theme.TapasTheme
import java.time.LocalDate

/**
 * Every habit on one day, opened from a heatmap or calendar. Inside the edit window the rows can
 * be changed; older days are shown read-only with a short explanation.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DayLogSheet(plan: DayPlan, today: LocalDate, actions: LogActions, onDismiss: () -> Unit) {
    val readOnly = !EditWindow.isEditable(plan.date, today)
    var amountFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val items = plan.due + plan.other
    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = TapasTheme.colors.ground) {
        Column(
            Modifier.padding(horizontal = 12.dp).padding(bottom = 24.dp).navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                Dates.weekdayDayMonth(plan.date),
                Modifier.padding(horizontal = 12.dp).semantics { heading() },
                style = MaterialTheme.typography.headlineSmall,
            )
            if (readOnly) {
                Text(
                    stringResource(R.string.day_sheet_locked),
                    Modifier.padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (items.isEmpty()) {
                Text(
                    stringResource(R.string.nothing_due),
                    Modifier.padding(12.dp),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                HabitSheet {
                    items.forEachIndexed { i, item ->
                        if (i > 0) HabitDivider()
                        HabitItemRow(item, today, actions, readOnly = readOnly) { amountFor = item.habit.id }
                    }
                }
            }
        }
    }
    val editing = items.firstOrNull { it.habit.id == amountFor }
    if (editing != null) {
        AmountDialog(editing, onDismiss = { amountFor = null }) { amount ->
            actions.onSetAmount(editing, amount)
            amountFor = null
        }
    }
}
