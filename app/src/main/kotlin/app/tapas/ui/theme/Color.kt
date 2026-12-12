package app.tapas.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/*
 * Tapas palette: "Mala" direction (see DESIGN.md).
 * Indigo is the ink of practice: every day kept is another dip in the dye vat.
 * Turmeric is used sparingly: the guru bead, rest days and the running timer.
 */

// Light
internal val Ground = Color(0xFFEDEFF3)
internal val Sheet = Color(0xFFFFFFFF)
internal val Ink = Color(0xFF1C2541)
internal val Muted = Color(0xFF55607A)
internal val Hairline = Color(0xFFE3E6EE)
internal val Indigo900 = Color(0xFF1C2A5C)
internal val Indigo700 = Color(0xFF3D4F85)
internal val Indigo500 = Color(0xFF6F80AD)
internal val Indigo300 = Color(0xFFA9B4CF)
internal val Indigo200 = Color(0xFFC9D0E2)
internal val Indigo100 = Color(0xFFDDE1EA)
internal val Indigo50 = Color(0xFFE4E7EE)
internal val Turmeric = Color(0xFFE0A21B)
/** Turmeric deep enough for a 3:1 graphic on the light ground (rest rings are information, not decoration). */
internal val TurmericDeep = Color(0xFFA86F00)
internal val Madder = Color(0xFFA8322D)

// Dark ("night practice")
internal val NightGround = Color(0xFF0F1426)
internal val NightSheet = Color(0xFF171D33)
internal val NightContainer = Color(0xFF232B47)
internal val NightContainerHigh = Color(0xFF2C3555)
internal val NightInk = Color(0xFFE6E9F2)
internal val NightMuted = Color(0xFFA3ABC2)
internal val NightHairline = Color(0xFF262E4A)
internal val NightIndigo100 = Color(0xFFC3D0F5)
internal val NightIndigo300 = Color(0xFF7E93CF)
internal val NightIndigo500 = Color(0xFF5165A0)
internal val NightIndigo700 = Color(0xFF34426E)
internal val NightOutline = Color(0xFF7884A6)
internal val NightTurmeric = Color(0xFFF0B83A)
internal val NightMadder = Color(0xFFF2A69F)

/**
 * Colours the Material scheme has no slot for. Read them through [TapasTheme.colors].
 *
 * @property heat the five heatmap levels, from nothing kept (0) to everything kept (4).
 *   Each level is a clear lightness step from its neighbour, so the ramp still reads
 *   in greyscale and for colour-blind users.
 */
@Immutable
data class TapasColors(
    val ground: Color,
    val sheet: Color,
    val ink: Color,
    val muted: Color,
    val hairline: Color,
    val heat: List<Color>,
    val beadTrack: Color,
    val beadOutline: Color,
    val guru: Color,
    val onGuru: Color,
    val rest: Color,
    val mark: Color,
) {
    init {
        require(heat.size == 5) { "The heat ramp needs exactly five levels" }
    }
}

internal val LightTapasColors = TapasColors(
    ground = Ground,
    sheet = Sheet,
    ink = Ink,
    muted = Muted,
    hairline = Hairline,
    heat = listOf(Indigo100, Indigo300, Indigo500, Indigo700, Indigo900),
    beadTrack = Indigo100,
    beadOutline = Indigo500,
    guru = Turmeric,
    onGuru = Ink,
    rest = TurmericDeep,
    mark = Indigo700,
)

internal val DarkTapasColors = TapasColors(
    ground = NightGround,
    sheet = NightSheet,
    ink = NightInk,
    muted = NightMuted,
    hairline = NightHairline,
    heat = listOf(NightContainer, NightIndigo700, NightIndigo500, NightIndigo300, NightIndigo100),
    beadTrack = NightContainer,
    beadOutline = NightOutline,
    guru = NightTurmeric,
    onGuru = Color(0xFF1C1400),
    rest = NightTurmeric,
    mark = NightIndigo300,
)
