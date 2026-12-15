package app.tapas.domain.food

import app.tapas.domain.train.Load
import app.tapas.domain.train.Workout
import app.tapas.domain.train.WorkoutSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class FoodTest {
    private val today = LocalDate.of(2026, 12, 15)
    private val man = FoodProfile(Goal.LOSE, Sex.MALE, birthYear = 1998, heightCm = 174, activity = Activity.MODERATE, goalKg = 68.0, paceKg = 0.4)

    private var nextId = 0L
    private fun entry(meal: Meal, kcal: Double, protein: Double = 0.0, date: LocalDate = today, name: String = "Dal") =
        FoodEntry(++nextId, date, meal, Serving(null, name, "katori", 1.0, 150.0, Nutrients(kcal, protein)))

    private val plan = FoodPlan(2000, 100, 250, 56, 28, 2400, -0.36)

    // --- Plan -------------------------------------------------------------------------------

    @Test fun planMatchesTheFormula() {
        val p = FoodPlanner.plan(man, 72.0, today, training = 80.0)
        // Resting 1672.5 × 1.5 = 2509, and 80 from training; 0.4 kg a week is 440 kcal a day.
        assertEquals(2590, p.maintenance)
        assertEquals(1673, p.resting)
        assertEquals(p.maintenance.toDouble(), (p.resting + p.everyday + p.training).toDouble(), 6.0)
        assertEquals(2150, p.kcal)
        assertEquals(115, p.protein)
        assertEquals(60, p.fat)
        assertEquals(-0.4, p.weeklyKg, 0.01)
        assertTrue(p.notes.isEmpty())
        assertEquals(p.kcal.toDouble(), p.protein * 4.0 + p.carbs * 4 + p.fat * 9, 6.0)
    }

    @Test fun planNeverGoesUnderTheFloor() {
        val small = FoodProfile(Goal.LOSE, Sex.FEMALE, 1960, 152, Activity.LOW, goalKg = 48.0, paceKg = 0.6)
        val p = FoodPlanner.plan(small, 60.0, today)
        assertEquals(1200, p.kcal)
        assertTrue(PlanNote.FLOOR_REACHED in p.notes)
        // The promise is the pace that plan really gives, not the one asked for.
        assertTrue(p.weeklyKg > -0.6 && p.weeklyKg <= 0.0)
    }

    @Test fun maintenanceBelowTheFloorMeansKeeping() {
        val tiny = FoodProfile(Goal.LOSE, Sex.MALE, 1940, 150, Activity.LOW, paceKg = 0.2)
        val p = FoodPlanner.plan(tiny, 48.0, today)
        assertTrue(p.kcal < 1500)
        assertEquals(0.0, p.weeklyKg, 0.01)
    }

    @Test fun noDeficitForTeensUnderweightPeopleOrUnderweightGoals() {
        val cases = mapOf(
            PlanNote.UNDER_AGE to FoodPlanner.plan(man.copy(birthYear = 2010), 72.0, today),
            PlanNote.ALREADY_UNDERWEIGHT to FoodPlanner.plan(man.copy(goalKg = null), 54.0, today),
            PlanNote.GOAL_UNDERWEIGHT to FoodPlanner.plan(man.copy(goalKg = 52.0), 72.0, today),
        )
        for ((note, p) in cases) {
            assertTrue("$note", note in p.notes)
            assertEquals("$note", p.maintenance, p.kcal)
        }
    }

    @Test fun paceIsCappedAtOnePercentAWeek() {
        val p = FoodPlanner.plan(FoodProfile(Goal.LOSE, Sex.FEMALE, 1995, 155, Activity.HIGH, 47.0, 0.6), 50.0, today)
        assertTrue(PlanNote.PACE_LIMITED in p.notes)
        assertEquals(-0.5, p.weeklyKg, 0.02)
    }

    @Test fun gainingAddsEnergy() {
        val p = FoodPlanner.plan(man.copy(goal = Goal.GAIN, goalKg = 76.0), 72.0, today)
        assertTrue(p.kcal > p.maintenance)
    }

    // --- Energy -----------------------------------------------------------------------------

    private fun workout(date: LocalDate, sets: Int, minutes: Long?, done: Boolean = true): Workout {
        val start = date.atTime(7, 0).toInstant(ZoneOffset.UTC)
        return Workout(1, null, "Push", date, start, minutes?.let { start.plusSeconds(it * 60) }, (0 until sets).map { WorkoutSet(exerciseId = 1, position = it, load = Load.BODYWEIGHT, reps = 8, done = done) })
    }

    @Test fun workoutsUseEnergyByTimeWithinWhatTheSetsAllow() {
        // 45 minutes at 4 METs above rest for 72 kg.
        assertEquals(216.0, Energy.workoutKcal(workout(today, 15, 45), 72.0), 0.01)
        // Left open overnight: 15 sets can't take more than an hour.
        assertEquals(288.0, Energy.workoutKcal(workout(today, 15, 600), 72.0), 0.01)
        // Ticked off afterwards in a minute.
        assertEquals(108.0, Energy.workoutKcal(workout(today, 15, 1), 72.0), 0.01)
        // Still going, or nothing finished.
        assertEquals(0.0, Energy.workoutKcal(workout(today, 15, null), 72.0), 0.0)
        assertEquals(0.0, Energy.workoutKcal(workout(today, 15, 45, done = false), 72.0), 0.0)
    }

    @Test fun trainingAverageLeavesTodayOutAndGoesEasyOnBeginners() {
        val one = mapOf(today.minusDays(1) to 210.0)
        assertEquals(30.0, Energy.average(one, today), 1e-9)
        assertEquals(30.0, Energy.average(one + (today to 500.0), today), 1e-9)
        assertEquals(0.0, Energy.average(mapOf(today to 500.0), today), 0.0)
        assertEquals(10.0, Energy.average(mapOf(today.minusDays(60) to 900.0, today.minusDays(3) to 280.0), today), 1e-9)
    }

    @Test fun theDaysDeficitCountsThatDaysWorkout() {
        val p = FoodPlanner.plan(man, 72.0, today, training = 80.0)
        val rest = Energy.day(p, 0.0, 2150.0)
        val trained = Energy.day(p, 216.0, 2150.0)
        assertEquals(216, trained.deficit - rest.deficit)
        assertEquals(p.resting + p.everyday + 216, trained.used)
        assertTrue(Energy.day(p, 0.0, 3000.0).deficit < 0)
    }

    // --- Foods ------------------------------------------------------------------------------

    private val dal = Food("b:dal", "Dal tadka", Diet.VEG, "dal", Nutrients(100.0, 5.0, 15.0, 2.0, 3.0), listOf(Portion("katori", 150.0)), "toor arhar")
    private val egg = Food("b:egg", "Boiled egg", Diet.EGG, "egg", Nutrients(155.0, 12.6), listOf(Portion("egg", 50.0)), "anda")

    @Test fun portionsScaleNutrition() {
        val s = Serving.of(dal, dal.portions[0], 1.5)
        assertEquals(225.0, s.grams, 1e-9)
        assertEquals(225.0, s.nutrients.kcal, 1e-9)
    }

    @Test fun searchFindsOtherNamesAndRespectsDiet() {
        val foods = listOf(dal, egg)
        assertEquals(listOf(dal), FoodSearch.find(foods, "arhar"))
        assertEquals(listOf(egg), FoodSearch.find(foods, "ANDA"))
        assertEquals(listOf(dal), FoodSearch.find(foods, "daltadka"))
        assertTrue(FoodSearch.find(foods, "egg", Diet.VEG).isEmpty())
        assertEquals(listOf(dal), FoodSearch.find(foods, "", Diet.VEG))
    }

    @Test fun recipesSpreadTheBatchOverTheCookedWeight() {
        val per100 = Recipes.per100(listOf(dal to 200.0, egg to 100.0), 500.0)
        assertEquals((200.0 + 155.0) / 5, per100.kcal, 1e-9)
        assertEquals(Diet.EGG, Recipes.diet(listOf(dal, egg)))
    }

    // --- Day and week -----------------------------------------------------------------------

    @Test fun lastOpenMealGetsAllThatsLeft() {
        val day = FoodStats.day(listOf(entry(Meal.BREAKFAST, 500.0, 20.0), entry(Meal.LUNCH, 700.0, 30.0), entry(Meal.SNACKS, 200.0, 5.0)), today)
        val room = FoodStats.room(day, plan, Meal.DINNER)
        assertEquals(600.0, room.kcal, 1e-9)
        assertEquals(45.0, room.protein, 1e-9)
    }

    @Test fun earlierMealsLeaveRoomForLaterOnes() {
        val room = FoodStats.room(FoodStats.day(emptyList(), today), plan, Meal.LUNCH)
        // Lunch shares 2000 with snacks and dinner: 0.35 of 0.75.
        assertEquals(2000 * 0.35 / 0.75, room.kcal, 1e-6)
    }

    @Test fun roomIsNeverNegative() {
        val day = FoodStats.day(listOf(entry(Meal.LUNCH, 2600.0, 150.0)), today)
        assertEquals(Room(0.0, 0.0), FoodStats.room(day, plan, Meal.DINNER))
    }

    @Test fun nextMealFollowsTheClockAndSkipsLoggedMeals() {
        val empty = FoodStats.day(emptyList(), today)
        assertEquals(Meal.BREAKFAST, FoodStats.nextMeal(empty, 8))
        assertEquals(Meal.DINNER, FoodStats.nextMeal(empty, 20))
        val lunched = FoodStats.day(listOf(entry(Meal.LUNCH, 500.0)), today)
        assertEquals(Meal.SNACKS, FoodStats.nextMeal(lunched, 13))
    }

    @Test fun weekAveragesOnlyLoggedDays() {
        val start = today.minusDays(6)
        val list = listOf(
            entry(Meal.LUNCH, 2000.0, 80.0, start), entry(Meal.LUNCH, 2100.0, 100.0, start.plusDays(2), "Paneer"),
            entry(Meal.LUNCH, 2600.0, 60.0, start.plusDays(3)),
        )
        val w = FoodStats.week(list, start, plan)
        assertEquals(3, w.loggedDays)
        assertEquals(2, w.closeDays)
        assertEquals((2000.0 + 2100 + 2600) / 3, w.average!!.kcal, 1e-6)
        assertEquals("Dal" to 140.0, w.topProtein.first())
        assertNull(FoodStats.week(emptyList(), start, plan).average)
        // A day still going doesn't drag the averages down, unless it's all there is.
        val going = FoodStats.week(list, start, plan, today = start.plusDays(3))
        assertEquals(2050.0, going.average!!.kcal, 1e-6)
        assertTrue(going.withoutToday)
        assertEquals(2000.0, FoodStats.week(list.take(1), start, plan, today = start).average!!.kcal, 1e-6)
    }

    // --- Weight -----------------------------------------------------------------------------

    @Test fun trendSmoothsSwingsAndFindsThePace() {
        val noise = listOf(0.5, -0.4, 0.3, -0.5, 0.4, -0.3, 0.0)
        val list = (0..28).map { WeightEntry(today.minusDays(28L - it), 74.0 - it * 0.05 + noise[it % 7]) }
        val w = FoodStats.weight(list, 70.0)
        assertEquals(-0.35, w.pace!!, 0.06)
        assertNotNull(w.reach)
        assertTrue(w.reach!!.isAfter(today))
        // The smoothed line moves less from day to day than the scale does.
        val raw = list.zipWithNext { a, b -> Math.abs(a.kg - b.kg) }.average()
        val smooth = w.points.zipWithNext { a, b -> Math.abs(a.trend - b.trend) }.average()
        assertTrue(smooth < raw / 2)
    }

    @Test fun noDateWhenHeadingAwayOrTooLittleData() {
        val up = (0..20).map { WeightEntry(today.minusDays(20L - it), 70.0 + it * 0.05) }
        assertNull(FoodStats.weight(up, 65.0).reach)
        val few = listOf(WeightEntry(today.minusDays(2), 72.0), WeightEntry(today, 71.0))
        assertNull(FoodStats.weight(few, 65.0).pace)
        assertNull(FoodStats.weight(emptyList(), 65.0).now)
    }

    // --- Ideas ------------------------------------------------------------------------------

    private fun idea(name: String, kcal: Double, protein: Double, diet: Diet = Diet.VEG, meals: Set<Meal> = setOf(Meal.DINNER)) =
        MealIdea(name, meals, listOf(Serving(null, name, "plate", 1.0, 300.0, Nutrients(kcal, protein))), diet)

    @Test fun ideasFitTheRoomAndTheDiet() {
        val all = listOf(
            idea("Big", 1200.0, 60.0), idea("Light", 250.0, 8.0), idea("Right", 620.0, 40.0),
            idea("Chicken", 600.0, 55.0, Diet.ANY), idea("Breakfast", 600.0, 40.0, meals = setOf(Meal.BREAKFAST)),
        )
        val out = FoodStats.ideas(all, Meal.DINNER, Room(650.0, 45.0), Diet.VEG)
        assertEquals(listOf("Right", "Light"), out.map { it.name })
    }

    // --- XP ---------------------------------------------------------------------------------

    @Test fun xpRewardsTheDiaryAndProteinNeverEatingLess() {
        fun day(kcal: Double, protein: Double) = listOf(Meal.BREAKFAST, Meal.LUNCH, Meal.DINNER).map { entry(it, kcal / 3, protein / 3) }
        val enough = FoodStats.gains(day(2000.0, 95.0), plan, "Food diary", "Protein")
        assertEquals(10, enough.sumOf { it.xp })
        val starved = FoodStats.gains(day(600.0, 20.0), plan, "Food diary", "Protein")
        val feast = FoodStats.gains(day(4000.0, 20.0), plan, "Food diary", "Protein")
        assertEquals(starved.sumOf { it.xp }, feast.sumOf { it.xp })
        assertTrue(FoodStats.gains(listOf(entry(Meal.LUNCH, 500.0)), plan, "a", "b").isEmpty())
    }

    @Test fun closeMeansWithinTenPercentEitherWay() {
        assertTrue(FoodStats.isClose(1800.0, 2000))
        assertTrue(FoodStats.isClose(2200.0, 2000))
        assertFalse(FoodStats.isClose(1700.0, 2000))
    }
}
