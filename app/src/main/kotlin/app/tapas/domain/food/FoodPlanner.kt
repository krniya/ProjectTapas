package app.tapas.domain.food

import java.time.LocalDate
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

enum class Goal { LOSE, KEEP, GAIN }

/** Used only by the energy formula, which was measured for these two. */
enum class Sex { FEMALE, MALE }

/** Everyday movement without training, as multiples of resting energy. Training comes from Train. */
enum class Activity(val factor: Double) { LOW(1.2), LIGHT(1.35), MODERATE(1.5), HIGH(1.7) }

/** What the person tells the planner. [paceKg] is kg a week, always positive. */
data class FoodProfile(
    val goal: Goal = Goal.KEEP,
    val sex: Sex = Sex.FEMALE,
    val birthYear: Int = 1995,
    val heightCm: Int = 165,
    val activity: Activity = Activity.LIGHT,
    val goalKg: Double? = null,
    val paceKg: Double = 0.4,
    val diet: Diet = Diet.ANY,
)

/** Why a plan isn't what was asked for. The screen explains it. */
enum class PlanNote { UNDER_AGE, GOAL_UNDERWEIGHT, ALREADY_UNDERWEIGHT, FLOOR_REACHED, PACE_LIMITED }

data class FoodPlan(
    val kcal: Int,
    val protein: Int,
    val carbs: Int,
    val fat: Int,
    val fibre: Int,
    /** What the body uses on an average day: [resting] + [everyday] + [training]. */
    val maintenance: Int,
    /** kg a week this plan really gives; negative when losing. */
    val weeklyKg: Double,
    val notes: Set<PlanNote> = emptySet(),
    /** Basal metabolic rate. */
    val resting: Int = 0,
    val everyday: Int = 0,
    /** Average workout energy a day, from the last four weeks of Train. */
    val training: Int = 0,
) {
    fun mealKcal(meal: Meal): Int = (kcal * meal.share / 5).roundToInt() * 5
}

/**
 * The daily plan (SPEC §9.4): Mifflin-St Jeor resting energy × everyday activity, plus the
 * training really logged, less or plus the energy of the chosen pace. Limits keep it safe: never under [floor], never a goal under a
 * healthy weight, no deficit for anyone under 18 or already underweight, and a pace of at
 * most 1% of body weight a week.
 */
object FoodPlanner {
    const val MIN_PACE = 0.2
    const val MAX_PACE = 0.6
    private const val KCAL_PER_KG = 7700.0
    const val HEALTHY_BMI = 18.5
    private const val ADULT = 18

    fun floor(sex: Sex): Int = if (sex == Sex.MALE) 1500 else 1200

    fun bmi(kg: Double, heightCm: Int): Double = kg / (heightCm / 100.0).pow(2)

    /** The lightest healthy weight for a height, rounded up to half a kilo. */
    fun lightestGoal(heightCm: Int): Double = kotlin.math.ceil(HEALTHY_BMI * (heightCm / 100.0).pow(2) * 2) / 2

    fun resting(p: FoodProfile, kg: Double, year: Int): Double =
        10 * kg + 6.25 * p.heightCm - 5 * (year - p.birthYear).coerceIn(10, 100) + if (p.sex == Sex.MALE) 5 else -161

    /** [training] is the average workout energy a day, from [Energy.average]. */
    fun plan(p: FoodProfile, kg: Double, today: LocalDate, training: Double = 0.0): FoodPlan {
        val notes = LinkedHashSet<PlanNote>()
        val resting = resting(p, kg, today.year)
        val maintenance = resting * p.activity.factor + training
        var pace = p.paceKg.coerceIn(MIN_PACE, MAX_PACE)
        if (pace > kg * 0.01 + 1e-9) {
            pace = kg * 0.01
            notes += PlanNote.PACE_LIMITED
        }
        var change = when (p.goal) {
            Goal.KEEP -> 0.0
            Goal.GAIN -> pace
            Goal.LOSE -> -pace
        }
        if (p.goal == Goal.LOSE) {
            val block = when {
                today.year - p.birthYear < ADULT -> PlanNote.UNDER_AGE
                bmi(kg, p.heightCm) < HEALTHY_BMI -> PlanNote.ALREADY_UNDERWEIGHT
                p.goalKg != null && p.goalKg < lightestGoal(p.heightCm) -> PlanNote.GOAL_UNDERWEIGHT
                else -> null
            }
            if (block != null) {
                notes += block
                change = 0.0
            }
        }
        var kcal = maintenance + change * KCAL_PER_KG / 7
        // The floor only limits a deficit. Someone whose maintenance is lower simply keeps weight.
        val least = min(floor(p.sex).toDouble(), maintenance)
        if (kcal < least) {
            kcal = least
            notes += PlanNote.FLOOR_REACHED
        }
        val rounded = (kcal / 10).roundToInt() * 10
        // Protein by body weight, but not for weight above the healthy range.
        val proteinKg = min(kg, 25 * (p.heightCm / 100.0).pow(2))
        val protein = min(1.6 * proteinKg, rounded * 0.35 / 4).roundToInt()
        val fat = (rounded * 0.25 / 9).roundToInt()
        val carbs = max(0.0, (rounded - protein * 4 - fat * 9) / 4.0).roundToInt()
        return FoodPlan(
            kcal = rounded,
            protein = protein,
            carbs = carbs,
            fat = fat,
            fibre = (rounded * 14 / 1000.0).roundToInt(),
            maintenance = (maintenance / 10).roundToInt() * 10,
            weeklyKg = (rounded - maintenance) * 7 / KCAL_PER_KG,
            notes = notes,
            resting = resting.roundToInt(),
            everyday = (resting * (p.activity.factor - 1)).roundToInt(),
            training = training.roundToInt(),
        )
    }
}
