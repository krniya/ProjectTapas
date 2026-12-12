package app.tapas.ui.today

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.cash.turbine.test
import app.tapas.core.time.FixedTimeSource
import app.tapas.data.HabitDraft
import app.tapas.data.HabitRepository
import app.tapas.data.SettingsRepository
import app.tapas.data.db.TapasDatabase
import app.tapas.domain.Frequency
import app.tapas.domain.GoalType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class TodayViewModelTest {
    private val zone = ZoneId.of("Europe/London")
    private val mon = LocalDate.of(2026, 3, 2)
    private val clock = FixedTimeSource(LocalDateTime.parse("2026-03-02T09:00").atZone(zone).toInstant(), zone)
    private val today = MutableStateFlow(mon)
    private lateinit var db: TapasDatabase
    private lateinit var repo: HabitRepository
    private lateinit var vm: TodayViewModel

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, TapasDatabase::class.java).allowMainThreadQueries().build()
        repo = HabitRepository(db, clock)
        vm = TodayViewModel(repo, SettingsRepository(context), today)
    }

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    @Test fun checkingAHabitUpdatesKeptCount() = runTest {
        val id = repo.create(HabitDraft("Meditate", null, GoalType.YES_NO, null, Frequency.Daily, 1))
        vm.state.test {
            var s = awaitItem()
            while (s.loading || s.plan?.due?.isEmpty() != false) s = awaitItem()
            assertEquals(0, s.plan!!.kept)
            vm.setChecked(id, mon, true)
            while (s.plan!!.kept == 0) s = awaitItem()
            assertEquals(1, s.plan!!.kept)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun navigationIsLimitedToTheEditWindow() = runTest {
        repo.create(HabitDraft("Meditate", null, GoalType.YES_NO, null, Frequency.Daily, 1))
        vm.state.test {
            var s = awaitItem()
            while (s.loading) s = awaitItem()
            assertFalse(s.canGoForward)
            repeat(10) { vm.previousDay() }
            while (s.daysBack < 7) s = awaitItem()
            assertEquals(7, s.daysBack)
            assertFalse(s.canGoBack)
            vm.goToToday()
            while (s.daysBack != 0) s = awaitItem()
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun midnightRollsTheScreenToTheNewDay() = runTest {
        repo.create(HabitDraft("Meditate", null, GoalType.YES_NO, null, Frequency.Daily, 1))
        vm.state.test {
            var s = awaitItem()
            while (s.loading) s = awaitItem()
            assertEquals(mon, s.date)
            today.value = mon.plusDays(1)
            while (s.date == mon) s = awaitItem()
            assertEquals(mon.plusDays(1), s.date)
            assertTrue(s.canGoBack)
            cancelAndIgnoreRemainingEvents()
        }
    }

    @Test fun writesOutsideTheEditWindowAreIgnored() = runTest {
        val id = repo.create(HabitDraft("Meditate", null, GoalType.YES_NO, null, Frequency.Daily, 1))
        vm.state.test {
            var s = awaitItem()
            while (s.loading) s = awaitItem()
            vm.setChecked(id, mon.minusDays(8), true)
            vm.setChecked(id, mon.plusDays(1), true)
            cancelAndIgnoreRemainingEvents()
        }
        repo.logs.test {
            assertTrue(awaitItem()[id].orEmpty().isEmpty())
            cancelAndIgnoreRemainingEvents()
        }
    }
}
