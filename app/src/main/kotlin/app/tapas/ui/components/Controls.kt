package app.tapas.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular

/**
 * The yes/no control: an empty bead that fills with indigo and draws a check when kept.
 * A real checkbox to TalkBack; 48dp touch target.
 */
@Composable
fun CompletionBead(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val colors = TapasTheme.colors
    val haptics = LocalHapticFeedback.current
    val fill by animateFloatAsState(if (checked) 1f else 0f, spring(Spring.DampingRatioMediumBouncy, Spring.StiffnessMediumLow), label = "fill")
    val tick by animateFloatAsState(if (checked) 1f else 0f, tween(if (checked) 260 else 120, delayMillis = if (checked) 90 else 0), label = "tick")
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val primary = MaterialTheme.colorScheme.primary
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox) {
                haptics.performHapticFeedback(if (it) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
                onCheckedChange(it)
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(44.dp)) {
            val r = size.minDimension / 2
            drawCircle(colors.beadOutline, r - 1.dp.toPx(), style = Stroke(2.dp.toPx()))
            if (fill > 0f) drawCircle(primary, r * fill.coerceAtMost(1.05f).coerceAtMost(1f))
            if (tick > 0f) {
                val s = size.minDimension / 24f
                val check = Path().apply { moveTo(7f * s, 12.5f * s); lineTo(10.5f * s, 16f * s); lineTo(17f * s, 8.5f * s) }
                val measure = PathMeasure().apply { setPath(check, false) }
                val partial = Path()
                measure.getSegment(0f, measure.length * tick, partial, true)
                drawPath(partial, onPrimary, style = Stroke(2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}

/**
 * The count/duration leading bead: a ring that fills clockwise toward the target, with the
 * current value inside. At 100% it becomes a solid kept bead.
 */
@Composable
fun ProgressBead(
    fraction: Float,
    valueText: String,
    modifier: Modifier = Modifier,
    running: Boolean = false,
) {
    val colors = TapasTheme.colors
    val scheme = MaterialTheme.colorScheme
    val sweep by animateFloatAsState(fraction.coerceIn(0f, 1f), spring(stiffness = Spring.StiffnessLow), label = "sweep")
    val done = fraction >= 1f
    Box(modifier.size(48.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(44.dp)) {
            val stroke = 3.dp.toPx()
            val r = size.minDimension / 2
            if (done) {
                drawCircle(scheme.primary, r)
            } else {
                drawCircle(if (running) colors.guru else colors.beadTrack, r)
                drawArc(
                    color = if (running) colors.onGuru else scheme.primary,
                    startAngle = -90f,
                    sweepAngle = 360f * sweep,
                    useCenter = false,
                    topLeft = Offset(stroke / 2, stroke / 2),
                    size = Size(size.width - stroke, size.height - stroke),
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        if (done) {
            Icon(TapasIcons.Check, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(20.dp))
        } else {
            // Capped so the number never overflows the 44dp bead; the full value is
            // always repeated in the row's status line, which scales freely.
            val capped = with(LocalDensity.current) { (if (valueText.length > 2) 12.dp else 15.dp).toSp() }
            Text(
                valueText,
                style = MaterialTheme.typography.labelLarge.tabular.copy(fontSize = capped, lineHeight = capped),
                color = if (running) colors.onGuru else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

/** − / + pill for count habits. Each half is a 48dp target with its own TalkBack label. */
@Composable
fun Stepper(
    onDecrement: () -> Unit,
    onIncrement: () -> Unit,
    decrementLabel: String,
    incrementLabel: String,
    modifier: Modifier = Modifier,
    decrementEnabled: Boolean = true,
) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier
            .clip(CircleShape)
            .background(TapasTheme.colors.ground),
    ) {
        IconButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); onDecrement() }, enabled = decrementEnabled, modifier = Modifier.size(48.dp)) {
            Icon(TapasIcons.Minus, contentDescription = decrementLabel, modifier = Modifier.size(20.dp))
        }
        IconButton(onClick = { haptics.performHapticFeedback(HapticFeedbackType.SegmentTick); onIncrement() }, modifier = Modifier.size(48.dp)) {
            Icon(TapasIcons.Plus, contentDescription = incrementLabel, modifier = Modifier.size(20.dp))
        }
    }
}

/** The ink pill used for timer actions (Start / Pause / Resume). */
@Composable
fun InkPillButton(
    text: String,
    icon: ImageVector?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stateLabel: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Button(
        onClick = onClick,
        modifier = modifier
            .heightIn(min = 48.dp)
            .then(if (stateLabel != null) Modifier.semantics { stateDescription = stateLabel } else Modifier),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(containerColor = scheme.onBackground, contentColor = scheme.background),
        contentPadding = PaddingValues(horizontal = 18.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Box(Modifier.padding(start = 6.dp))
        }
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

@ThemePreviews
@Composable
private fun ControlsPreview() = TapasTheme {
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CompletionBead(checked = true, onCheckedChange = {}, label = "Meditate")
        CompletionBead(checked = false, onCheckedChange = {}, label = "Stretch")
        ProgressBead(0.62f, "5")
        ProgressBead(0.63f, "38", running = true)
        ProgressBead(1f, "8")
    }
}

@ThemePreviews
@Composable
private fun ButtonsPreview() = TapasTheme {
    Row(Modifier.padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Stepper({}, {}, "Remove a glass", "Add a glass")
        InkPillButton("Pause", TapasIcons.Pause, {})
    }
}
