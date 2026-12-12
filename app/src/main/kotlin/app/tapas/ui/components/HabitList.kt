package app.tapas.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular

/**
 * The white "prayer-book page" that groups habit rows. One sheet per section, not one card
 * per habit: rows are separated by inset hairlines that start after the leading bead.
 */
@Composable
fun HabitSheet(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = TapasTheme.colors.sheet,
    ) {
        Column(Modifier.padding(vertical = 6.dp), content = content)
    }
}

/** Hairline between rows, inset past the 48dp leading bead. */
@Composable
fun HabitDivider() {
    HorizontalDivider(Modifier.padding(start = 78.dp), thickness = 1.dp, color = TapasTheme.colors.hairline)
}

/**
 * One habit row: leading control (bead), name and status, optional trailing action.
 * Tapping the text area opens the habit's details; the controls act on their own.
 */
@Composable
fun HabitRow(
    title: String,
    status: String,
    leading: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    onOpen: (() -> Unit)? = null,
    openLabel: String? = null,
    statusHighlighted: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        leading()
        Column(
            Modifier
                .weight(1f)
                .then(if (onOpen != null) Modifier.clickable(onClickLabel = openLabel, onClick = onOpen) else Modifier)
                .padding(vertical = 4.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                status,
                style = MaterialTheme.typography.bodySmall.tabular,
                color = if (statusHighlighted) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        trailing?.invoke()
    }
}

/** The big date header: weekday in Gotu, with a quiet line under it. */
@Composable
fun DayHeader(title: String, subtitle: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(title, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground)
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** "तपस्": the small Devanagari wordmark that sits top-left on main screens. */
@Composable
fun TapasMark(modifier: Modifier = Modifier) {
    Text(
        "तपस्",
        modifier = modifier,
        style = MaterialTheme.typography.headlineSmall,
        color = TapasTheme.colors.mark,
    )
}

@ThemePreviews
@Composable
private fun HabitSheetPreview() = TapasTheme {
    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        DayHeader("Saturday", "12 December, the 214th day of practice")
        HabitSheet {
            HabitRow("Meditate", "21 days unbroken", leading = { CompletionBead(true, {}, "Meditate") })
            HabitDivider()
            HabitRow(
                "Water", "5 of 8 glasses",
                leading = { ProgressBead(0.62f, "5") },
                trailing = { Stepper({}, {}, "Remove a glass", "Add a glass") },
            )
            HabitDivider()
            HabitRow(
                "Study", "38:12 of 60 min", statusHighlighted = true,
                leading = { ProgressBead(0.63f, "38", running = true) },
                trailing = { InkPillButton("Pause", null, {}) },
            )
        }
        TapasMark()
    }
}
