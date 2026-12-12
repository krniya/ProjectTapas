package app.tapas.widget

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import app.tapas.MainActivity
import app.tapas.R

/**
 * The Heatmap widget (4×2, resizable): the overall bead heatmap for as many recent weeks as fit,
 * with this week's share kept. Tapping it opens History.
 */
class HeatmapWidget : GlanceAppWidget() {
    override val sizeMode: SizeMode = SizeMode.Exact

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val snapshots = widgetSnapshots(context)
        val first = snapshots.first()
        provideContent {
            val snapshot by snapshots.collectAsState(first)
            HeatmapContent(context, snapshot)
        }
    }

    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        // Previews don't report a real widget size; draw them at a typical 4×2.
        provideContent {
            CompositionLocalProvider(LocalSize provides DpSize(340.dp, 190.dp)) { HeatmapContent(context, sampleSnapshot()) }
        }
    }
}

class HeatmapWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = HeatmapWidget()
}

private val GAP = 3.dp

@Composable
private fun HeatmapContent(context: Context, s: WidgetSnapshot) {
    val size = LocalSize.current
    val pad = 16.dp
    val header = 22.dp
    val availW = size.width - pad * 2
    val availH = size.height - pad * 2 - header - 8.dp
    // As many weeks as fit at a comfortable bead size, then size beads to fill the space.
    val fit = ((availW.value + GAP.value) / (14f + GAP.value)).toInt().coerceIn(4, WIDGET_MAX_WEEKS)
    val byWidth = (availW - GAP * (fit - 1)) / fit
    val byHeight = (availH - GAP * 6) / 7
    val cell: Dp = minOf(byWidth, byHeight).coerceIn(6.dp, 24.dp)
    val weeks = s.weeks.takeLast(fit)
    val rate = s.weekRate?.let { (it * 100).toInt() }
    val summary = if (rate != null) context.getString(R.string.widget_week_rate, rate) else context.getString(R.string.widget_week_new)
    val open = actionStartActivity(
        Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, MainActivity.TAB_HISTORY),
    )
    val description = context.getString(R.string.widget_heatmap_description, weeks.size, summary)

    Column(
        GlanceModifier.fillMaxSize().cornerRadius(28.dp).background(WidgetColors.sheet).padding(pad)
            .clickable(open).semantics { contentDescription = description },
    ) {
        Row(GlanceModifier.fillMaxWidth().height(header), verticalAlignment = Alignment.CenterVertically) {
            Text(
                context.getString(R.string.recent_weeks_caption, weeks.size),
                GlanceModifier.defaultWeight(),
                style = TextStyle(color = WidgetColors.muted, fontSize = 13.sp),
                maxLines = 1,
            )
            Text(summary, style = TextStyle(color = WidgetColors.ink, fontSize = 13.sp, fontWeight = FontWeight.Medium), maxLines = 1)
        }
        Spacer(GlanceModifier.height(8.dp))
        if (!s.hasHabits) {
            Text(context.getString(R.string.widget_no_habits), style = TextStyle(color = WidgetColors.muted, fontSize = 13.sp))
            return@Column
        }
        // Glance renders at most 10 children per Row or Column, so weeks are grouped in nines
        // (an outer row of up to 3 groups) and spacing is padding, not Spacer children.
        Box(GlanceModifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row {
            weeks.chunked(9).forEachIndexed { g, group ->
                Row(if (g > 0) GlanceModifier.padding(start = GAP) else GlanceModifier) {
                    group.forEachIndexed { w, week ->
                        Column(if (w > 0) GlanceModifier.padding(start = GAP) else GlanceModifier) {
                            week.days.forEachIndexed { d, day ->
                                WidgetBead(day.toBeadKind(), cell, if (d > 0) GlanceModifier.padding(top = GAP) else GlanceModifier)
                            }
                        }
                    }
                }
            }
        }
        }
    }
}
