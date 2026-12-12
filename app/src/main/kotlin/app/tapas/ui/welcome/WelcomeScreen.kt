package app.tapas.ui.welcome

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.tapas.R
import app.tapas.ui.components.Bead
import app.tapas.ui.components.BeadLook
import app.tapas.ui.components.MalaStrand
import app.tapas.ui.components.TapasMark
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.theme.TapasTheme

/**
 * Shown once, on first launch. The one orchestrated moment: the strand's beads dye in one after
 * another, then the three things worth knowing. Notification permission is not asked here; it's
 * asked the first time something needs it.
 */
@Composable
fun WelcomeScreen(onBegin: () -> Unit) {
    val fill = remember { List(5) { Animatable(0f) } }
    LaunchedEffect(Unit) {
        fill.forEach { it.animateTo(1f, tween(380, easing = FastOutSlowInEasing)) }
    }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            TapasMark()
            Spacer(Modifier.height(24.dp))
            MalaStrand(fill.map { it.value }, Modifier.fillMaxWidth(0.8f).clearAndSetSemantics {}, maxBead = 34.dp)
            Text(stringResource(R.string.welcome_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.displayMedium)
            Text(stringResource(R.string.welcome_lead), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Point(BeadLook.Level(4), R.string.welcome_point_1)
            Point(BeadLook.Rest, R.string.welcome_point_2)
            Point(BeadLook.Level(2), R.string.welcome_point_3)
            Spacer(Modifier.height(8.dp))
            Button(onClick = onBegin, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.welcome_begin), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun Point(look: BeadLook, text: Int) {
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.Top) {
        Bead(look, Modifier.padding(top = 4.dp).clearAndSetSemantics {}, size = 16.dp)
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
    }
}

@ThemePreviews
@Composable
private fun WelcomePreview() = TapasTheme { WelcomeScreen {} }
