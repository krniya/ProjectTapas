package app.tapas.ui.settings

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tapas.R
import app.tapas.ui.components.HabitSheet
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.theme.TapasTheme
import app.tapas.widget.HeatmapWidgetReceiver
import app.tapas.widget.TodayWidgetReceiver

/**
 * "Add to home screen" for each widget. Asks the launcher to pin it (the launcher shows its own
 * confirmation), so people never have to hunt through the widget picker. Hidden when the
 * launcher doesn't support pinning.
 */
@Composable
fun ColumnScope.WidgetsSection() {
    val context = LocalContext.current
    val manager = remember { AppWidgetManager.getInstance(context) }
    if (!manager.isRequestPinAppWidgetSupported) return
    Text(
        stringResource(R.string.widgets_section),
        Modifier.padding(start = 12.dp, top = 20.dp).semantics { heading() },
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    HabitSheet {
        WidgetRow(R.string.widget_today_name, R.string.widget_today_description) { pin(context, TodayWidgetReceiver::class.java) }
        HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = TapasTheme.colors.hairline)
        WidgetRow(R.string.widget_heatmap_name, R.string.widget_heatmap_picker_description) { pin(context, HeatmapWidgetReceiver::class.java) }
    }
}

private fun pin(context: Context, receiver: Class<*>) {
    AppWidgetManager.getInstance(context).requestPinAppWidget(ComponentName(context, receiver), null, null)
}

@Composable
private fun WidgetRow(title: Int, description: Int, onAdd: () -> Unit) {
    val addLabel = stringResource(R.string.widget_add_named, stringResource(title))
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = addLabel, onClick = onAdd).heightIn(min = 72.dp).padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(description), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(stringResource(R.string.widget_add), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Icon(TapasIcons.Plus, contentDescription = null, modifier = Modifier.padding(start = 6.dp), tint = MaterialTheme.colorScheme.primary)
    }
}
