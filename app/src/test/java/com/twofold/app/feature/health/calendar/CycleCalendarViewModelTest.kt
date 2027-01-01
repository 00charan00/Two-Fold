package com.twofold.app.feature.health.calendar

import com.twofold.app.R
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.cycle.FakeCycleRemote
import com.twofold.app.data.cycle.FakePeriodDao
import com.twofold.app.data.cycle.FakeSettingsDao
import com.twofold.app.data.cycle.PeriodRepositoryImpl
import com.twofold.app.data.cycle.QuietReporter
import com.twofold.app.domain.model.Couple
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.Gender
import com.twofold.app.domain.model.Member
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.model.UserProfile
import com.twofold.app.domain.repository.CycleDisplaySettings
import com.twofold.app.domain.repository.SessionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class CycleCalendarViewModelTest {
    private val clock = Clock.fixed(Instant.parse("2027-03-10T08:00:00Z"), ZoneId.of("UTC"))
    private val periods = FakePeriodDao()
    private val settings = FakeSettingsDao()
    private val remote = FakeCycleRemote()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private val session = object : SessionRepository {
        override val session: Flow<SessionState> = flowOf(
            SessionState.Paired(
                UserProfile("alice", "Alice", "couple1"), Couple("couple1", "alice", listOf("alice", "bob")),
                Member("alice", "Alice", Gender.GIRL), Member("bob", "Bob", Gender.BOY),
            ),
        )
    }

    private fun TestScope.viewModel(): CycleCalendarViewModel {
        val holder = ActiveSpaceHolder().also { it.set(ActiveSpace("couple1", "alice")) }
        val repo = PeriodRepositoryImpl(periods, settings, remote, holder, session, WriteTracker(QuietReporter(), backgroundScope), clock)
        return CycleCalendarViewModel(repo, clock)
    }

    private fun TestScope.collected(vm: CycleCalendarViewModel): List<Int> {
        val seen = mutableListOf<Int>()
        backgroundScope.launch { vm.state.collect { } }
        backgroundScope.launch { vm.messages.collect { seen += it } }
        runCurrent()
        return seen
    }

    @Test fun startsEmptyWithSafeDaysOff() = runTest {
        val vm = viewModel(); collected(vm)
        val s = vm.state.value
        assertFalse(s.isLoading); assertFalse(s.safeDays); assertTrue(s.periods.isEmpty())
        assertEquals(LocalDate.of(2027, 3, 10), s.today); assertEquals(5, s.usualDays)
    }

    @Test fun safeDaysCanBeSwitchedOnAndOff_andAreSavedInHerSharedSettings() = runTest {
        val vm = viewModel(); collected(vm)
        vm.setSafeDays(true); runCurrent()
        assertTrue(vm.state.value.safeDays)
        // The switch lives in her settings row (which syncs), so his phone reads the same value.
        assertTrue(settings.rows.value["alice"]?.safeDays == true)
        vm.setSafeDays(false); runCurrent()
        assertFalse(vm.state.value.safeDays)
        assertTrue(settings.rows.value["alice"]?.safeDays == false)
    }

    @Test fun savingTheUsualLengthsKeepsTheSafeDaysSwitch() = runTest {
        val holder = ActiveSpaceHolder().also { it.set(ActiveSpace("couple1", "alice")) }
        val repo = PeriodRepositoryImpl(periods, settings, remote, holder, session, WriteTracker(QuietReporter(), backgroundScope), clock)
        repo.setSafeDays(true)
        repo.saveSettings(com.twofold.app.domain.model.CycleSettings(avgCycleLength = 30, avgPeriodLength = 6))
        assertTrue(settings.rows.value["alice"]?.safeDays == true)
        assertEquals(30, settings.rows.value["alice"]?.avgCycleLength)
    }

    @Test fun loggingAFlowOnADayStartsAPeriodThatTheStateThenShows() = runTest {
        val vm = viewModel(); collected(vm)
        vm.setFlow(LocalDate.of(2027, 3, 8), DailyFlow.MEDIUM); runCurrent()
        val saved = periods.rows.value.values.single()
        assertEquals("2027-03-08", saved.start)
        assertEquals(1, vm.state.value.periods.size)
    }

    @Test fun takingTheOnlyDayOutOfAPeriodRemovesIt() = runTest {
        val vm = viewModel(); collected(vm)
        vm.setFlow(LocalDate.of(2027, 3, 8), DailyFlow.LIGHT); runCurrent()
        vm.clearDay(LocalDate.of(2027, 3, 8)); runCurrent()
        assertTrue(periods.rows.value.isEmpty())
    }

    @Test fun aDayThatHasNotArrivedCannotBeLogged() = runTest {
        val vm = viewModel(); val seen = collected(vm)
        vm.setFlow(LocalDate.of(2027, 3, 11), DailyFlow.LIGHT); runCurrent()
        assertTrue(periods.rows.value.isEmpty())
        assertEquals(listOf(R.string.health_err_future), seen)
    }

    @Test fun loggingFollowingDaysGrowsOnePeriodInsteadOfMakingNewOnes() = runTest {
        val vm = viewModel(); collected(vm)
        vm.setFlow(LocalDate.of(2027, 1, 1), DailyFlow.MEDIUM); runCurrent()
        vm.setFlow(LocalDate.of(2027, 1, 2), DailyFlow.MEDIUM); runCurrent()
        vm.setFlow(LocalDate.of(2027, 1, 3), DailyFlow.MEDIUM); runCurrent()
        assertEquals(1, periods.rows.value.size)
    }
}
