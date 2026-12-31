package com.twofold.app.data.cycle

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.domain.cycle.PeriodProblem
import com.twofold.app.domain.model.AuthUser
import com.twofold.app.domain.model.Couple
import com.twofold.app.domain.model.CycleSettings
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.Gender
import com.twofold.app.domain.model.HealthException
import com.twofold.app.domain.model.HealthProblem
import com.twofold.app.domain.model.Member
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.model.UserProfile
import com.twofold.app.domain.repository.SessionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class PeriodRepositoryImplTest {
    private val now = Instant.parse("2027-03-10T08:00:00Z")
    private val periods = FakePeriodDao()
    private val settings = FakeSettingsDao()
    private val remote = FakeCycleRemote()

    private fun sessionFor(uid: String, gender: Gender?): SessionRepository = object : SessionRepository {
        val me = Member(uid, uid, gender)
        val other = Member(if (uid == "alice") "bob" else "alice", "x", null)
        override val session: Flow<SessionState> = flowOf(
            SessionState.Paired(UserProfile(uid, uid, "couple1"), Couple("couple1", "alice", listOf("alice", "bob")), me, other),
        )
    }

    private fun TestScope.repo(uid: String = "alice", gender: Gender? = Gender.GIRL): PeriodRepositoryImpl {
        val holder = ActiveSpaceHolder().also { it.set(ActiveSpace("couple1", uid)) }
        return PeriodRepositoryImpl(
            periods, settings, remote, holder, sessionFor(uid, gender),
            WriteTracker(QuietReporter(), backgroundScope), Clock.fixed(now, ZoneId.of("UTC")),
        )
    }

    private fun p(id: String, start: String, end: String? = null, notes: String = "") = PeriodRecord(id, start, end, notes = notes)

    @Test fun theGirlSavesAPeriodAsHersAndItIsSentOnce() = runTest {
        repo().save(p("p1", "2027-03-01", "2027-03-05")).getOrThrow()
        val saved = periods.rows.value.getValue("p1")
        assertEquals("alice", saved.ownerUid); assertEquals("couple1", saved.coupleId)
        assertTrue(saved.pendingSync); assertEquals("MEDIUM", saved.flow)
        assertEquals(listOf("create"), remote.calls.map { it.kind })
        assertEquals("alice", remote.calls.single().data[CycleFields.OWNER_UID])
    }

    @Test fun theBoyAndAnUnfinishedProfileCannotWriteAnything() = runTest {
        for (gender in listOf(Gender.BOY, null)) {
            val r = repo(uid = "bob", gender = gender)
            assertTrue(r.save(p("p1", "2027-03-01", "2027-03-05")).exceptionOrNull() is HealthException.NotAllowed)
            assertTrue(r.replaceWith(listOf(p("p1", "2027-03-01"))).exceptionOrNull() is HealthException.NotAllowed)
            assertTrue(r.delete("p1").exceptionOrNull() is HealthException.NotAllowed)
            assertTrue(r.saveSettings(CycleSettings()).exceptionOrNull() is HealthException.NotAllowed)
        }
        assertTrue(periods.rows.value.isEmpty()); assertTrue(remote.calls.isEmpty())
    }

    @Test fun theBoyStillSeesHerPeriods() = runTest {
        repo().save(p("p1", "2027-03-01", "2027-03-05")).getOrThrow()
        val seen = repo(uid = "bob", gender = Gender.BOY).observePeriods().first()
        assertEquals(listOf("p1"), seen.map { it.id })
    }

    @Test fun overlappingAndInProgressPeriodsAreRefused() = runTest {
        val r = repo()
        r.save(p("p1", "2027-03-01", "2027-03-05")).getOrThrow()
        val overlap = r.save(p("p2", "2027-03-04", "2027-03-08")).exceptionOrNull() as HealthException.InvalidPeriod
        assertTrue(overlap.problem is PeriodProblem.Overlaps)
        r.save(p("open", "2027-02-10")).getOrThrow()
        val inProgress = r.save(p("p3", "2027-02-14")).exceptionOrNull() as HealthException.InvalidPeriod
        assertTrue(inProgress.problem is PeriodProblem.AlreadyInProgress)
        assertEquals(setOf("p1", "open"), periods.rows.value.keys)
    }

    @Test fun editingSendsOnlyTheChangedFieldsAndKeepsTheOwner() = runTest {
        val r = repo()
        r.save(p("p1", "2027-03-01", "2027-03-05")).getOrThrow()
        remote.calls.clear()
        r.save(p("p1", "2027-03-01", "2027-03-06")).getOrThrow()
        assertEquals(mapOf(CycleFields.END to "2027-03-06"), remote.calls.single().data)
        assertEquals("alice", periods.rows.value.getValue("p1").ownerUid)
        remote.calls.clear()
        r.save(p("p1", "2027-03-01", "2027-03-06")).getOrThrow() // identical: no write
        assertTrue(remote.calls.isEmpty())
    }

    @Test fun flowForDaysOutsideThePeriodIsDroppedAndUnknownHeadlineFlowBecomesMedium() = runTest {
        val r = repo()
        r.save(
            PeriodRecord(
                "p1", "2027-03-01", "2027-03-03", flow = "TORRENT",
                dailyFlow = mapOf("2027-03-02" to "HEAVY", "2027-03-09" to "LIGHT", "2027-03-01" to "NOPE"),
            ),
        ).getOrThrow()
        val saved = periods.rows.value.getValue("p1")
        assertEquals("MEDIUM", saved.flow)
        assertEquals(mapOf("2027-03-02" to "HEAVY"), saved.toDomain().dailyFlow)
    }

    @Test fun aPeriodCannotStartOrEndInTheFuture() = runTest {
        val r = repo()   // today is 2027-03-10
        val start = r.save(p("p1", "2027-03-11")).exceptionOrNull() as HealthException.Invalid
        assertEquals(HealthProblem.FutureDate, start.problem)
        val end = r.save(p("p2", "2027-03-08", "2027-03-12")).exceptionOrNull() as HealthException.Invalid
        assertEquals(HealthProblem.FutureDate, end.problem)
        assertTrue(r.replaceWith(listOf(p("p3", "2027-03-20"))).exceptionOrNull() is HealthException.Invalid)
        r.save(p("ok", "2027-03-10")).getOrThrow()   // today itself is fine
        assertEquals(setOf("ok"), periods.rows.value.keys)
    }

    @Test fun tooLongNotesAreRefused() = runTest {
        val e = repo().save(p("p1", "2027-03-01", "2027-03-05", notes = "x".repeat(201))).exceptionOrNull() as HealthException.Invalid
        assertEquals(HealthProblem.NotesTooLong, e.problem)
    }

    @Test fun replaceWithCreatesUpdatesAndDeletesInOneGo() = runTest {
        val r = repo()
        r.save(p("a", "2027-01-01", "2027-01-05")).getOrThrow()
        r.save(p("b", "2027-02-01", "2027-02-05")).getOrThrow()
        remote.calls.clear()
        // what PeriodDays.setDay produces when a day is removed from the middle of "b": b shortens, "c" is new, "a" is untouched
        r.replaceWith(listOf(p("a", "2027-01-01", "2027-01-05"), p("b", "2027-02-01", "2027-02-02"), p("c", "2027-02-04", "2027-02-05"))).getOrThrow()
        assertEquals(setOf("a", "b", "c"), periods.rows.value.keys)
        assertEquals(listOf("update" to "b", "create" to "c"), remote.calls.map { it.kind to it.id })
        remote.calls.clear()
        r.replaceWith(listOf(p("a", "2027-01-01", "2027-01-05"))).getOrThrow()
        assertEquals(setOf("a"), periods.rows.value.keys)
        assertEquals(setOf("b" to "delete", "c" to "delete"), remote.calls.map { it.id to it.kind }.toSet())
    }

    @Test fun replaceWithRefusesAnInconsistentListWithoutChangingAnything() = runTest {
        val r = repo()
        r.save(p("a", "2027-01-01", "2027-01-05")).getOrThrow()
        remote.calls.clear()
        val failure = r.replaceWith(listOf(p("a", "2027-01-01", "2027-01-05"), p("b", "2027-01-03", "2027-01-08")))
        assertTrue(failure.exceptionOrNull() is HealthException.InvalidPeriod)
        assertEquals(setOf("a"), periods.rows.value.keys); assertTrue(remote.calls.isEmpty())
    }

    @Test fun deletingAPeriodRemovesItEverywhere() = runTest {
        val r = repo()
        r.save(p("a", "2027-01-01", "2027-01-05")).getOrThrow()
        remote.calls.clear()
        r.delete("a").getOrThrow()
        assertTrue(periods.rows.value.isEmpty())
        assertEquals(listOf("delete"), remote.calls.map { it.kind })
        assertTrue(r.delete("a").exceptionOrNull() is HealthException.NotFound)
    }

    @Test fun theUsualLengthsAreValidatedSavedAndOnlySentWhenChanged() = runTest {
        val r = repo()
        assertNull(r.observeSettings().first())
        assertEquals(HealthProblem.CycleLengthOutOfRange, (r.saveSettings(CycleSettings(14, 5)).exceptionOrNull() as HealthException.Invalid).problem)
        assertEquals(HealthProblem.PeriodLengthOutOfRange, (r.saveSettings(CycleSettings(28, 15)).exceptionOrNull() as HealthException.Invalid).problem)
        r.saveSettings(CycleSettings(30, 4)).getOrThrow()
        assertEquals(CycleSettings(30, 4), r.observeSettings().first())
        assertEquals("create", remote.calls.single().kind); assertEquals("alice", remote.calls.single().id)
        remote.calls.clear()
        r.saveSettings(CycleSettings(30, 5)).getOrThrow()
        assertEquals(mapOf(CycleFields.AVG_PERIOD to 5), remote.calls.single().data)
        remote.calls.clear()
        r.saveSettings(CycleSettings(30, 5)).getOrThrow()
        assertTrue(remote.calls.isEmpty())
    }

    @Test fun nothingWorksWithoutAnActiveSpace() = runTest {
        val holder = ActiveSpaceHolder()
        val r = PeriodRepositoryImpl(
            periods, settings, remote, holder, sessionFor("alice", Gender.GIRL), WriteTracker(QuietReporter(), backgroundScope),
            Clock.fixed(now, ZoneId.of("UTC")),
        )
        assertTrue(r.save(p("a", "2027-01-01")).exceptionOrNull() is HealthException.NoActiveSpace)
        assertTrue(r.observePeriods().first().isEmpty())
    }

    @Test fun dailyFlowSurvivesTheRoundTripThroughRoom() = runTest {
        val r = repo()
        r.save(PeriodRecord("p1", "2027-03-01", "2027-03-05", dailyFlow = mapOf("2027-03-02" to DailyFlow.HEAVY.name, "2027-03-01" to DailyFlow.LIGHT.name))).getOrThrow()
        assertEquals(
            mapOf("2027-03-01" to "LIGHT", "2027-03-02" to "HEAVY"),
            r.observePeriods().first().single().dailyFlow,
        )
    }

    @Suppress("unused") private val unusedUser = AuthUser("x", null)
}
