package app.tapas.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.updateAll
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.unit.ColorProvider
import app.tapas.domain.HeatDay
import app.tapas.domain.HeatKind
import kotlinx.coroutines.flow.first
import app.tapas.ui.components.heatLevel
import app.tapas.domain.GoalType

/**
 * Widget colours: the Mala palette as day/night pairs, so widgets follow the system theme the
 * way the app does. (Widgets can't use the app's bundled fonts; they use the system faces.)
 */
object WidgetColors {
    private fun pair(day: Long, night: Long): ColorProvider = ColorProvider(Color(day), Color(night))

    val sheet = pair(0xFFFFFFFF, 0xFF171D33)
    val ink = pair(0xFF1C2541, 0xFFE6E9F2)
    val muted = pair(0xFF55607A, 0xFFA3ABC2)
    val hairline = pair(0xFFE3E6EE, 0xFF262E4A)
    val primary = pair(0xFF1C2A5C, 0xFFC3D0F5)
    val onPrimary = pair(0xFFFFFFFF, 0xFF0F1426)
    val track = pair(0xFFDDE1EA, 0xFF232B47)
    val outline = pair(0xFF6F80AD, 0xFF7884A6)
    val guru = pair(0xFFE0A21B, 0xFFF0B83A)
    val onGuru = pair(0xFF1C2541, 0xFF1C1400)
    val rest = pair(0xFFA86F00, 0xFFF0B83A)
    val heat = listOf(
        pair(0xFFDDE1EA, 0xFF232B47),
        pair(0xFFA9B4CF, 0xFF34426E),
        pair(0xFF6F80AD, 0xFF5165A0),
        pair(0xFF3D4F85, 0xFF7E93CF),
        pair(0xFF1C2A5C, 0xFFC3D0F5),
    )
}

/** What a widget bead shows: the app's bead vocabulary, reduced to what boxes can draw. */
sealed interface BeadKind {
    data object None : BeadKind
    data object Dot : BeadKind
    data class Level(val level: Int) : BeadKind
    data class Ring(val rest: Boolean) : BeadKind
}

fun HeatDay?.toBeadKind(): BeadKind = when (this?.kind) {
    null -> BeadKind.None
    HeatKind.Outside -> BeadKind.Dot
    HeatKind.Future -> BeadKind.Ring(rest = false)
    HeatKind.Rest -> BeadKind.Ring(rest = true)
    HeatKind.Scored -> BeadKind.Level(heatLevel(fraction))
}

/**
 * One bead built from rounded boxes (no bitmaps, so it costs nothing against the widget
 * memory limit). A ring is a filled circle with a smaller sheet-coloured circle inside.
 */
@Composable
fun WidgetBead(kind: BeadKind, size: Dp, modifier: GlanceModifier = GlanceModifier) {
    // Outer spacing goes on a wrapper: in Glance, padding sits inside a box, so applying it to the
    // bead itself would shrink and off-centre it.
    Box(modifier) { Bead(kind, size) }
}

@Composable
private fun Bead(kind: BeadKind, size: Dp) {
    val round = GlanceModifier.size(size).cornerRadius(size / 2)
    when (kind) {
        BeadKind.None -> Box(GlanceModifier.size(size)) {}
        is BeadKind.Level -> Box(round.background(WidgetColors.heat[kind.level.coerceIn(0, 4)])) {}
        BeadKind.Dot -> Box(GlanceModifier.size(size), contentAlignment = Alignment.Center) {
            Box(GlanceModifier.size(size * 0.3f).cornerRadius(size * 0.15f).background(WidgetColors.heat[0])) {}
        }
        is BeadKind.Ring -> {
            val color = if (kind.rest) WidgetColors.rest else WidgetColors.outline
            val stroke = (size * 0.16f).coerceAtLeast(1.5.dp)
            Box(round.background(color), contentAlignment = Alignment.Center) {
                Box(GlanceModifier.size(size - stroke * 2).cornerRadius((size - stroke * 2) / 2).background(WidgetColors.sheet)) {}
            }
        }
    }
}

// --- Actions -------------------------------------------------------------------------------

val HabitIdKey = ActionParameters.Key<Long>("habitId")
val CheckedKey = ActionParameters.Key<Boolean>("checked")

/** Refreshes every Tapas widget. Cheap when none are placed. */
object TapasWidgets {
    suspend fun updateAll(context: Context) {
        TodayWidget().updateAll(context)
        HeatmapWidget().updateAll(context)
    }
}

/** Ticks or unticks a yes/no habit for today. */
class ToggleHabitAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val c = context.tapas
        val id = parameters[HabitIdKey] ?: return
        val habit = c.habits.habit(id)?.takeIf { it.goalType == GoalType.YES_NO && it.archivedOn == null } ?: return
        c.habits.setValue(habit.id, c.time.today(), if (parameters[CheckedKey] == true) 1 else 0)
        TapasWidgets.updateAll(context)
    }
}

/** Adds one to a count habit for today. */
class AddOneAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val c = context.tapas
        val id = parameters[HabitIdKey] ?: return
        c.habits.adjust(id, c.time.today(), 1)
        TapasWidgets.updateAll(context)
    }
}

/** Starts this habit's timer, or pauses (and saves) it if it's the one running. */
class TimerAction : ActionCallback {
    override suspend fun onAction(context: Context, glanceId: GlanceId, parameters: ActionParameters) {
        val c = context.tapas
        val id = parameters[HabitIdKey] ?: return
        if (c.timer.running.first()?.habitId == id) c.timer.pause() else c.timer.start(id)
        TapasWidgets.updateAll(context)
    }
}

fun toggleAction(habitId: Long, checked: Boolean) =
    actionRunCallback<ToggleHabitAction>(actionParametersOf(HabitIdKey to habitId, CheckedKey to checked))

fun addOneAction(habitId: Long) = actionRunCallback<AddOneAction>(actionParametersOf(HabitIdKey to habitId))

fun timerAction(habitId: Long) = actionRunCallback<TimerAction>(actionParametersOf(HabitIdKey to habitId))

internal fun GlanceModifier.pad(h: Dp, v: Dp) = padding(horizontal = h, vertical = v)
