package app.tapas.domain.food

import app.tapas.domain.abilities.Ability
import app.tapas.domain.abilities.Gain
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp

data class DaySummary(val date: LocalDate, val byMeal: Map<Meal, List<FoodEntry>>) {
    val total: Nutrients = byMeal.values.flatten().map { it.serving.nutrients }.total()
    fun meal(meal: Meal): Nutrients = byMeal[meal].orEmpty().map { it.serving.nutrients }.total()
    val logged: Boolean get() = byMeal.values.any { it.isNotEmpty() }
}

/** What's left for a meal: calories and protein that would land the day on plan. */
data class Room(val kcal: Double, val protein: Double)

data class WeekSummary(
    val days: List<DaySummary>,
    /** Averages over days with something logged; null when there are none. */
    val average: Nutrients?,
    val loggedDays: Int,
    val closeDays: Int,
    val topProtein: List<Pair<String, Double>>,
    /** Today has food logged but isn't over, so the averages leave it out. */
    val withoutToday: Boolean = false,
)

data class TrendPoint(val date: LocalDate, val kg: Double, val trend: Double)

data class WeightProgress(
    val points: List<TrendPoint> = emptyList(),
    /** kg a week over the last four weeks; null until there's enough to say. */
    val pace: Double? = null,
    /** When the trend meets the goal at that pace; null when it isn't heading there. */
    val reach: LocalDate? = null,
) {
    val now: Double? get() = points.lastOrNull()?.trend
    val start: Double? get() = points.firstOrNull()?.trend
}

/**
 * The weight a plan is worked out from: the trend to the nearest kilo, so the daily target
 * doesn't move with every weigh-in.
 */
fun planWeight(weights: List<WeightEntry>, bodyweight: Double): Double =
    FoodStats.weight(weights, null).now?.let { Math.round(it).toDouble() } ?: bodyweight

object FoodStats {
    /** A day counts as close to plan within 10% either way. */
    const val CLOSE = 0.10

    fun day(entries: List<FoodEntry>, date: LocalDate): DaySummary {
        val mine = entries.filter { it.date == date }
        return DaySummary(date, Meal.entries.associateWith { m -> mine.filter { it.meal == m } })
    }

    fun isClose(kcal: Double, plan: Int): Boolean = abs(kcal - plan) <= plan * CLOSE

    /**
     * Room for [meal]: what's left today, shared with the other meals still to come by their
     * planned sizes. The last open meal gets everything that's left.
     */
    fun room(day: DaySummary, plan: FoodPlan, meal: Meal): Room {
        val open = Meal.entries.filter { it == meal || (day.byMeal[it].orEmpty().isEmpty() && it > meal) }
        val part = meal.share / open.sumOf { it.share }
        val left = day.total
        return Room(
            kcal = (plan.kcal - left.kcal).coerceAtLeast(0.0) * part,
            protein = (plan.protein - left.protein).coerceAtLeast(0.0) * part,
        )
    }

    /** The meal to offer next: the first with nothing logged at or after the usual time of day. */
    fun nextMeal(day: DaySummary, hour: Int): Meal {
        val from = when {
            hour < 11 -> Meal.BREAKFAST
            hour < 16 -> Meal.LUNCH
            hour < 18 -> Meal.SNACKS
            else -> Meal.DINNER
        }
        return Meal.entries.firstOrNull { it >= from && day.byMeal[it].orEmpty().isEmpty() } ?: from
    }

    /**
     * Seven days from [start]. Days with nothing logged are left out of the averages, and so is
     * [today] while it's still going, unless it's the only day there is.
     */
    fun week(entries: List<FoodEntry>, start: LocalDate, plan: FoodPlan?, today: LocalDate? = null): WeekSummary {
        val days = (0L..6L).map { day(entries, start.plusDays(it)) }
        val all = days.filter { it.logged }
        val logged = all.filter { it.date != today }.ifEmpty { all }
        val protein = logged.flatMap { it.byMeal.values.flatten() }
            .groupBy { it.serving.name }
            .map { (name, list) -> name to list.sumOf { it.serving.nutrients.protein } }
            .filter { it.second >= 1 }
            .sortedByDescending { it.second }
        return WeekSummary(
            days = days,
            average = if (logged.isEmpty()) null else logged.map { it.total }.total() * (1.0 / logged.size),
            loggedDays = logged.size,
            closeDays = if (plan == null) 0 else logged.count { isClose(it.total.kcal, plan.kcal) },
            topProtein = protein.take(3),
            withoutToday = logged.size < all.size,
        )
    }

    /**
     * Smooths daily weights with an exponential average (time constant [SMOOTH_DAYS]), so water
     * and salt swings don't hide the direction. Pace is the least-squares slope of the raw
     * weights over the last four weeks, which doesn't lag the way an average does.
     */
    fun weight(entries: List<WeightEntry>, goalKg: Double?): WeightProgress {
        val sorted = entries.sortedBy { it.date }
        if (sorted.isEmpty()) return WeightProgress()
        val points = ArrayList<TrendPoint>()
        for (e in sorted) {
            val prev = points.lastOrNull()
            val trend = if (prev == null) e.kg else {
                val days = ChronoUnit.DAYS.between(prev.date, e.date).toDouble()
                prev.trend + (1 - exp(-days / SMOOTH_DAYS)) * (e.kg - prev.trend)
            }
            points += TrendPoint(e.date, e.kg, trend)
        }
        val last = points.last()
        val recent = sorted.filter { ChronoUnit.DAYS.between(it.date, last.date) <= 28 }
        val span = ChronoUnit.DAYS.between(recent.first().date, last.date)
        val pace = if (recent.size >= 4 && span >= 10) slope(recent) * 7 else null
        val reach = if (pace != null && goalKg != null) {
            val left = goalKg - last.trend
            when {
                abs(left) < 0.1 -> last.date
                left * pace <= 0 || abs(pace) < 0.05 -> null
                else -> (left / pace * 7).let { days -> if (days > 730) null else last.date.plusDays(ceil(days).toLong()) }
            }
        } else null
        return WeightProgress(points, pace, reach)
    }

    private const val SMOOTH_DAYS = 7.0

    private fun slope(list: List<WeightEntry>): Double {
        val x = list.map { it.date.toEpochDay().toDouble() }
        val y = list.map { it.kg }
        val mx = x.average()
        val my = y.average()
        val den = x.sumOf { (it - mx) * (it - mx) }
        return if (den == 0.0) 0.0 else x.indices.sumOf { (x[it] - mx) * (y[it] - my) } / den
    }

    /**
     * Ideas for a meal, best fit first. A good idea uses most of the room without going over
     * and brings the protein still needed; going over counts double.
     */
    fun ideas(all: List<MealIdea>, meal: Meal, room: Room, diet: Diet): List<MealIdea> =
        all.filter { meal in it.meals && diet.accepts(it.diet) }
            .filter { it.nutrients.kcal <= room.kcal * 1.10 + 20 }
            .sortedBy { idea ->
                val n = idea.nutrients
                val target = room.kcal.coerceAtLeast(1.0)
                val gap = (n.kcal - target) / target
                val energy = if (gap > 0) gap * 2 else -gap
                val short = if (room.protein < 1) 0.0 else ((room.protein - n.protein) / room.protein).coerceAtLeast(0.0)
                energy + short
            }

    /**
     * Vitality from food (SPEC §9.4). It rewards keeping the diary and eating enough protein.
     * It never looks at calories, so eating less can't earn anything.
     */
    fun gains(entries: List<FoodEntry>, plan: FoodPlan?, diaryName: String, proteinName: String): List<Gain> =
        entries.groupBy { it.date }.toSortedMap().flatMap { (date, list) ->
            buildList {
                if (list.map { it.meal }.distinct().size >= 3) add(Gain(date, Ability.VITALITY, DIARY_XP, diaryName))
                if (plan != null && list.sumOf { it.serving.nutrients.protein } >= plan.protein * 0.9) add(Gain(date, Ability.VITALITY, PROTEIN_XP, proteinName))
            }
        }

    const val DIARY_XP = 5
    const val PROTEIN_XP = 5
}
