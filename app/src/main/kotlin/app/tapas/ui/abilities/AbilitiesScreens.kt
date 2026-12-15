package app.tapas.ui.abilities

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.tapas.R
import app.tapas.domain.abilities.Ability
import app.tapas.domain.abilities.Gain
import app.tapas.domain.abilities.MindArea
import app.tapas.domain.abilities.Standing
import app.tapas.domain.abilities.Trend
import app.tapas.domain.train.Muscle
import app.tapas.ui.Dates
import app.tapas.ui.components.Bead
import app.tapas.ui.components.BeadLook
import app.tapas.ui.components.TapasIcons
import app.tapas.ui.components.ThemePreviews
import app.tapas.ui.tapasViewModel
import app.tapas.ui.theme.TapasTheme
import app.tapas.ui.theme.tabular
import app.tapas.ui.train.CardColumn
import app.tapas.ui.train.muscleName
import java.time.LocalDate

/** Shared with Today, whose level chip reads the same state. */
@Composable
fun abilitiesVm(): AbilitiesViewModel {
    val names = stringResource(R.string.food_xp_diary) to stringResource(R.string.food_xp_protein)
    return tapasViewModel(key = "abilities") { AbilitiesViewModel(it.habits, it.train, it.settings, it.food, it.dayTicker.today, names) }
}

// --- Shared pieces --------------------------------------------------------------------------

/** Progress to the next level as ten beads that dye in, the last one partly. */
@Composable
fun XpStrand(fraction: Float, beadSize: Dp = 16.dp, modifier: Modifier = Modifier) {
    val filled = fraction.coerceIn(0f, 1f) * 10
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(10) { i ->
            val look = when {
                i < filled.toInt() -> BeadLook.Level(4)
                i < filled -> BeadLook.Dyed(filled - i)
                else -> BeadLook.Future
            }
            Bead(look, size = beadSize)
        }
    }
}

@Composable
private fun TopBar(onBack: () -> Unit) {
    @OptIn(ExperimentalMaterial3Api::class)
    TopAppBar(
        title = {},
        navigationIcon = { IconButton(onClick = onBack) { Icon(TapasIcons.Back, contentDescription = stringResource(R.string.back)) } },
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
    )
}

@Composable
private fun LevelUpBanner(levelUps: Map<Ability, Int>, gains: List<Gain>, today: LocalDate) {
    val colors = TapasTheme.colors
    levelUps.forEach { (ability, level) ->
        val source = gains.filter { it.ability == ability && it.date == today }.maxByOrNull { it.xp }?.source
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(colors.heat[4])
                .padding(14.dp)
                .semantics(mergeDescendants = true) {},
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(colors.guru), contentAlignment = Alignment.Center) {
                Text(level.toString(), style = MaterialTheme.typography.titleLarge, color = colors.onGuru)
            }
            Column {
                Text(stringResource(R.string.abilities_level_up, abilityName(ability), level), style = MaterialTheme.typography.titleMedium, color = colors.sheet)
                source?.let { Text(stringResource(R.string.abilities_level_up_from, it), style = MaterialTheme.typography.bodySmall, color = colors.sheet.copy(alpha = 0.8f)) }
            }
        }
    }
}

@Composable
private fun GainList(gains: List<Gain>, today: LocalDate, showAbility: Boolean) {
    val scheme = MaterialTheme.colorScheme
    if (gains.isEmpty()) {
        Text(stringResource(R.string.abilities_no_gains), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        return
    }
    gains.forEach { g ->
        val day = when (g.date) {
            today -> stringResource(R.string.today_word)
            today.minusDays(1) -> stringResource(R.string.yesterday_word)
            else -> Dates.short(g.date)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val what = if (showAbility) "${g.source}, ${abilityName(g.ability)}" else g.source
            Text(stringResource(R.string.gain_line, what, day), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
            Text(stringResource(R.string.gain_xp, g.xp), style = MaterialTheme.typography.bodyMedium.tabular)
        }
    }
}

// --- Abilities ------------------------------------------------------------------------------

@Composable
fun AbilitiesRoute(onBack: () -> Unit, onOpen: (Ability) -> Unit, onBody: () -> Unit, onMind: () -> Unit) {
    val state by abilitiesVm().state.collectAsStateWithLifecycle()
    AbilitiesScreen(state, onBack, onOpen, onBody, onMind)
}

@Composable
fun AbilitiesScreen(state: AbilitiesUiState, onBack: () -> Unit, onOpen: (Ability) -> Unit, onBody: () -> Unit, onMind: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Scaffold(containerColor = scheme.background, topBar = { TopBar(onBack) }) { padding ->
        if (state.loading) return@Scaffold
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            LevelUpBanner(state.levelUps, state.gains, state.today)
            Column(Modifier.padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.abilities_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                Text(stringResource(R.string.abilities_intro), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            }
            val o = state.overall
            val overallText = stringResource(R.string.abilities_level_desc, stringResource(R.string.abilities_overall), o.level, (o.needed - o.into).toInt(), o.level + 1)
            Row(
                Modifier.padding(horizontal = 12.dp).clearAndSetSemantics { contentDescription = overallText },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Text(o.level.toString(), style = MaterialTheme.typography.displayMedium)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(stringResource(R.string.abilities_overall), style = MaterialTheme.typography.labelLarge)
                        Text(stringResource(R.string.abilities_to_next, (o.needed - o.into).toInt(), o.level + 1), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                    }
                    XpStrand(o.fraction, 18.dp)
                }
            }
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(TapasTheme.colors.sheet).padding(vertical = 6.dp)) {
                Ability.entries.forEachIndexed { i, a ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 20.dp), color = TapasTheme.colors.hairline)
                    AbilityRow(a, state.standings.getValue(a), state, onOpen)
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onBody, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text(stringResource(R.string.abilities_body)) }
                OutlinedButton(onClick = onMind, modifier = Modifier.weight(1f).heightIn(min = 52.dp)) { Text(stringResource(R.string.abilities_mind)) }
            }
            CardColumn {
                Text(stringResource(R.string.abilities_recent), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                GainList(state.recent(), state.today, showAbility = true)
            }
        }
    }
}

@Composable
private fun AbilityRow(a: Ability, s: Standing, state: AbilitiesUiState, onOpen: (Ability) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val name = abilityName(a)
    val left = (s.needed - s.into).toInt()
    val sources = state.sources[a].orEmpty().map { it.name } + when {
        a in state.trained -> listOf(stringResource(R.string.ability_workouts))
        a == Ability.VITALITY && state.fed -> listOf(stringResource(R.string.food_xp_diary))
        else -> emptyList()
    }
    val label = stringResource(R.string.abilities_level_desc, name, s.level, left, s.level + 1)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 72.dp)
            .clickable { onOpen(a) }
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .semantics(mergeDescendants = true) { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(name, style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.abilities_to_next, left, s.level + 1), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
            }
            XpStrand(s.fraction)
            Text(
                when {
                    sources.isNotEmpty() -> stringResource(R.string.abilities_from, sources.joinToString(", "))
                    a == Ability.STRENGTH -> stringResource(R.string.abilities_none_sources)
                    else -> stringResource(R.string.abilities_none_tag, name)
                },
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
            )
        }
        Text(s.level.toString(), Modifier.width(44.dp), style = MaterialTheme.typography.headlineMedium, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

// --- One ability ----------------------------------------------------------------------------

@Composable
fun AbilityDetailRoute(ability: Ability, onBack: () -> Unit) {
    val state by abilitiesVm().state.collectAsStateWithLifecycle()
    AbilityDetailScreen(ability, state, onBack)
}

@Composable
fun AbilityDetailScreen(ability: Ability, state: AbilitiesUiState, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Scaffold(containerColor = scheme.background, topBar = { TopBar(onBack) }) { padding ->
        if (state.loading) return@Scaffold
        val s = state.standings.getValue(ability)
        val name = abilityName(ability)
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            LevelUpBanner(state.levelUps.filterKeys { it == ability }, state.gains, state.today)
            Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(name, Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                    Text(stringResource(R.string.ability_progress, s.into.toInt(), s.needed.toInt(), s.level + 1), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                }
                Text(s.level.toString(), style = MaterialTheme.typography.displayMedium)
            }
            XpStrand(s.fraction, 22.dp, Modifier.padding(horizontal = 12.dp))
            CardColumn {
                Text(stringResource(R.string.ability_sources, name), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                val sources = state.sources[ability].orEmpty()
                if (sources.isEmpty() && ability !in state.trained && ability != Ability.VITALITY) {
                    Text(if (ability == Ability.STRENGTH) stringResource(R.string.abilities_none_sources) else stringResource(R.string.abilities_none_tag, name), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
                sources.forEach { src ->
                    val rule = if (src.sharedWith.isEmpty()) stringResource(R.string.ability_rule_habit, src.perDay)
                    else stringResource(R.string.ability_rule_habit_shared, src.perDay, src.sharedWith.map { abilityName(it) }.joinToString(", "))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(src.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(rule, Modifier.weight(1.2f), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
                if (ability == Ability.VITALITY) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.food_xp_diary), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(R.string.food_xp_rule), Modifier.weight(1.2f), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
                if (ability == Ability.STRENGTH) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(stringResource(R.string.ability_workouts), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(stringResource(R.string.ability_rule_workout), Modifier.weight(1.2f), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                    }
                }
                Text(stringResource(R.string.ability_rules_note), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            }
            CardColumn {
                Text(stringResource(R.string.abilities_recent), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)
                GainList(state.recent(ability), state.today, showAbility = false)
            }
        }
    }
}

// --- Body -----------------------------------------------------------------------------------

private data class BodyCallout(val muscle: Muscle, val slug: String, val left: Boolean, val top: Float, val half: Boolean? = left)

private val FrontCallouts = listOf(
    BodyCallout(Muscle.CHEST, "chest", false, 64f),
    BodyCallout(Muscle.SHOULDERS, "deltoids", true, 50f),
    BodyCallout(Muscle.BICEPS, "biceps", true, 116f),
    BodyCallout(Muscle.ABS, "abs", false, 146f, half = null),
    BodyCallout(Muscle.FOREARMS, "forearm", true, 184f),
    BodyCallout(Muscle.QUADS, "quadriceps", false, 230f),
    BodyCallout(Muscle.SHINS, "tibialis", true, 284f),
)
private val BackCallouts = listOf(
    BodyCallout(Muscle.TRAPS, "trapezius", true, 36f, half = null),
    BodyCallout(Muscle.UPPER_BACK, "upper-back", false, 62f),
    BodyCallout(Muscle.TRICEPS, "triceps", true, 110f),
    BodyCallout(Muscle.LOWER_BACK, "lower-back", false, 144f, half = null),
    BodyCallout(Muscle.FOREARMS, "forearm", false, 210f),
    BodyCallout(Muscle.HAMSTRINGS, "hamstring", true, 232f),
    BodyCallout(Muscle.CALVES, "calves", false, 290f),
)

@Composable
fun BodyRoute(onBack: () -> Unit) {
    val state by abilitiesVm().state.collectAsStateWithLifecycle()
    BodyScreen(state, onBack)
}

@Composable
fun BodyScreen(state: AbilitiesUiState, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val colors = TapasTheme.colors
    var front by rememberSaveable { mutableStateOf(true) }
    val art = rememberBodyArt()
    Scaffold(containerColor = scheme.background, topBar = { TopBar(onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.body_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                Text(stringResource(R.string.body_subtitle), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            }
            Row(Modifier.padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = front, onClick = { front = true }, label = { Text(stringResource(R.string.body_front)) }, modifier = Modifier.heightIn(min = 48.dp))
                FilterChip(selected = !front, onClick = { front = false }, label = { Text(stringResource(R.string.body_back)) }, modifier = Modifier.heightIn(min = 48.dp))
            }
            val view = art?.let { if (front) it.first else it.second }
            val callouts = (if (front) FrontCallouts else BackCallouts).mapNotNull { c ->
                val status = state.body[c.muscle] ?: return@mapNotNull null
                // The trapezius is one long shape down the spine; point at its upper part.
                val anchor = (if (c.slug == "trapezius") view?.upperOf(c.slug) else view?.centreOf(c.slug, c.half)) ?: Offset.Zero
                val warn = status.trend == Trend.UNTRAINED || status.trend == Trend.FALLING_BEHIND
                Callout(
                    title = muscleName(c.muscle),
                    lines = listOf(
                        (if (status.sets > 0) stringResource(R.string.body_sets, kotlin.math.round(status.sets).toInt().toString()) else stringResource(R.string.body_no_sets)) to null,
                        trendName(status.trend) to (if (warn) scheme.error else colors.heat[3]),
                    ),
                    left = c.left,
                    top = c.top,
                    anchor = anchor,
                )
            }
            val heat = colors.heat
            val description = callouts.joinToString(". ") { c -> "${c.title}, ${c.lines.joinToString(", ") { it.first }}" }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(colors.sheet)) {
                MapCanvas(
                    view = view,
                    designWidth = 366f,
                    designHeight = 420f,
                    frame = { v -> val s = 392f / v.bounds.height; Triple((366f - v.bounds.width * s) / 2, 14f, s) },
                    fill = { part -> muscleOf(part.key)?.let { m -> state.body[m]?.trend?.takeIf { it != Trend.UNTRAINED }?.let { heat[it.ordinal] } } },
                    lineColor = null,
                    callouts = callouts,
                    description = description,
                    labelWidth = 80f,
                )
            }
            Legend()
            val behind = state.body.filter { (_, s) -> s.trend == Trend.FALLING_BEHIND || s.trend == Trend.UNTRAINED }.keys
                .filter { m -> (if (front) FrontCallouts else BackCallouts).any { it.muscle == m } }
            val any = state.body.values.any { it.sets > 0 }
            Text(
                when {
                    !any -> stringResource(R.string.body_empty)
                    behind.isEmpty() -> stringResource(R.string.body_advice_good)
                    else -> stringResource(R.string.body_advice_behind, behind.map { muscleName(it) }.joinToString(", "))
                },
                Modifier.padding(horizontal = 12.dp),
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(stringResource(R.string.body_credit), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Legend() {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.padding(horizontal = 12.dp).clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(stringResource(R.string.body_untrained_legend), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
        (0..4).forEach { Bead(BeadLook.Level(it), size = 14.dp) }
        Text(stringResource(R.string.body_growing_legend), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
    }
}

// --- Mind -----------------------------------------------------------------------------------

private data class MindCallout(val area: MindArea, val x: Float, val top: Float, val anchor: Offset)

private val MindCallouts = listOf(
    MindCallout(MindArea.FOCUS_CALM, 14f, 10f, Offset(220f, 250f)),
    MindCallout(MindArea.MOVEMENT, 226f, 8f, Offset(690f, 190f)),
    MindCallout(MindArea.MEMORY, 14f, 252f, Offset(560f, 470f)),
    MindCallout(MindArea.BALANCE, 226f, 252f, Offset(720f, 600f)),
)

private val LobeArea = mapOf("frontal" to MindArea.FOCUS_CALM, "parietal" to MindArea.MOVEMENT, "temporal" to MindArea.MEMORY, "cerebellum" to MindArea.BALANCE)

@Composable
fun MindRoute(onBack: () -> Unit) {
    val state by abilitiesVm().state.collectAsStateWithLifecycle()
    MindScreen(state, onBack)
}

@Composable
fun MindScreen(state: AbilitiesUiState, onBack: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val colors = TapasTheme.colors
    val art = rememberBrainArt()
    Scaffold(containerColor = scheme.background, topBar = { TopBar(onBack) }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.padding(horizontal = 12.dp)) {
                Text(stringResource(R.string.mind_title), Modifier.semantics { heading() }, style = MaterialTheme.typography.displaySmall)
                Text(stringResource(R.string.mind_subtitle), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            }
            val heat = colors.heat
            val callouts = MindCallouts.map { c ->
                val status = state.mind[c.area]
                val warn = status == null || status.trend == Trend.UNTRAINED || status.trend == Trend.FALLING_BEHIND
                Callout(
                    title = areaName(c.area),
                    lines = listOf(trendName(status?.trend ?: Trend.UNTRAINED) to (if (warn) scheme.error else colors.heat[3])),
                    left = c.x < 100f,
                    top = c.top,
                    anchor = c.anchor,
                    x = c.x,
                )
            }
            Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(colors.sheet)) {
                MapCanvas(
                    view = art,
                    designWidth = 366f,
                    designHeight = 310f,
                    frame = { Triple(30f, 62f, 0.30f) },
                    fill = { part -> LobeArea[part.key]?.let { a -> state.mind[a]?.trend?.takeIf { it != Trend.UNTRAINED }?.let { heat[it.ordinal] } } },
                    lineColor = Color.White,
                    callouts = callouts,
                    description = callouts.joinToString(". ") { "${it.title}, ${it.lines.first().first}" },
                    labelWidth = 130f,
                )
            }
            Legend()
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(colors.sheet).padding(vertical = 6.dp)) {
                MindArea.entries.forEachIndexed { i, area ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 20.dp), color = colors.hairline)
                    val status = state.mind[area]
                    val trend = status?.trend ?: Trend.UNTRAINED
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 20.dp, vertical = 8.dp).semantics(mergeDescendants = true) {},
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        Bead(BeadLook.Level(trend.ordinal), size = 18.dp)
                        Column(Modifier.weight(1f)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(areaName(area), style = MaterialTheme.typography.titleSmall)
                                val warn = trend == Trend.UNTRAINED || trend == Trend.FALLING_BEHIND
                                Text(trendName(trend), style = MaterialTheme.typography.labelMedium, color = if (warn) scheme.error else scheme.onSurfaceVariant)
                            }
                            val sources = status?.sources.orEmpty()
                            Text(
                                if (sources.isEmpty()) stringResource(R.string.mind_no_sources, area.from.map { abilityName(it) }.joinToString(" or ").lowercase())
                                else sources.take(3).joinToString(", "),
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            Text(stringResource(R.string.mind_note), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            Text(stringResource(R.string.mind_credit), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

@ThemePreviews
@Composable
private fun AbilitiesPreview() = TapasTheme {
    val today = LocalDate.of(2026, 12, 14)
    val gains = (0 until 40).flatMap { d ->
        listOf(Gain(today.minusDays(d.toLong()), Ability.CALM, 14, "Meditate"), Gain(today.minusDays(d.toLong()), Ability.STRENGTH, 30, "Pull A", true))
    }
    AbilitiesScreen(
        AbilitiesUiState(
            loading = false,
            today = today,
            overall = app.tapas.domain.abilities.Abilities.overall(gains),
            standings = app.tapas.domain.abilities.Abilities.standings(gains),
            gains = gains,
            trained = setOf(Ability.STRENGTH),
        ),
        {}, {}, {}, {},
    )
}
