package com.twofold.app.feature.health.period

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
import com.twofold.app.domain.model.CycleSettings
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.Gender
import com.twofold.app.domain.model.Member
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.model.UserProfile
import com.twofold.app.domain.repository.SessionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class PeriodViewModelTest {
    private val clock = Clock.fixed(Instant.parse("2027-03-10T08:00:00Z"), ZoneId.of("UTC"))
    private val today = LocalDate.of(2027, 3, 10)
    private val periods = FakePeriodDao()
    private val settings = FakeSettingsDao()
    private val remote = FakeCycleRemote()

    @Before fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())
    @After fun tearDown() = Dispatchers.resetMain()

    private fun session(gender: Gender?): SessionRepository = object : SessionRepository {
        val me = Member("alice", "Alice", gender)
        override val session: Flow<SessionState> = flowOf(
            SessionState.Paired(UserProfile("alice", "Alice", "couple1"), Couple("couple1", "alice", listOf("alice", "bob")), me, Member("bob", "Bob", Gender.BOY)),
        )
    }

    private fun TestScope.viewModel(gender: Gender? = Gender.GIRL): PeriodViewModel {
        val holder = ActiveSpaceHolder().also { it.set(ActiveSpace("couple1", "alice")) }
        val repo = PeriodRepositoryImpl(periods, settings, remote, holder, session(gender), WriteTracker(QuietReporter(), backgroundScope), clock)
        return PeriodViewModel(repo, clock)
    }

    private fun TestScope.collected(vm: PeriodViewModel): List<Int> {
        val seen = mutableListOf<Int>()
        backgroundScope.launch { vm.state.collect { } }
        backgroundScope.launch { vm.messages.collect { seen += it } }
        runCurrent()
        return seen
    }

    private fun p(id: String, start: String, end: String? = null) = PeriodRecord(id, start, end)

    // ---- the pure state ----

    @Test fun noPeriods_isIdle() {
        val s = buildPeriodState(emptyList(), null, today)
        assertFalse(s.isLoading)
        assertNull(s.inProgress); assertNull(s.coveringToday); assertNull(s.lastStart); assertEquals(5, s.usualDays)
        assertTrue(s.periods.isEmpty())
    }

    @Test fun anOpenPeriodStartedThreeDaysAgo_isDayFour_andNewestComesFirst() {
        val s = buildPeriodState(listOf(p("old", "2027-01-01", "2027-01-05"), p("now", "2027-03-07")), null, today)
        assertEquals("now", s.inProgress?.id); assertEquals(4, s.dayNumber)
        assertEquals(listOf("now", "old"), s.periods.map { it.id })
        assertNull(s.staleOpen)
        assertEquals(LocalDate.of(2027, 3, 7), s.lastStart)
    }

    @Test fun aClosedPeriodThatIncludesToday_coversToday_butIsNotInProgress() {
        val s = buildPeriodState(listOf(p("a", "2027-03-08", "2027-03-12")), null, today)
        assertNull(s.inProgress); assertEquals("a", s.coveringToday?.id); assertEquals(3, s.dayNumber)
    }

    @Test fun anOpenPeriodOlderThanFourteenDays_isFlaggedNotTreatedAsRunning() {
        val s = buildPeriodState(listOf(p("lost", "2027-02-01")), null, today)
        assertNull(s.inProgress); assertEquals("lost", s.staleOpen?.id)
    }

    @Test fun todaysFlowIsReadFromTheCoveringPeriod() {
        val rec = p("now", "2027-03-08").copy(dailyFlow = mapOf("2027-03-10" to "HEAVY"))
        assertEquals(DailyFlow.HEAVY, buildPeriodState(listOf(rec), null, today).todayFlow)
    }

    @Test fun herSettingsBecomeTheDefaultUsualLength() {
        assertEquals(7, buildPeriodState(emptyList(), CycleSettings(30, 7), today).usualDays)
    }

    // ---- the actions ----

    @Test fun startToday_createsAnOpenPeriodAndSaysSo() = runTest {
        val vm = viewModel(); val seen = collected(vm)
        vm.startToday(); runCurrent()
        val saved = periods.rows.value.values.single()
        assertEquals("2027-03-10", saved.start); assertNull(saved.end)
        assertEquals("alice", saved.ownerUid)
        assertEquals(1, vm.state.value.dayNumber)
        assertEquals(listOf(R.string.period_snack_started), seen)
    }

    @Test fun startingASecondPeriodWhileOneIsInProgress_isRefusedWithAClearMessage() = runTest {
        periods.upsert(
            com.twofold.app.data.local.PeriodEntity("open", "couple1", "alice", "2027-03-08", null, "MEDIUM", false, "", "", 1, 1, false),
        )
        val vm = viewModel(); val seen = collected(vm)
        vm.startToday(); runCurrent()
        assertEquals(1, periods.rows.value.size)
        assertEquals(listOf(R.string.health_err_in_progress), seen)
    }

    @Test fun endToday_closesThePeriodInProgress() = runTest {
        val vm = viewModel(); val seen = collected(vm)
        vm.startToday(); runCurrent()
        vm.endToday(); runCurrent()
        assertEquals("2027-03-10", periods.rows.value.values.single().end)
        assertNull(vm.state.value.inProgress)
        assertEquals(R.string.period_snack_ended, seen.last())
    }

    @Test fun endToday_withNothingToEnd_saysSo() = runTest {
        val vm = viewModel(); val seen = collected(vm)
        vm.endToday(); runCurrent()
        assertEquals(listOf(R.string.health_err_not_found), seen)
    }

    @Test fun setFlow_recordsTodaysFlowOnThePeriodInProgress() = runTest {
        val vm = viewModel(); collected(vm)
        vm.startToday(); runCurrent()
        vm.setFlow(today, DailyFlow.HEAVY); runCurrent()
        assertEquals(DailyFlow.HEAVY, vm.state.value.todayFlow)
        vm.setFlow(today, DailyFlow.LIGHT); runCurrent()
        assertEquals(DailyFlow.LIGHT, vm.state.value.todayFlow)
        assertEquals(1, periods.rows.value.size)
    }

    @Test fun setFlow_forADayAwayFromEveryPeriod_startsAOneDayPeriod() = runTest {
        val vm = viewModel(); collected(vm)
        vm.setFlow(LocalDate.of(2027, 2, 20), DailyFlow.MEDIUM); runCurrent()
        val saved = periods.rows.value.values.single()
        assertEquals("2027-02-20", saved.start); assertEquals("2027-02-20", saved.end)
    }

    @Test fun setFlow_forTomorrow_isRefused() = runTest {
        val vm = viewModel(); val seen = collected(vm)
        vm.setFlow(today.plusDays(1), DailyFlow.LIGHT); runCurrent()
        assertTrue(periods.rows.value.isEmpty())
        assertEquals(listOf(R.string.health_err_future), seen)
    }

    @Test fun save_acceptsAGoodPeriod_andClosesTheDialog() = runTest {
        val vm = viewModel(); collected(vm)
        var closed = false
        vm.save(p("x", "2027-02-01", "2027-02-05")) { closed = true }; runCurrent()
        assertTrue(closed); assertNull(vm.dialogError.value)
        assertEquals(setOf("x"), periods.rows.value.keys)
    }

    @Test fun save_withAnOverlap_keepsTheDialogOpenAndExplainsWhy() = runTest {
        val vm = viewModel(); collected(vm)
        vm.save(p("a", "2027-02-01", "2027-02-05")) { }; runCurrent()
        var closed = false
        vm.save(p("b", "2027-02-04", "2027-02-08")) { closed = true }; runCurrent()
        assertFalse(closed)
        assertEquals(R.string.health_err_overlap, vm.dialogError.value)
        vm.clearDialogError()
        assertNull(vm.dialogError.value)
        assertEquals(setOf("a"), periods.rows.value.keys)
    }

    @Test fun delete_removesThePeriod() = runTest {
        val vm = viewModel(); collected(vm)
        vm.save(p("a", "2027-02-01", "2027-02-05")) { }; runCurrent()
        var deleted = false
        vm.delete("a") { deleted = true }; runCurrent()
        assertTrue(deleted); assertTrue(periods.rows.value.isEmpty())
    }

    @Test fun aBoy_cannotWriteAnything_andIsToldSo() = runTest {
        val vm = viewModel(gender = Gender.BOY); val seen = collected(vm)
        vm.startToday(); runCurrent()
        assertTrue(periods.rows.value.isEmpty())
        assertEquals(listOf(R.string.health_err_not_allowed), seen)
        assertNotNull(vm.state.value)
    }
}
