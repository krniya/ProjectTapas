package app.tapas.domain.abilities

import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import app.tapas.domain.day
import app.tapas.domain.habit
import app.tapas.domain.logOn
import app.tapas.domain.rest
import app.tapas.domain.train.Catalogue
import app.tapas.domain.train.Load
import app.tapas.domain.train.Muscle
import app.tapas.domain.train.Workout
import app.tapas.domain.train.WorkoutSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class AbilitiesTest {
    private val calm = setOf(Ability.CALM)

    @Test fun keptDaysGiveTenXpPlusAGrowingStreakBonus() {
        val gains = Abilities.habitGains(habit(), logOn(0, 1, 2), emptyList(), calm, today = day(2))
        // Run of 1, 2, 3 days: 10 × (1 + run/60), rounded up.
        assertEquals(listOf(11, 11, 11), gains.map { it.xp })
        val long = Abilities.habitGains(habit(), logOn(*(0..39).toList().toIntArray()), emptyList(), calm, today = day(39))
        assertEquals(15, long.last().xp) // capped at half again
    }

    @Test fun xpIsSharedAmongAbilities() {
        val gains = Abilities.habitGains(habit(), logOn(0), emptyList(), setOf(Ability.ENDURANCE, Ability.STRENGTH), today = day(0))
        assertEquals(2, gains.size)
        assertTrue(gains.all { it.xp == 6 })
    }

    @Test fun missedDaysResetTheBonusButNeverTakeXp() {
        val gains = Abilities.habitGains(habit(), logOn(0, 1, 3), emptyList(), calm, today = day(3))
        assertEquals(3, gains.size)
        assertTrue(gains.all { it.xp > 0 })
        assertEquals(11, gains.last().xp) // run restarted at 1
    }

    @Test fun restKeepsTheRunGoing() {
        val gains = Abilities.habitGains(habit(), logOn(0, 1, 3), listOf(rest(2, 2)), calm, today = day(3))
        assertEquals(10 * (1 + 3 / 60.0), gains.last().xp.toDouble(), 1.0)
    }

    @Test fun partlyKeptDaysGiveTheirShare() {
        val water = habit(goalType = GoalType.COUNT, target = 8)
        val gains = Abilities.habitGains(water, mapOf(day(0) to 4), emptyList(), setOf(Ability.VITALITY), today = day(0))
        assertEquals(5, gains.single().xp)
    }

    @Test fun untaggedHabitsGiveNothing() {
        assertTrue(Abilities.habitGains(habit(), logOn(0), emptyList(), emptySet(), today = day(0)).isEmpty())
    }

    @Test fun levelsNeedMoreXpEachTime() {
        assertEquals(Standing(0, 1, 0, 100), Abilities.standing(0))
        assertEquals(Standing(99, 1, 99, 100), Abilities.standing(99))
        assertEquals(Standing(100, 2, 0, 200), Abilities.standing(100))
        // Level 8 starts at 100 × (1 + … + 7) = 2800.
        assertEquals(8, Abilities.standing(2800).level)
    }

    @Test fun levelUpIsSeenOnTheDayItHappens() {
        val gains = listOf(Gain(day(0), Ability.CALM, 95, "Meditate"), Gain(day(1), Ability.CALM, 10, "Meditate"))
        assertEquals(mapOf(Ability.CALM to 2), Abilities.levelUpsToday(gains, day(1)))
        assertTrue(Abilities.levelUpsToday(gains, day(2)).isEmpty())
    }

    @Test fun workoutsGiveCappedStrength() {
        val pull = Catalogue.byKey.getValue("pull_up").copy(id = 1)
        val sets = (0 until 3).map { WorkoutSet(exerciseId = 1, position = it, load = Load.BODYWEIGHT, reps = 10, done = true) }
        val w = Workout(1, null, "Pull A", day(0), Instant.EPOCH, Instant.EPOCH.plusSeconds(60), sets)
        // 3 × 10 × 70 kg = 2100 kg → 21 XP.
        assertEquals(21, Abilities.workoutGains(listOf(w), mapOf(1L to pull), 70.0).single().xp)
        val big = w.copy(sets = (0 until 20).map { WorkoutSet(exerciseId = 1, position = it, load = Load.BODYWEIGHT, reps = 10, done = true) })
        assertEquals(Abilities.WORKOUT_CAP, Abilities.workoutGains(listOf(big), mapOf(1L to pull), 70.0).single().xp)
    }

    @Test fun guessesFromTheName() {
        assertEquals(setOf(Ability.CALM), Abilities.guess("Meditate"))
        assertEquals(setOf(Ability.ENDURANCE), Abilities.guess("Morning run"))
        assertEquals(setOf(Ability.FOCUS), Abilities.guess("Read 20 pages"))
        assertEquals(setOf(Ability.STRENGTH), Abilities.guess("Push-ups"))
        assertTrue(Abilities.guess("Call mum").isEmpty())
    }

    @Test fun weeklyHabitsEarnWithoutAStreakBonus() {
        val h = habit(frequency = Frequency.TimesPerWeek(3))
        val gains = Abilities.habitGains(h, logOn(0, 2, 4), emptyList(), calm, today = day(4))
        assertEquals(listOf(10, 10, 10), gains.map { it.xp })
    }

    // --- Body and Mind ----------------------------------------------------------------

    @Test fun bodyTrendsFollowWeeklySets() {
        val pull = Catalogue.byKey.getValue("pull_up").copy(id = 1)
        val ws = (0 until 4).map { week ->
            val sets = (0 until 12).map { WorkoutSet(exerciseId = 1, position = it, load = Load.BODYWEIGHT, reps = 8, done = true) }
            Workout(week.toLong(), null, "Pull", day(week * 7), Instant.ofEpochSecond(week * 1000L), Instant.ofEpochSecond(week * 1000L + 1), sets)
        }
        val body = BodyMind.body(ws, mapOf(1L to pull), today = day(27))
        assertEquals(Trend.GROWING_MOST, body.getValue(Muscle.UPPER_BACK).trend) // 12 a week
        assertEquals(Trend.GROWING, body.getValue(Muscle.FOREARMS).trend) // 6 a week as a helper
        assertEquals(Trend.UNTRAINED, body.getValue(Muscle.CALVES).trend)
    }

    @Test fun mindAddsUpItsAbilities() {
        val gains = (0 until 28).map { Gain(day(it), Ability.CALM, 12, "Meditate") } + Gain(day(5), Ability.MOBILITY, 10, "Yoga")
        val mind = BodyMind.mind(gains, today = day(27))
        assertEquals(Trend.GROWING_MOST, mind.getValue(MindArea.FOCUS_CALM).trend)
        assertEquals(Trend.FALLING_BEHIND, mind.getValue(MindArea.BALANCE).trend)
        assertEquals(Trend.UNTRAINED, mind.getValue(MindArea.MOVEMENT).trend)
        assertEquals(listOf("Meditate"), mind.getValue(MindArea.FOCUS_CALM).sources)
    }
}
