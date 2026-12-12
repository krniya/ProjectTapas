package app.tapas.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tapas.R
import app.tapas.domain.HeatDay
import app.tapas.domain.HeatKind
import app.tapas.ui.Dates
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * A month grid: the day number sits above a small bead, so text never has to sit on a coloured
 * fill (which would fail contrast at the middle heat levels). Each past or current day is a
 * button with a full spoken description; this is the per-day accessible view of the heatmap.
 */
@Composable
fun MonthCalendar(
    month: YearMonth,
    weekStart: DayOfWeek,
    days: Map<LocalDate, HeatDay>,
    modifier: Modifier = Modifier,
    onDayClick: ((LocalDate) -> Unit)? = null,
) {
    val offset = (month.atDay(1).dayOfWeek.value - weekStart.value + 7) % 7
    val cells = offset + month.lengthOfMonth()
    val rows = (cells + 6) / 7
    val headers = (0L..6L).map { weekStart.plus(it) }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            headers.forEach { day ->
                Text(
                    day.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0 until 7) {
                    val index = r * 7 + c - offset + 1
                    if (index < 1 || index > month.lengthOfMonth()) {
                        Box(Modifier.weight(1f).height(56.dp))
                    } else {
                        val date = month.atDay(index)
                        DayCell(date, days[date], Modifier.weight(1f), onDayClick)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate, day: HeatDay?, modifier: Modifier, onDayClick: ((LocalDate) -> Unit)?) {
    val kind = day?.kind ?: HeatKind.Outside
    val isToday = day?.isToday == true
    val clickable = onDayClick != null && kind != HeatKind.Future
    val state = when (kind) {
        HeatKind.Scored -> stringResource(R.string.day_cell_scored, ((day?.fraction ?: 0f) * 100).toInt())
        HeatKind.Rest -> stringResource(R.string.day_cell_rest)
        HeatKind.Future -> stringResource(R.string.day_cell_future)
        HeatKind.Outside -> stringResource(R.string.day_cell_none)
    }
    val description = stringResource(R.string.day_cell_description, Dates.weekdayDayMonth(date), state) +
        if (isToday) ", " + stringResource(R.string.day_cell_today) else ""
    Column(
        modifier
            .height(56.dp)
            .padding(2.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(if (clickable) Modifier.clickable(role = Role.Button) { onDayClick?.invoke(date) } else Modifier)
            .semantics(mergeDescendants = true) { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelLarge.tabular.copy(fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium),
            color = if (kind == HeatKind.Future) MaterialTheme.colorScheme.onSurfaceVariant else TapasTheme.colors.ink,
        )
        Bead(day.toLook(), Modifier.padding(top = 4.dp), size = 14.dp, isToday = isToday)
    }
}

@ThemePreviews
@Composable
private fun MonthCalendarPreview() = TapasTheme {
    val weeks = sampleHeatWeeks()
    val days = weeks.flatMap { it.days }.filterNotNull().associateBy { it.date }
    MonthCalendar(YearMonth.of(2026, 12), DayOfWeek.MONDAY, days, Modifier.padding(16.dp), onDayClick = {})
}
