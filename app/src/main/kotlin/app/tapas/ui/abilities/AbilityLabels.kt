package app.tapas.ui.abilities

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.tapas.R
import app.tapas.domain.abilities.Ability
import app.tapas.domain.abilities.MindArea
import app.tapas.domain.abilities.Trend

// Spelled out rather than looked up by name, so release resource shrinking keeps every string.

@Composable
fun abilityName(a: Ability): String = stringResource(
    when (a) {
        Ability.STRENGTH -> R.string.ability_STRENGTH
        Ability.ENDURANCE -> R.string.ability_ENDURANCE
        Ability.MOBILITY -> R.string.ability_MOBILITY
        Ability.FOCUS -> R.string.ability_FOCUS
        Ability.VITALITY -> R.string.ability_VITALITY
        Ability.CALM -> R.string.ability_CALM
    },
)

@Composable
fun trendName(t: Trend): String = stringResource(
    when (t) {
        Trend.UNTRAINED -> R.string.trend_UNTRAINED
        Trend.FALLING_BEHIND -> R.string.trend_FALLING_BEHIND
        Trend.STEADY -> R.string.trend_STEADY
        Trend.GROWING -> R.string.trend_GROWING
        Trend.GROWING_MOST -> R.string.trend_GROWING_MOST
    },
)

@Composable
fun areaName(a: MindArea): String = stringResource(
    when (a) {
        MindArea.FOCUS_CALM -> R.string.mind_FOCUS_CALM
        MindArea.MOVEMENT -> R.string.mind_MOVEMENT
        MindArea.MEMORY -> R.string.mind_MEMORY
        MindArea.BALANCE -> R.string.mind_BALANCE
    },
)

/** Heat level 0–4 for a trend, so maps reuse the bead ramp. */
val Trend.level: Int get() = ordinal
