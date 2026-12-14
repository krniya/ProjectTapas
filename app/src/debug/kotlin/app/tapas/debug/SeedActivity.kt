package app.tapas.debug

import android.app.Activity
import android.os.Bundle
import android.widget.Toast
import androidx.room.withTransaction
import app.tapas.TapasApp
import app.tapas.data.db.EntryEntity
import app.tapas.data.db.HabitEntity
import app.tapas.data.db.HabitScheduleEntity
import app.tapas.data.db.RestPeriodEntity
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
class SeedActivity : Activity() {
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
            withContext(Dispatchers.Main) {
                Toast.makeText(this@SeedActivity, "Seeded 4 habits with 120 days of history, and 8 weeks of training", Toast.LENGTH_LONG).show()
                finish()
            }
        }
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
