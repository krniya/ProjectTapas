package app.tapas.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * WCAG 2.2 contrast checks on the palette (DESIGN.md "Accessibility rules"): 4.5:1 for text,
 * 3:1 for graphics that carry information (SC 1.4.11). Heat level 1 is deliberately soft and
 * exempt: its exact value is always available by tap, TalkBack and the month calendar.
 */
class ContrastTest {

    private fun ratio(a: Color, b: Color): Double {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05) / (lo + 0.05)
    }

    private fun assertContrast(name: String, fg: Color, bg: Color, min: Double) {
        val r = ratio(fg, bg)
        assertTrue("$name is %.2f:1, needs %.1f:1".format(r, min), r >= min)
    }

    @Test fun lightText() {
        assertContrast("ink on ground", Ink, Ground, 4.5)
        assertContrast("ink on sheet", Ink, Sheet, 4.5)
        assertContrast("muted on ground", Muted, Ground, 4.5)
        assertContrast("muted on sheet", Muted, Sheet, 4.5)
        assertContrast("white on indigo (buttons, checks)", Sheet, Indigo900, 4.5)
        assertContrast("ink on turmeric (running timer)", Ink, Turmeric, 4.5)
        assertContrast("ink on mist indicator", Ink, Indigo200, 4.5)
        assertContrast("madder error on ground", Madder, Ground, 4.5)
        assertContrast("wordmark on ground", Indigo700, Ground, 4.5)
    }

    @Test fun darkText() {
        assertContrast("ink on ground", NightInk, NightGround, 4.5)
        assertContrast("ink on sheet", NightInk, NightSheet, 4.5)
        assertContrast("muted on ground", NightMuted, NightGround, 4.5)
        assertContrast("muted on sheet", NightMuted, NightSheet, 4.5)
        assertContrast("ground on light indigo (buttons, checks)", NightGround, NightIndigo100, 4.5)
        assertContrast("dark on turmeric (running timer)", Color(0xFF1C1400), NightTurmeric, 4.5)
        assertContrast("madder error on ground", NightMadder, NightGround, 4.5)
        assertContrast("wordmark on ground", NightIndigo300, NightGround, 4.5)
    }

    @Test fun lightGraphics() {
        val c = LightTapasColors
        (2..4).forEach { assertContrast("heat level $it on ground", c.heat[it], c.ground, 3.0) }
        assertContrast("rest ring on ground", c.rest, c.ground, 3.0)
        assertContrast("rest ring on sheet", c.rest, c.sheet, 3.0)
        assertContrast("empty bead outline on sheet", c.beadOutline, c.sheet, 3.0)
        assertContrast("empty bead outline on ground", c.beadOutline, c.ground, 3.0)
        assertContrast("text field outline", Indigo500, Ground, 3.0)
    }

    @Test fun darkGraphics() {
        val c = DarkTapasColors
        (2..4).forEach { assertContrast("heat level $it on ground", c.heat[it], c.ground, 3.0) }
        assertContrast("rest ring on ground", c.rest, c.ground, 3.0)
        assertContrast("rest ring on sheet", c.rest, c.sheet, 3.0)
        assertContrast("empty bead outline on sheet", c.beadOutline, c.sheet, 3.0)
        assertContrast("empty bead outline on ground", c.beadOutline, c.ground, 3.0)
    }

    @Test fun heatLevelsStepInLightness() {
        // Neighbouring levels must differ in luminance, not just hue, so the ramp reads in greyscale.
        listOf(LightTapasColors, DarkTapasColors).forEach { c ->
            val l = c.heat.map { it.luminance() }
            val ascending = l.zipWithNext().all { (a, b) -> b > a }
            val descending = l.zipWithNext().all { (a, b) -> b < a }
            assertTrue("heat ramp must be monotonic in lightness: $l", ascending || descending)
            c.heat.zipWithNext().forEach { (a, b) -> assertTrue("neighbouring heat levels too close: $a vs $b", ratio(a, b) >= 1.3) }
        }
    }
}
