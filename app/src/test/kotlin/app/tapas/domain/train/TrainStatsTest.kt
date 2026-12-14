package app.tapas.domain.train

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

class TrainStatsTest {
    private val mon = LocalDate.of(2026, 3, 2)
    private val pullUp = Catalogue.byKey.getValue("pull_up").copy(id = 1)
    private val row = Catalogue.byKey.getValue("db_row").copy(id = 2)
    private val hang = Catalogue.byKey.getValue("dead_hang").copy(id = 3)
    private val bench = Catalogue.byKey.getValue("bench_press").copy(id = 4)
    private val bw = 70.0

    private fun set(ex: Exercise, reps: Int? = null, kg: Double = 0.0, load: Load = ex.defaultLoad, seconds: Int? = null, warmup: Boolean = false, done: Boolean = true, pos: Int = 0) =
        WorkoutSet(exerciseId = ex.id, position = pos, warmup = warmup, load = load, weightKg = kg, reps = reps, seconds = seconds, done = done)

    private fun workout(id: Long, day: Int, vararg sets: WorkoutSet, routine: Long? = null, active: Boolean = false) = Workout(
        id = id, routineId = routine, name = "W$id", date = mon.plusDays(day.toLong()),
        startedAt = Instant.ofEpochSecond(1_000_000L + day * 86_400L), endedAt = if (active) null else Instant.ofEpochSecond(1_000_000L + day * 86_400L + 3600),
        sets = sets.toList(),
    )

    // --- Load ---------------------------------------------------------------------------

    @Test fun bodyweightLoadsUseTheShareOfBodyweight() {
        assertEquals(70.0, TrainStats.effectiveKg(set(pullUp, 5), pullUp, bw), 1e-9)
        assertEquals(80.0, TrainStats.effectiveKg(set(pullUp, 5, 10.0, Load.ADDED), pullUp, bw), 1e-9)
        assertEquals(50.0, TrainStats.effectiveKg(set(pullUp, 5, 20.0, Load.ASSISTED), pullUp, bw), 1e-9)
        assertEquals(0.0, TrainStats.effectiveKg(set(pullUp, 5, 90.0, Load.ASSISTED), pullUp, bw), 1e-9)
    }

    @Test fun dumbbellVolumeCountsBothHands() {
        assertEquals(20.0 * 10 * 2, TrainStats.volumeKg(set(row, 10, 20.0), row, bw), 1e-9)
    }

    @Test fun holdsHaveNoVolumeOrOneRepMax() {
        val s = set(hang, seconds = 60)
        assertEquals(0.0, TrainStats.volumeKg(s, hang, bw), 1e-9)
        assertNull(TrainStats.e1rm(s, hang, bw))
    }

    @Test fun epleyEstimate() {
        assertEquals(100.0 * (1 + 5 / 30.0), TrainStats.e1rm(set(bench, 5, 100.0), bench, bw)!!, 1e-9)
        assertEquals(120.0, TrainStats.e1rm(set(bench, 1, 120.0), bench, bw)!!, 1e-9)
        assertNull(TrainStats.e1rm(set(bench, 20, 60.0), bench, bw))
    }

    // --- Records ------------------------------------------------------------------------

    @Test fun recordsIgnoreWarmupsAndUntickedSets() {
        val w = workout(1, 0, set(pullUp, 20, warmup = true), set(pullUp, 15, done = false), set(pullUp, 9), set(pullUp, 5, 12.5, Load.ADDED))
        val r = TrainStats.records(pullUp, listOf(w), bw)
        assertEquals(9.0, r.mostReps!!.value, 1e-9)
        assertEquals(12.5, r.heaviest!!.value, 1e-9)
        assertEquals(14.0, r.mostSessionReps!!.value, 1e-9)
    }

    @Test fun assistedRepsDontCountAsMostReps() {
        val w = workout(1, 0, set(pullUp, 12, 30.0, Load.ASSISTED), set(pullUp, 4))
        assertEquals(4.0, TrainStats.records(pullUp, listOf(w), bw).mostReps!!.value, 1e-9)
    }

    @Test fun aSetIsARecordOnlyAgainstEarlierWorkouts() {
        val first = workout(1, 0, set(pullUp, 8))
        val second = workout(2, 2, set(pullUp, 9))
        val history = listOf(first, second)
        assertTrue(TrainStats.isRecord(second.sets[0], pullUp, second, history, bw))
        assertFalse(TrainStats.isRecord(set(pullUp, 8), pullUp, second, history, bw))
        // The very first time isn't a record: there's nothing to beat yet.
        assertFalse(TrainStats.isRecord(first.sets[0], pullUp, first, history, bw))
    }

    @Test fun lastTimeSkipsTheCurrentWorkout() {
        val old = workout(1, 0, set(row, 10, 17.5, pos = 1), set(row, 9, 17.5, pos = 2))
        val now = workout(2, 2, set(row, 10, 20.0), active = true)
        val last = TrainStats.lastTime(row.id, listOf(old, now), excluding = now.id)
        assertEquals(listOf(10, 9), last.map { it.reps })
    }

    @Test fun setsPerMuscleCountsHelpersAsHalf() {
        val w = workout(1, 0, set(pullUp, 8), set(pullUp, 8))
        val m = TrainStats.setsPerMuscle(listOf(w), mapOf(1L to pullUp), mon, mon.plusDays(6))
        assertEquals(2.0, m.getValue(Muscle.UPPER_BACK), 1e-9)
        assertEquals(1.0, m.getValue(Muscle.FOREARMS), 1e-9)
    }

    @Test fun progressUsesRepsForBodyweightWork() {
        val ws = listOf(workout(1, 0, set(pullUp, 6), set(pullUp, 7)), workout(2, 2, set(pullUp, 8)))
        assertEquals(listOf(7.0, 8.0), TrainStats.progress(pullUp, ws, bw).map { it.second })
    }

    // --- Plan ---------------------------------------------------------------------------

    private val push = Routine(10, "Push A", setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), emptyList())
    private val pull = Routine(11, "Pull A", setOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY), emptyList())

    @Test fun weekMarksDoneMissedTodayAndRest() {
        val done = workout(1, 0, set(pullUp, 5), routine = push.id)
        val week = TrainStats.week(listOf(push, pull), listOf(done), today = mon.plusDays(3), DayOfWeek.MONDAY)
        assertEquals(
            listOf(PlanState.DONE, PlanState.MISSED, PlanState.REST, PlanState.TODAY, PlanState.PLANNED, PlanState.REST, PlanState.REST),
            week.map { it.state },
        )
        assertEquals("Push A", week[0].routine?.name)
    }

    @Test fun nextRoutineMovesOnOnceTodaysIsDone() {
        val today = mon // Monday: Push A
        assertEquals(push, TrainStats.nextRoutine(listOf(push, pull), emptyList(), today))
        val done = workout(1, 0, set(pullUp, 5), routine = push.id)
        assertEquals(pull, TrainStats.nextRoutine(listOf(push, pull), listOf(done), today))
    }

    // --- Skill paths ------------------------------------------------------------------------

    @Test fun skillStepNeedsAllSetsInOneSession() {
        val path = Catalogue.skillPaths.first { it.id == "pull_up" }
        val ids = mapOf("dead_hang" to 3L, "negative_pull_up" to 5L, "pull_up" to 1L)
        val hangDone = workout(1, 0, set(hang, seconds = 40))
        val negatives = Exercise(5, "negative_pull_up", "Negative pull-up", Equipment.PULLUP_BAR, listOf(Muscle.UPPER_BACK), bodyweightShare = 1f)
        val negs = workout(2, 1, set(negatives, 5), set(negatives, 5), set(negatives, 5))
        // Three sets of 8 pull-ups spread over two days don't count.
        val split = listOf(workout(3, 2, set(pullUp, 8), set(pullUp, 8)), workout(4, 4, set(pullUp, 8)))
        assertEquals(2, TrainStats.skillStep(path, listOf(hangDone, negs) + split, ids))
        val oneDay = workout(5, 6, set(pullUp, 8), set(pullUp, 9), set(pullUp, 8))
        assertEquals(3, TrainStats.skillStep(path, listOf(hangDone, negs, oneDay), ids))
        // Full pull-ups pass the earlier steps even if they were never logged.
        assertEquals(3, TrainStats.skillStep(path, listOf(oneDay), ids))
        assertEquals(0, TrainStats.skillStep(path, emptyList(), ids))
    }

    @Test fun catalogueKeysAreUnique() {
        assertEquals(Catalogue.exercises.size, Catalogue.byKey.size)
        Catalogue.skillPaths.flatMap { it.steps }.forEach { assertTrue(it.key, it.key in Catalogue.byKey) }
        Catalogue.homeCalisthenics.flatMap { it.items }.forEach { assertTrue(it.key, it.key in Catalogue.byKey) }
    }
}
