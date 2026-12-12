package app.tapas.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class HeatLevelTest {
    @Test fun nothingKeptIsLevelZero() {
        assertEquals(0, heatLevel(0f))
        assertEquals(0, heatLevel(-0.1f))
        assertEquals(0, heatLevel(Float.NaN))
    }

    @Test fun bucketBoundariesMatchSpec() {
        assertEquals(1, heatLevel(0.01f))
        assertEquals(1, heatLevel(0.25f))
        assertEquals(2, heatLevel(0.26f))
        assertEquals(2, heatLevel(0.5f))
        assertEquals(3, heatLevel(0.51f))
        assertEquals(3, heatLevel(0.99f))
        assertEquals(4, heatLevel(1f))
    }

    @Test fun overshootStaysAtTopLevel() {
        assertEquals(4, heatLevel(1.5f))
    }

    @Test fun sampleWeeksAlwaysHaveSevenSlotsAndOneToday() {
        val weeks = sampleHeatWeeks()
        assertEquals(16, weeks.size)
        assertEquals(1, weeks.flatMap { it.days }.count { it?.isToday == true })
    }
}
