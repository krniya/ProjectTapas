package app.tapas.debug

import android.app.Activity as AndroidActivity
import android.os.Bundle
import android.widget.Toast
import androidx.room.withTransaction
import app.tapas.TapasApp
import app.tapas.data.db.EntryEntity
import app.tapas.data.db.HabitEntity
import app.tapas.data.db.HabitScheduleEntity
import app.tapas.data.db.RestPeriodEntity
import app.tapas.domain.food.Activity
import app.tapas.domain.food.Diet
import app.tapas.domain.food.FoodProfile
import app.tapas.domain.food.Goal
import app.tapas.domain.food.Meal
import app.tapas.domain.food.Serving
import app.tapas.domain.food.Sex
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random

/**
 * Debug-only: wipes the database and writes ~4 months of plausible history, so heatmaps,
 * streaks and stats can be checked by eye. Start it with:
 *   adb shell am start -n app.tapas/.debug.SeedActivity
 */
class SeedActivity : AndroidActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val container = (application as TapasApp).container
        CoroutineScope(Dispatchers.IO).launch {
            val db = container.database
            val today = container.time.today()
            val start = today.minusDays(120)
            val random = Random(7)
            db.clearAllTables()
            db.withTransaction {
                val dao = db.habitDao()
                fun habit(name: String, type: String, unit: String?, order: Int, created: Int) = HabitEntity(
                    name = name, description = null, icon = null, color = "indigo", goalType = type,
                    unit = unit, sortOrder = order, createdOn = created, archivedOn = null,
                )
                val day0 = start.toEpochDay().toInt()
                val meditate = dao.insert(habit("Meditate", "YES_NO", null, 0, day0))
                dao.putSchedule(HabitScheduleEntity(habitId = meditate, effectiveFrom = day0, frequency = "DAILY", weekdayMask = 0, timesPerWeek = null, target = 1))
                val water = dao.insert(habit("Water", "COUNT", "glasses", 1, day0))
                dao.putSchedule(HabitScheduleEntity(habitId = water, effectiveFrom = day0, frequency = "DAILY", weekdayMask = 0, timesPerWeek = null, target = 8))
                val study = dao.insert(habit("Study", "DURATION", null, 2, day0 + 20))
                dao.putSchedule(HabitScheduleEntity(habitId = study, effectiveFrom = day0 + 20, frequency = "WEEKDAYS", weekdayMask = 0b0011111, timesPerWeek = null, target = 3600))
                val run = dao.insert(habit("Run", "YES_NO", null, 3, day0 + 40))
                dao.putSchedule(HabitScheduleEntity(habitId = run, effectiveFrom = day0 + 40, frequency = "TIMES_PER_WEEK", weekdayMask = 0, timesPerWeek = 3, target = 1))

                val entries = db.entryDao()
                val now = System.currentTimeMillis()
                for (i in 0..120) {
                    val date = start.plusDays(i.toLong())
                    val day = date.toEpochDay().toInt()
                    if (date == today) continue // leave today for the tester
                    val diligence = 0.55 + 0.4 * (i / 120.0) // gets better over time
                    if (random.nextDouble() < diligence) entries.upsert(EntryEntity(meditate, day, 1, null, now))
                    entries.upsert(EntryEntity(water, day, (random.nextDouble() * 10 * diligence + 2).toInt(), null, now))
                    if (i >= 20 && date.dayOfWeek.value <= 5 && random.nextDouble() < diligence) {
                        entries.upsert(EntryEntity(study, day, (random.nextInt(30, 75)) * 60, null, now))
                    }
                    if (i >= 40 && random.nextDouble() < 0.45 * diligence + 0.1) entries.upsert(EntryEntity(run, day, 1, null, now))
                }
                // A week of past rest (travel) and an upcoming rest day.
                db.restDao().insert(RestPeriodEntity(habitId = null, startDate = day0 + 60, endDate = day0 + 66, reason = "Travel"))
                db.restDao().insert(RestPeriodEntity(habitId = run, startDate = today.plusDays(3).toEpochDay().toInt(), endDate = today.plusDays(4).toEpochDay().toInt(), reason = null))
            }
            seedTrain(container, today, random)
            seedFood(container, today, random)
            withContext(Dispatchers.Main) {
                Toast.makeText(this@SeedActivity, "Seeded 4 habits with 120 days of history, and 8 weeks of training", Toast.LENGTH_LONG).show()
                finish()
            }
        }
    }

    /** Two weeks of meals, eight weeks of weigh-ins falling slowly, and a plan. Dinner today is open. */
    private suspend fun seedFood(container: app.tapas.AppContainer, today: java.time.LocalDate, random: Random) {
        val food = container.food
        val foods = food.library().foods.associateBy { it.ref.removePrefix("b:") }
        fun s(key: String, quantity: Double): Serving {
            val f = foods.getValue(key)
            return Serving.of(f, f.portions.first(), quantity)
        }
        val breakfasts = listOf(
            listOf(s("poha", 1.0), s("egg_boiled", 2.0)), listOf(s("idli", 4.0), s("sambar", 1.0)), listOf(s("oats_milk", 1.0), s("almonds", 1.0)),
            listOf(s("besan_chilla", 2.0), s("curd", 1.0)),
        )
        val lunches = listOf(
            listOf(s("roti", 4.0), s("paneer_bhurji", 1.0), s("dal_tadka", 1.0), s("curd", 1.0)),
            listOf(s("rice", 1.5), s("rajma_curry", 1.5), s("kachumber", 1.0)), listOf(s("roti", 4.0), s("soya_curry", 1.5), s("curd", 1.0)),
        )
        val dinners = listOf(
            listOf(s("roti", 3.0), s("chana_masala", 1.5), s("raita", 1.0)), listOf(s("rice", 1.5), s("chicken_curry", 1.5)),
            listOf(s("khichdi", 1.5), s("curd", 1.0), s("paneer", 4.0)),
        )
        for (ago in 14L downTo 0L) {
            val date = today.minusDays(ago)
            food.log(date, Meal.BREAKFAST, breakfasts[(ago % 4).toInt()])
            food.log(date, Meal.LUNCH, lunches[(ago % 3).toInt()])
            food.log(date, Meal.SNACKS, listOf(s("banana", 1.0), s("chai", 1.0)) + if (ago % 5 == 2L) listOf(s("samosa", 2.0)) else emptyList())
            if (ago > 0) food.log(date, Meal.DINNER, dinners[(ago % 3).toInt()])
        }
        for (ago in 56 downTo 0 step 2) {
            food.logWeight(today.minusDays(ago.toLong()), Math.round((72.0 + ago * 0.046 + random.nextDouble(-0.4, 0.4)) * 10) / 10.0)
        }
        container.settings.setFoodProfile(FoodProfile(Goal.LOSE, Sex.MALE, 1998, 174, Activity.MODERATE, 68.0, 0.4, Diet.ANY))
    }

    /** Eight weeks of Home calisthenics, getting slowly stronger, finishing yesterday. */
    private suspend fun seedTrain(container: app.tapas.AppContainer, today: java.time.LocalDate, random: Random) {
        val train = container.train
        train.ensureCatalogue()
        train.installStarter(app.tapas.domain.train.Catalogue.homeCalisthenics)
        container.settings.setBodyweight(72.0)
        val routines = train.routines.first()
        val exercises = train.exercises.first().associateBy { it.id }
        for (daysAgo in 56 downTo 1) {
            val date = today.minusDays(daysAgo.toLong())
            val routine = routines.firstOrNull { date.dayOfWeek in it.days } ?: continue
            if (random.nextDouble() < 0.15) continue // a few missed sessions
            val history = train.workouts.first()
            val id = train.startWorkout(routine, routine.name, date, history, exercises)
            val w = train.workouts.first().first { it.id == id }
            val progress = (56 - daysAgo) / 56.0
            for (set in w.sets) {
                val e = exercises.getValue(set.exerciseId)
                val reps = set.reps?.let { target -> (target - 1 + random.nextInt(0, 3) + (progress * 2).toInt()).coerceAtLeast(1) }
                train.updateSet(id, set.copy(done = true, reps = reps, rir = if (e.usesBodyweight) random.nextInt(0, 3) else null))
            }
            // Backdate the session so the history reads naturally.
            val started = date.atTime(18, 0).atZone(container.time.zone()).toInstant().toEpochMilli()
            container.database.openHelper.writableDatabase.execSQL(
                "UPDATE workout SET startedAt = ?, endedAt = ? WHERE id = ?",
                arrayOf<Any>(started, started + 50 * 60_000L, id),
            )
        }
    }
}
