package app.tapas.ui.food

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapas.R
import app.tapas.domain.food.FoodProfile
import app.tapas.domain.food.FoodStats
import app.tapas.domain.food.Goal
import app.tapas.domain.food.TrendPoint
import app.tapas.domain.food.WeightEntry
import app.tapas.domain.food.WeightProgress
import app.tapas.ui.Dates
import app.tapas.ui.abilities.XpStrand
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import app.tapas.ui.train.CardColumn
import app.tapas.ui.train.kg
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt

/** One decimal, the precision of a bathroom scale. */
private fun kilos(v: Double) = kg((v * 10).roundToInt() / 10.0)

@Composable
fun WeightRoute(onBack: () -> Unit, onPlan: () -> Unit) {
    val vm = foodVm()
    val data by vm.data.collectAsStateWithLifecycle()
    data?.let { d -> WeightScreen(d, onBack, onPlan, onLog = { vm.logWeight(d.today, it) }, onDelete = { vm.deleteWeight(it) }) }
}

@Composable
fun WeightScreen(data: FoodData, onBack: () -> Unit, onPlan: () -> Unit, onLog: (Double) -> Unit, onDelete: (LocalDate) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var logging by rememberSaveable { mutableStateOf(false) }
    val goal = data.profile?.goalKg
    val w = remember(data.weights, goal) { FoodStats.weight(data.weights, goal) }
    FoodScaffold(stringResource(R.string.weight_title), headline(w), onBack) {
        if (w.points.isNotEmpty()) {
            CardColumn {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(kilos(w.now!!), Modifier.alignByBaseline(), style = MaterialTheme.typography.displayMedium.tabular)
                    Text(stringResource(R.string.weight_trend_unit), Modifier.alignByBaseline(), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                if (w.points.size > 1) TrendChart(w.points.filter { ChronoUnit.DAYS.between(it.date, data.today) <= 180 }.ifEmpty { w.points })
            }
        }
        Button(onClick = { logging = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp)) { Text(stringResource(R.string.weight_log)) }
        CardColumn {
            if (goal == null) {
                TextButton(onClick = onPlan, modifier = Modifier.heightIn(min = 48.dp)) { Text(stringResource(R.string.weight_set_goal)) }
            } else {
                val now = w.now
                val start = w.start
                val left = now?.let { abs(it - goal) }
                val there = now != null && (left!! < 0.1 || (start != null && (start - goal) * (now - goal) < 0))
                Pair(stringResource(R.string.weight_goal, kilos(goal)), if (there) stringResource(R.string.weight_reached) else left?.let { stringResource(R.string.weight_to_go, kilos(it)) }.orEmpty(), strong = true)
                if (now != null && start != null && abs(start - goal) >= 0.1) {
                    XpStrand(if (there) 1f else ((start - now) / (start - goal)).toFloat().coerceIn(0f, 1f), 22.dp, Modifier.clearAndSetSemantics {})
                }
            }
            Pair(
                stringResource(R.string.weight_pace),
                w.pace?.let {
                    when {
                        abs(it) < 0.05 -> stringResource(R.string.weight_pace_flat)
                        it < 0 -> stringResource(R.string.weight_pace_down, kg(-it))
                        else -> stringResource(R.string.weight_pace_up, kg(it))
                    }
                } ?: stringResource(R.string.weight_pace_unknown),
            )
            w.reach?.takeIf { it.isAfter(data.today) }?.let { Pair(stringResource(R.string.weight_reach), stringResource(R.string.weight_reach_on, Dates.dayMonth(it))) }
        }
        Text(stringResource(R.string.weight_note), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        if (data.weights.isNotEmpty()) {
            CardColumn {
                Text(stringResource(R.string.weight_recent), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                Column {
                    data.weights.takeLast(7).reversed().forEach { e ->
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(Dates.short(e.date), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            Text(stringResource(R.string.kg, kg(e.kg)), style = MaterialTheme.typography.bodyLarge.tabular)
                            IconButton(onClick = { onDelete(e.date) }) { Icon(TapasIcons.Close, contentDescription = stringResource(R.string.weight_delete, Dates.short(e.date))) }
                        }
                    }
                }
            }
        }
    }
    if (logging) {
        WeightDialog(data.weights.lastOrNull()?.kg ?: data.bodyweight, onDismiss = { logging = false }) {
            onLog(it)
            logging = false
        }
    }
}

@Composable
private fun headline(w: WeightProgress): String {
    val first = w.points.firstOrNull()
    val last = w.points.lastOrNull()
    if (first == null || last == null || first.date == last.date) return stringResource(R.string.weight_first)
    val days = ChronoUnit.DAYS.between(first.date, last.date).toInt()
    val span = if (days < 14) pluralStringResource(R.plurals.span_days, days, days) else (days / 7).let { pluralStringResource(R.plurals.span_weeks, it, it) }
    val change = last.trend - first.trend
    return when {
        abs(change) < 0.1 -> stringResource(R.string.weight_steady, span)
        change < 0 -> stringResource(R.string.weight_down, kilos(-change), span)
        else -> stringResource(R.string.weight_up, kilos(change), span)
    }
}

@Composable
private fun Pair(label: String, value: String, strong: Boolean = false) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(label, Modifier.weight(1f), style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge)
        Text(value, style = MaterialTheme.typography.bodyLarge.tabular, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Weigh-ins as pale dots, the trend as the line through them. */
@Composable
private fun TrendChart(points: List<TrendPoint>) {
    val colors = TapasTheme.colors
    val scheme = MaterialTheme.colorScheme
    val lowest = points.minOf { minOf(it.kg, it.trend) }
    val highest = points.maxOf { maxOf(it.kg, it.trend) }
    val step = when {
        highest - lowest <= 4 -> 1.0
        highest - lowest <= 10 -> 2.0
        else -> 5.0
    }
    val bottom = floor((lowest - 0.2) / step) * step
    val top = ceil((highest + 0.2) / step) * step
    val lines = ((top - bottom) / step).roundToInt()
    val first = points.first().date
    val span = ChronoUnit.DAYS.between(first, points.last().date).coerceAtLeast(1)
    val label = stringResource(R.string.weight_chart, kilos(points.first().trend), kilos(points.last().trend))
    Row(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = label }) {
        Column(Modifier.weight(1f)) {
            Canvas(Modifier.fillMaxWidth().height(170.dp)) {
                fun x(d: LocalDate) = size.width * ChronoUnit.DAYS.between(first, d) / span
                fun y(v: Double) = (size.height * (top - v) / (top - bottom)).toFloat()
                for (i in 0..lines) y(bottom + i * step).let { drawLine(colors.hairline, Offset(0f, it), Offset(size.width, it), 1.dp.toPx()) }
                points.forEach { drawCircle(colors.heat[1], 2.6.dp.toPx(), Offset(x(it.date), y(it.kg))) }
                val path = Path()
                points.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.date), y(p.trend)) else path.lineTo(x(p.date), y(p.trend)) }
                drawPath(path, colors.heat[4], style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                val end = Offset(x(points.last().date), y(points.last().trend))
                drawCircle(colors.sheet, 7.dp.toPx(), end)
                drawCircle(colors.heat[4], 5.dp.toPx(), end)
            }
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                listOf(first, first.plusDays(span / 2), points.last().date).distinct().forEach {
                    Text(Dates.short(it), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                }
            }
        }
        // One label on each gridline, centred on it.
        Box(Modifier.padding(start = 10.dp).width(28.dp).height(170.dp)) {
            for (i in 0..lines) {
                Text(
                    kg(top - i * step),
                    Modifier.align(Alignment.TopEnd).offset(y = 170.dp * i / lines - 8.dp),
                    style = MaterialTheme.typography.labelSmall.tabular,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun WeightDialog(current: Double?, onDismiss: () -> Unit, onSave: (Double) -> Unit) {
    var text by rememberSaveable { mutableStateOf(current?.let(::kg).orEmpty()) }
    val value = text.toDoubleOrNull()?.takeIf { it in 20.0..400.0 }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.weight_log)) },
        text = { NumberBox(stringResource(R.string.plan_weight), text, error = text.isNotEmpty() && value == null) { text = it } },
        confirmButton = { TextButton(onClick = { value?.let(onSave) }, enabled = value != null) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@ThemePreviews
@Composable
private fun WeightPreview() = TapasTheme {
    val data = sampleFoodData()
    val noise = listOf(0.3, -0.2, 0.25, -0.35, 0.1, 0.4, -0.3)
    WeightScreen(
        data.copy(
            profile = FoodProfile(Goal.LOSE, goalKg = 68.0),
            weights = (0..56 step 2).map { WeightEntry(data.today.minusDays(56L - it), 74.6 - it * 0.046 + noise[it / 2 % 7]) },
        ),
        {}, {}, {}, {},
    )
}
