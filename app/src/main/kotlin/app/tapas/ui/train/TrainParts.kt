package app.tapas.ui.train

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tapas.R
import app.tapas.domain.train.Equipment
import app.tapas.domain.train.Exercise
import app.tapas.domain.train.Load
import app.tapas.domain.train.Muscle
import app.tapas.domain.train.PlanDay
import app.tapas.domain.train.PlanState
import app.tapas.domain.train.RoutineItem
import app.tapas.ui.components.Bead
import app.tapas.ui.components.BeadLook
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

// --- Labels -------------------------------------------------------------------------------

@Composable
fun equipmentName(e: Equipment): String = stringResource(
    when (e) {
        Equipment.BODYWEIGHT -> R.string.equipment_BODYWEIGHT
        Equipment.PULLUP_BAR -> R.string.equipment_PULLUP_BAR
        Equipment.DUMBBELL -> R.string.equipment_DUMBBELL
        Equipment.BARBELL -> R.string.equipment_BARBELL
        Equipment.MACHINE -> R.string.equipment_MACHINE
    },
)

// Spelled out rather than looked up by name, so release resource shrinking keeps every string.
@Composable
fun muscleName(m: Muscle): String = stringResource(
    when (m) {
        Muscle.CHEST -> R.string.muscle_CHEST
        Muscle.SHOULDERS -> R.string.muscle_SHOULDERS
        Muscle.BICEPS -> R.string.muscle_BICEPS
        Muscle.TRICEPS -> R.string.muscle_TRICEPS
        Muscle.FOREARMS -> R.string.muscle_FOREARMS
        Muscle.ABS -> R.string.muscle_ABS
        Muscle.OBLIQUES -> R.string.muscle_OBLIQUES
        Muscle.QUADS -> R.string.muscle_QUADS
        Muscle.ADDUCTORS -> R.string.muscle_ADDUCTORS
        Muscle.SHINS -> R.string.muscle_SHINS
        Muscle.CALVES -> R.string.muscle_CALVES
        Muscle.TRAPS -> R.string.muscle_TRAPS
        Muscle.UPPER_BACK -> R.string.muscle_UPPER_BACK
        Muscle.LOWER_BACK -> R.string.muscle_LOWER_BACK
        Muscle.GLUTES -> R.string.muscle_GLUTES
        Muscle.HAMSTRINGS -> R.string.muscle_HAMSTRINGS
    },
)

@Composable
fun muscleList(exercise: Exercise): String = exercise.primary.plus(exercise.secondary).map { muscleName(it) }.joinToString(", ")

/** 17.5 → "17.5", 20.0 → "20". */
fun kg(value: Double): String {
    val r = (value * 100).roundToInt() / 100.0
    return if (r % 1.0 == 0.0) r.toInt().toString() else r.toString().trimEnd('0').trimEnd('.')
}

/** A short weight label for a set's load: "17.5 kg", "+5 kg", "bodyweight". */
@Composable
fun loadLabel(load: Load, weightKg: Double, perHand: Boolean): String = when (load) {
    Load.WEIGHT -> stringResource(if (perHand) R.string.kg_each else R.string.kg, kg(weightKg))
    Load.BODYWEIGHT -> stringResource(R.string.workout_load_bodyweight)
    Load.ADDED -> stringResource(R.string.kg_added, kg(weightKg))
    Load.ASSISTED -> stringResource(R.string.kg_assisted, kg(weightKg))
}

/** "4 × 8, 17.5 kg each" for a routine line. */
@Composable
fun planLabel(item: RoutineItem, exercise: Exercise?): String {
    val volume = when {
        item.seconds != null -> stringResource(R.string.sets_seconds, item.sets, item.seconds)
        item.reps != null -> stringResource(R.string.sets_reps, item.sets, item.reps)
        else -> stringResource(R.string.sets_max, item.sets)
    }
    return if (item.load == Load.BODYWEIGHT) volume else "$volume, ${loadLabel(item.load, item.weightKg, exercise?.perHand == true)}"
}

// --- Number field ---------------------------------------------------------------------------

/**
 * A compact numeric cell for the sets table. Edits are kept as text while focused, so typing
 * "17." isn't fought by reformatting, and reported as parsed numbers.
 */
@Composable
fun NumberCell(
    value: String,
    onValue: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    decimal: Boolean = false,
    done: Boolean = false,
) {
    var text by remember(value) { mutableStateOf(value) }
    var focused by remember { mutableStateOf(false) }
    val colors = TapasTheme.colors
    val scheme = MaterialTheme.colorScheme
    BasicTextField(
        value = text,
        onValueChange = { new ->
            val clean = new.filter { it.isDigit() || (decimal && (it == '.' || it == ',')) }.replace(',', '.').take(6)
            text = clean
            onValue(clean)
        },
        singleLine = true,
        textStyle = MaterialTheme.typography.titleMedium.tabular.copy(color = scheme.onSurface, textAlign = TextAlign.Center),
        keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
        cursorBrush = SolidColor(scheme.primary),
        modifier = modifier
            .heightIn(min = 44.dp)
            .onFocusChanged { focused = it.isFocused }
            .semantics { contentDescription = label },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(44.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (done) colors.sheet.copy(alpha = 0f) else colors.ground)
                    .then(if (focused) Modifier.border(2.dp, scheme.primary, RoundedCornerShape(10.dp)) else Modifier),
                contentAlignment = Alignment.Center,
            ) {
                if (text.isEmpty()) Text("–", style = MaterialTheme.typography.titleMedium, color = scheme.onSurfaceVariant)
                inner()
            }
        },
    )
}

// --- Week strip -----------------------------------------------------------------------------

@Composable
fun WeekStrip(days: List<PlanDay>, routines: List<app.tapas.domain.train.Routine>, modifier: Modifier = Modifier) {
    val locale = Locale.getDefault()
    val scheme = MaterialTheme.colorScheme
    val colors = TapasTheme.colors
    val states = mapOf(
        PlanState.DONE to stringResource(R.string.train_state_done),
        PlanState.MISSED to stringResource(R.string.train_state_missed),
        PlanState.TODAY to stringResource(R.string.train_state_today),
        PlanState.PLANNED to stringResource(R.string.train_state_planned),
        PlanState.REST to stringResource(R.string.train_state_rest),
    )
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        days.forEach { day ->
            val name = day.date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
            val what = listOfNotNull(day.workout?.name ?: day.routine?.name, states.getValue(day.state)).joinToString(", ")
            val label = stringResource(R.string.train_day_label, name, what)
            Column(
                Modifier.weight(1f).clearAndSetSemantics { contentDescription = label },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(day.date.dayOfWeek.getDisplayName(TextStyle.NARROW, locale), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                val letter = routineLetter(day.routine, routines) ?: day.workout?.name?.let(::initials) ?: "–"
                val (bg, fg, border) = when (day.state) {
                    PlanState.DONE -> Triple(colors.heat[4], scheme.surface, null)
                    PlanState.TODAY -> Triple(colors.guru, colors.onGuru, null)
                    PlanState.MISSED -> Triple(scheme.surface.copy(alpha = 0f), scheme.onSurfaceVariant, colors.heat[2])
                    PlanState.PLANNED -> Triple(colors.beadTrack, scheme.onSurface, null)
                    PlanState.REST -> Triple(colors.beadTrack.copy(alpha = 0.5f), scheme.onSurfaceVariant, null)
                }
                Box(
                    Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(bg)
                        .then(if (border != null) Modifier.border(2.dp, border, CircleShape) else Modifier),
                    contentAlignment = Alignment.Center,
                ) { Text(letter, style = MaterialTheme.typography.labelLarge, color = fg) }
            }
        }
    }
}

/** Routines are lettered A, B, C… in their list order, like a training plan. */
fun routineLetter(routine: app.tapas.domain.train.Routine?, routines: List<app.tapas.domain.train.Routine>): String? {
    val i = routines.indexOfFirst { it.id == routine?.id }
    return if (i < 0) null else ('A' + i % 26).toString()
}

/** "Push A" → "PA", "Legs" → "L". */
fun initials(name: String): String = name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }

// --- Bars and beads ----------------------------------------------------------------------------

@Composable
fun MuscleBars(sets: Map<Muscle, Double>, modifier: Modifier = Modifier) {
    val colors = TapasTheme.colors
    val scheme = MaterialTheme.colorScheme
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        sets.entries.sortedByDescending { it.value }.take(8).forEach { (muscle, n) ->
            val name = muscleName(muscle)
            val count = kg(n)
            Row(
                Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = "$name, $count" },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(name, Modifier.width(92.dp), style = MaterialTheme.typography.bodyMedium)
                Box(Modifier.weight(1f).height(8.dp).clip(CircleShape).background(colors.beadTrack)) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth((n / 20.0).toFloat().coerceIn(0.02f, 1f))
                            .clip(CircleShape)
                            .background(if (n < 10) colors.heat[2] else colors.heat[4]),
                    )
                }
                Text(count, Modifier.width(32.dp), style = MaterialTheme.typography.labelLarge.tabular, color = scheme.onSurface, textAlign = TextAlign.End)
            }
        }
    }
}

/** A path drawn as beads: met steps dyed, the current one half dyed, later ones dashed. */
@Composable
fun SkillBeads(steps: Int, reached: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(steps) { i ->
            val look = when {
                i < reached -> BeadLook.Level(4)
                i == reached -> BeadLook.Dyed(0.5f)
                else -> BeadLook.Future
            }
            Bead(look, size = 16.dp, isToday = i == reached)
        }
    }
}

/** The card surface used across Train. */
fun Modifier.trainCard(): Modifier = this
    .fillMaxWidth()
    .clip(RoundedCornerShape(28.dp))

@Composable
fun CardColumn(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .trainCard()
            .background(TapasTheme.colors.sheet)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) { content() }
}
