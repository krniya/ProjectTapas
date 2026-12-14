package app.tapas.domain.train

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class WorkoutPlannerTest {
    private val pullUp = Catalogue.byKey.getValue("pull_up").copy(id = 1)
    private val row = Catalogue.byKey.getValue("db_row").copy(id = 2)
    private val exercises = mapOf(1L to pullUp, 2L to row)

    private fun done(ex: Exercise, vararg reps: Int, kg: Double = 0.0, load: Load = ex.defaultLoad) =
        reps.mapIndexed { i, r -> WorkoutSet(exerciseId = ex.id, position = i, load = load, weightKg = kg, reps = r, done = true) }

    private fun workout(id: Long, sets: List<WorkoutSet>) =
        Workout(id, null, "W", LocalDate.of(2026, 3, 2).plusDays(id), Instant.ofEpochSecond(id * 86_400), Instant.ofEpochSecond(id * 86_400 + 60), sets)

    private val routine = Routine(
        1, "Pull A", emptySet(),
        listOf(
            RoutineItem(1, sets = 3, reps = 8, load = Load.BODYWEIGHT),
            RoutineItem(2, sets = 2, reps = 10, load = Load.WEIGHT, weightKg = 15.0),
        ),
    )

    @Test fun firstSessionUsesThePlan() {
        val sets = WorkoutPlanner.sets(routine, emptyList(), exercises)
        assertEquals(5, sets.size)
        assertEquals(listOf(0, 1, 2, 100, 101), sets.map { it.position })
        assertEquals(15.0, sets[3].weightKg, 1e-9)
        assertEquals(8, sets[0].reps)
    }

    @Test fun missedTargetKeepsLastTimesWeight() {
        val history = listOf(workout(1, done(row, 10, 8, kg = 17.5)))
        val sets = WorkoutPlanner.sets(routine, history, exercises).filter { it.exerciseId == 2L }
        assertEquals(listOf(17.5, 17.5), sets.map { it.weightKg })
    }

    @Test fun hittingTheTargetAddsWeightPerHand() {
        val history = listOf(workout(1, done(row, 10, 11, kg = 17.5)))
        val sets = WorkoutPlanner.sets(routine, history, exercises).filter { it.exerciseId == 2L }
        assertEquals(listOf(18.5, 18.5), sets.map { it.weightKg })
    }

    @Test fun bodyweightWorkGainsARepInstead() {
        val history = listOf(workout(1, done(pullUp, 8, 8, 9)))
        val sets = WorkoutPlanner.sets(routine, history, exercises).filter { it.exerciseId == 1L }
        assertEquals(listOf(9, 9, 9), sets.map { it.reps })
    }

    @Test fun weightedPullUpsAddToTheBelt() {
        val history = listOf(workout(1, done(pullUp, 8, 8, 8, kg = 5.0, load = Load.ADDED)))
        val sets = WorkoutPlanner.sets(routine, history, exercises).filter { it.exerciseId == 1L }
        assertEquals(Load.ADDED, sets[0].load)
        assertEquals(7.5, sets[0].weightKg, 1e-9)
    }

    @Test fun addedExercisesGoAfterTheOthers() {
        val existing = WorkoutPlanner.sets(routine, emptyList(), exercises)
        val first = WorkoutPlanner.firstSet(Catalogue.byKey.getValue("dead_hang").copy(id = 3), existing, emptyList())
        assertEquals(200, first.position)
        assertEquals(30, first.seconds)
        val next = WorkoutPlanner.nextSet(2, existing)!!
        assertEquals(102, next.position)
    }
}
