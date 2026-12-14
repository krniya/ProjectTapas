package app.tapas.domain.train

import app.tapas.domain.train.Equipment.BARBELL
import app.tapas.domain.train.Equipment.BODYWEIGHT
import app.tapas.domain.train.Equipment.DUMBBELL
import app.tapas.domain.train.Equipment.MACHINE
import app.tapas.domain.train.Equipment.PULLUP_BAR
import app.tapas.domain.train.Muscle.ABS
import app.tapas.domain.train.Muscle.ADDUCTORS
import app.tapas.domain.train.Muscle.BICEPS
import app.tapas.domain.train.Muscle.CALVES
import app.tapas.domain.train.Muscle.CHEST
import app.tapas.domain.train.Muscle.FOREARMS
import app.tapas.domain.train.Muscle.GLUTES
import app.tapas.domain.train.Muscle.HAMSTRINGS
import app.tapas.domain.train.Muscle.LOWER_BACK
import app.tapas.domain.train.Muscle.OBLIQUES
import app.tapas.domain.train.Muscle.QUADS
import app.tapas.domain.train.Muscle.SHINS
import app.tapas.domain.train.Muscle.SHOULDERS
import app.tapas.domain.train.Muscle.TRAPS
import app.tapas.domain.train.Muscle.TRICEPS
import app.tapas.domain.train.Muscle.UPPER_BACK
import java.time.DayOfWeek

/**
 * The built-in exercise library: Tapas's own short descriptions, written for this app.
 * Calisthenics, pull-up bar and dumbbell work first; barbell and machine lifts are kept for
 * people who have the kit. Keys never change once shipped.
 */
object Catalogue {
    private fun bw(key: String, name: String, eq: Equipment, share: Float, primary: List<Muscle>, secondary: List<Muscle> = emptyList(), measure: Measure = Measure.REPS) =
        Exercise(0, key, name, eq, primary, secondary, measure, bodyweightShare = share)

    private fun db(key: String, name: String, primary: List<Muscle>, secondary: List<Muscle> = emptyList()) =
        Exercise(0, key, name, DUMBBELL, primary, secondary, perHand = true)

    private fun lift(key: String, name: String, eq: Equipment, primary: List<Muscle>, secondary: List<Muscle> = emptyList()) =
        Exercise(0, key, name, eq, primary, secondary)

    val exercises: List<Exercise> = listOf(
        // Pull-up bar
        bw("pull_up", "Pull-up", PULLUP_BAR, 1f, listOf(UPPER_BACK, BICEPS), listOf(FOREARMS, SHOULDERS)),
        bw("chin_up", "Chin-up", PULLUP_BAR, 1f, listOf(BICEPS, UPPER_BACK), listOf(FOREARMS)),
        bw("neutral_pull_up", "Neutral-grip pull-up", PULLUP_BAR, 1f, listOf(UPPER_BACK, BICEPS), listOf(FOREARMS)),
        bw("negative_pull_up", "Negative pull-up", PULLUP_BAR, 1f, listOf(UPPER_BACK, BICEPS), listOf(FOREARMS)),
        bw("scapular_pull_up", "Scapular pull-up", PULLUP_BAR, 1f, listOf(UPPER_BACK, TRAPS)),
        bw("archer_pull_up", "Archer pull-up", PULLUP_BAR, 1f, listOf(UPPER_BACK, BICEPS), listOf(FOREARMS)),
        bw("muscle_up", "Muscle-up", PULLUP_BAR, 1f, listOf(UPPER_BACK, CHEST, TRICEPS), listOf(SHOULDERS)),
        bw("one_arm_pull_up", "One-arm pull-up", PULLUP_BAR, 1f, listOf(UPPER_BACK, BICEPS), listOf(FOREARMS)),
        bw("dead_hang", "Dead hang", PULLUP_BAR, 1f, listOf(FOREARMS), listOf(UPPER_BACK), Measure.TIME),
        bw("hanging_knee_raise", "Hanging knee raise", PULLUP_BAR, 0.35f, listOf(ABS), listOf(FOREARMS)),
        bw("hanging_leg_raise", "Hanging leg raise", PULLUP_BAR, 0.4f, listOf(ABS), listOf(OBLIQUES, FOREARMS)),
        bw("toes_to_bar", "Toes to bar", PULLUP_BAR, 0.45f, listOf(ABS), listOf(UPPER_BACK, FOREARMS)),
        bw("l_sit_hang", "L-sit hang", PULLUP_BAR, 0.4f, listOf(ABS), listOf(FOREARMS), Measure.TIME),
        bw("windshield_wiper", "Windshield wiper", PULLUP_BAR, 0.45f, listOf(OBLIQUES, ABS), listOf(FOREARMS)),

        // Dumbbells (weight per hand)
        db("db_row", "Dumbbell row", listOf(UPPER_BACK, BICEPS), listOf(FOREARMS)),
        db("db_floor_press", "Dumbbell floor press", listOf(CHEST, TRICEPS), listOf(SHOULDERS)),
        db("db_bench_press", "Dumbbell bench press", listOf(CHEST, TRICEPS), listOf(SHOULDERS)),
        db("db_shoulder_press", "Dumbbell shoulder press", listOf(SHOULDERS, TRICEPS)),
        db("db_lateral_raise", "Lateral raise", listOf(SHOULDERS)),
        db("db_rear_fly", "Rear delt fly", listOf(SHOULDERS, UPPER_BACK)),
        db("db_curl", "Dumbbell curl", listOf(BICEPS), listOf(FOREARMS)),
        db("db_hammer_curl", "Hammer curl", listOf(BICEPS, FOREARMS)),
        db("db_overhead_extension", "Overhead triceps extension", listOf(TRICEPS)),
        db("db_goblet_squat", "Goblet squat", listOf(QUADS, GLUTES), listOf(ABS)),
        db("db_rdl", "Dumbbell Romanian deadlift", listOf(HAMSTRINGS, GLUTES), listOf(LOWER_BACK, FOREARMS)),
        db("db_lunge", "Dumbbell lunge", listOf(QUADS, GLUTES), listOf(HAMSTRINGS)),
        db("db_split_squat", "Dumbbell Bulgarian split squat", listOf(QUADS, GLUTES), listOf(ADDUCTORS)),
        db("db_calf_raise", "Dumbbell calf raise", listOf(CALVES)),
        db("db_farmer_carry", "Farmer carry", listOf(FOREARMS, TRAPS), listOf(ABS)),
        db("db_shrug", "Dumbbell shrug", listOf(TRAPS), listOf(FOREARMS)),
        db("db_renegade_row", "Renegade row", listOf(UPPER_BACK, ABS), listOf(BICEPS)),
        db("db_thruster", "Dumbbell thruster", listOf(QUADS, SHOULDERS), listOf(GLUTES, TRICEPS)),
        db("db_pullover", "Dumbbell pullover", listOf(UPPER_BACK, CHEST)),
        db("db_wrist_curl", "Wrist curl", listOf(FOREARMS)),

        // Bodyweight, no kit
        bw("push_up", "Push-up", BODYWEIGHT, 0.65f, listOf(CHEST, TRICEPS), listOf(SHOULDERS, ABS)),
        bw("knee_push_up", "Knee push-up", BODYWEIGHT, 0.5f, listOf(CHEST, TRICEPS), listOf(SHOULDERS)),
        bw("incline_push_up", "Incline push-up", BODYWEIGHT, 0.5f, listOf(CHEST, TRICEPS), listOf(SHOULDERS)),
        bw("diamond_push_up", "Diamond push-up", BODYWEIGHT, 0.65f, listOf(TRICEPS, CHEST)),
        bw("decline_push_up", "Decline push-up", BODYWEIGHT, 0.7f, listOf(CHEST, SHOULDERS), listOf(TRICEPS)),
        bw("pike_push_up", "Pike push-up", BODYWEIGHT, 0.7f, listOf(SHOULDERS, TRICEPS)),
        bw("archer_push_up", "Archer push-up", BODYWEIGHT, 0.75f, listOf(CHEST, TRICEPS), listOf(SHOULDERS)),
        bw("bench_dip", "Bench dip", BODYWEIGHT, 0.6f, listOf(TRICEPS), listOf(CHEST, SHOULDERS)),
        bw("squat", "Bodyweight squat", BODYWEIGHT, 0.7f, listOf(QUADS, GLUTES)),
        bw("split_squat", "Bulgarian split squat", BODYWEIGHT, 0.8f, listOf(QUADS, GLUTES), listOf(ADDUCTORS)),
        bw("lunge", "Lunge", BODYWEIGHT, 0.7f, listOf(QUADS, GLUTES), listOf(HAMSTRINGS)),
        bw("pistol_squat", "Pistol squat", BODYWEIGHT, 0.9f, listOf(QUADS, GLUTES), listOf(ABS)),
        bw("glute_bridge", "Glute bridge", BODYWEIGHT, 0.5f, listOf(GLUTES, HAMSTRINGS)),
        bw("nordic_curl", "Nordic curl", BODYWEIGHT, 0.6f, listOf(HAMSTRINGS)),
        bw("calf_raise", "Calf raise", BODYWEIGHT, 1f, listOf(CALVES)),
        bw("tibialis_raise", "Tibialis raise", BODYWEIGHT, 0.3f, listOf(SHINS)),
        bw("plank", "Plank", BODYWEIGHT, 0.6f, listOf(ABS), listOf(SHOULDERS), Measure.TIME),
        bw("side_plank", "Side plank", BODYWEIGHT, 0.5f, listOf(OBLIQUES), listOf(ABS), Measure.TIME),
        bw("hollow_hold", "Hollow hold", BODYWEIGHT, 0.4f, listOf(ABS), measure = Measure.TIME),
        bw("superman", "Superman hold", BODYWEIGHT, 0.4f, listOf(LOWER_BACK), listOf(GLUTES), Measure.TIME),
        bw("mountain_climber", "Mountain climber", BODYWEIGHT, 0.4f, listOf(ABS), listOf(SHOULDERS, QUADS)),
        bw("burpee", "Burpee", BODYWEIGHT, 0.7f, listOf(QUADS, CHEST), listOf(SHOULDERS, ABS)),
        bw("handstand_hold", "Wall handstand hold", BODYWEIGHT, 1f, listOf(SHOULDERS), listOf(TRICEPS, TRAPS), Measure.TIME),

        // Barbell and machines, for when that kit is available
        lift("bench_press", "Bench press", BARBELL, listOf(CHEST, TRICEPS), listOf(SHOULDERS)),
        lift("back_squat", "Back squat", BARBELL, listOf(QUADS, GLUTES), listOf(LOWER_BACK)),
        lift("deadlift", "Deadlift", BARBELL, listOf(HAMSTRINGS, GLUTES, LOWER_BACK), listOf(FOREARMS, TRAPS)),
        lift("overhead_press", "Overhead press", BARBELL, listOf(SHOULDERS, TRICEPS)),
        lift("barbell_row", "Barbell row", BARBELL, listOf(UPPER_BACK, BICEPS), listOf(LOWER_BACK)),
        lift("hip_thrust", "Hip thrust", BARBELL, listOf(GLUTES), listOf(HAMSTRINGS)),
        lift("lat_pulldown", "Lat pulldown", MACHINE, listOf(UPPER_BACK, BICEPS)),
        lift("leg_press", "Leg press", MACHINE, listOf(QUADS, GLUTES)),
        lift("cable_row", "Seated cable row", MACHINE, listOf(UPPER_BACK, BICEPS)),
        lift("triceps_pushdown", "Triceps pushdown", MACHINE, listOf(TRICEPS)),
    )

    val byKey: Map<String, Exercise> = exercises.associateBy { it.key!! }

    /** The starter program: three home sessions for a pull-up bar and dumbbells. */
    data class StarterItem(val key: String, val sets: Int, val reps: Int? = null, val seconds: Int? = null, val load: Load, val weightKg: Double = 0.0, val rest: Int = 90)
    data class StarterRoutine(val name: String, val days: Set<DayOfWeek>, val items: List<StarterItem>)

    val homeCalisthenics: List<StarterRoutine> = listOf(
        StarterRoutine(
            "Push A", setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY),
            listOf(
                StarterItem("push_up", 4, reps = 12, load = Load.BODYWEIGHT),
                StarterItem("pike_push_up", 3, reps = 8, load = Load.BODYWEIGHT),
                StarterItem("db_floor_press", 3, reps = 10, load = Load.WEIGHT, weightKg = 15.0),
                StarterItem("db_lateral_raise", 3, reps = 15, load = Load.WEIGHT, weightKg = 6.0, rest = 60),
                StarterItem("db_overhead_extension", 3, reps = 12, load = Load.WEIGHT, weightKg = 10.0, rest = 60),
            ),
        ),
        StarterRoutine(
            "Pull A", setOf(DayOfWeek.TUESDAY, DayOfWeek.FRIDAY),
            listOf(
                StarterItem("pull_up", 4, reps = 6, load = Load.BODYWEIGHT, rest = 120),
                StarterItem("chin_up", 3, reps = 6, load = Load.BODYWEIGHT, rest = 120),
                StarterItem("db_row", 3, reps = 10, load = Load.WEIGHT, weightKg = 17.5),
                StarterItem("db_hammer_curl", 3, reps = 12, load = Load.WEIGHT, weightKg = 10.0, rest = 60),
                StarterItem("hanging_leg_raise", 3, reps = 10, load = Load.BODYWEIGHT, rest = 60),
                StarterItem("dead_hang", 2, seconds = 45, load = Load.BODYWEIGHT, rest = 60),
            ),
        ),
        StarterRoutine(
            "Legs A", setOf(DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY),
            listOf(
                StarterItem("db_goblet_squat", 4, reps = 12, load = Load.WEIGHT, weightKg = 20.0),
                StarterItem("db_rdl", 3, reps = 10, load = Load.WEIGHT, weightKg = 17.5),
                StarterItem("split_squat", 3, reps = 10, load = Load.BODYWEIGHT),
                StarterItem("calf_raise", 3, reps = 20, load = Load.BODYWEIGHT, rest = 60),
                StarterItem("plank", 3, seconds = 45, load = Load.BODYWEIGHT, rest = 60),
            ),
        ),
    )

    /** A goal on one exercise: reps, seconds held, or reps with added weight. */
    data class SkillStep(val key: String, val reps: Int? = null, val seconds: Int? = null, val sets: Int = 1, val addedKg: Double = 0.0)
    data class SkillPath(val id: String, val name: String, val steps: List<SkillStep>)

    val skillPaths: List<SkillPath> = listOf(
        SkillPath(
            "pull_up", "Pull-up path",
            listOf(
                SkillStep("dead_hang", seconds = 30),
                SkillStep("negative_pull_up", reps = 5, sets = 3),
                SkillStep("pull_up", reps = 8, sets = 3),
                SkillStep("pull_up", reps = 8, sets = 3, addedKg = 10.0),
                SkillStep("archer_pull_up", reps = 5, sets = 3),
                SkillStep("muscle_up", reps = 1),
                SkillStep("one_arm_pull_up", reps = 1),
            ),
        ),
        SkillPath(
            "push_up", "Push-up path",
            listOf(
                SkillStep("incline_push_up", reps = 12, sets = 3),
                SkillStep("push_up", reps = 15, sets = 3),
                SkillStep("diamond_push_up", reps = 12, sets = 3),
                SkillStep("archer_push_up", reps = 8, sets = 3),
                SkillStep("pike_push_up", reps = 12, sets = 3),
                SkillStep("handstand_hold", seconds = 60),
            ),
        ),
        SkillPath(
            "squat", "Squat path",
            listOf(
                SkillStep("squat", reps = 25, sets = 3),
                SkillStep("split_squat", reps = 12, sets = 3),
                SkillStep("pistol_squat", reps = 3, sets = 3),
                SkillStep("pistol_squat", reps = 10, sets = 3),
            ),
        ),
        SkillPath(
            "core", "Core path",
            listOf(
                SkillStep("plank", seconds = 60),
                SkillStep("hanging_knee_raise", reps = 12, sets = 3),
                SkillStep("hanging_leg_raise", reps = 10, sets = 3),
                SkillStep("toes_to_bar", reps = 10, sets = 3),
                SkillStep("l_sit_hang", seconds = 20),
            ),
        ),
    )
}
