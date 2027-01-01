package com.twofold.app.data.office

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.HolidayDao
import com.twofold.app.data.local.HolidayEntity
import com.twofold.app.data.local.LeaveAllowanceDao
import com.twofold.app.data.local.LeaveAllowanceEntity
import com.twofold.app.data.local.LeaveDao
import com.twofold.app.data.local.LeaveEntity
import com.twofold.app.data.local.OfficeExceptionDao
import com.twofold.app.data.local.OfficeExceptionEntity
import com.twofold.app.data.local.OfficePatternDao
import com.twofold.app.data.local.OfficePatternEntity
import com.twofold.app.data.local.OfficeScheduleDao
import com.twofold.app.data.local.OfficeScheduleEntity
import com.twofold.app.domain.model.AllowanceValidationError
import com.twofold.app.domain.model.HolidayValidationError
import com.twofold.app.domain.model.LeaveAllowanceEdit
import com.twofold.app.domain.model.LeaveEdit
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.LeavePart
import com.twofold.app.domain.model.LeaveValidationError
import com.twofold.app.domain.model.OfficeException
import com.twofold.app.domain.model.PatternPeriodEdit
import com.twofold.app.domain.model.PeriodValidationError
import com.twofold.app.domain.model.WorkMode
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class OfficeRepositoryImplTest {

    private class FakePatternDao : OfficePatternDao {
        val rows = MutableStateFlow<Map<String, OfficePatternEntity>>(emptyMap())
        override fun observeAll(): Flow<List<OfficePatternEntity>> = rows.map { it.values.toList() }
        override suspend fun get(uid: String) = rows.value[uid]
        override suspend fun upsert(entity: OfficePatternEntity) {
            rows.value = rows.value + (entity.uid to entity)
        }
        override suspend fun upsertAll(entities: List<OfficePatternEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(uid: String) {
            rows.value = rows.value - uid
        }
        override suspend fun deleteAll(uids: List<String>) = uids.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String) =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.uid }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    private class FakeExceptionDao : OfficeExceptionDao {
        val rows = MutableStateFlow<Map<String, OfficeExceptionEntity>>(emptyMap())
        override fun observeAll(): Flow<List<OfficeExceptionEntity>> = rows.map { it.values.toList() }
        override suspend fun get(id: String) = rows.value[id]
        override suspend fun upsert(entity: OfficeExceptionEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<OfficeExceptionEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String) =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.id }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    private class FakeHolidayDao : HolidayDao {
        val rows = MutableStateFlow<Map<String, HolidayEntity>>(emptyMap())
        override fun observeAll(): Flow<List<HolidayEntity>> = rows.map { it.values.toList() }
        override suspend fun get(id: String) = rows.value[id]
        override suspend fun upsert(entity: HolidayEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<HolidayEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String) =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.id }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    private class FakeLeaveDao : LeaveDao {
        val rows = MutableStateFlow<Map<String, LeaveEntity>>(emptyMap())
        override fun observeAll(): Flow<List<LeaveEntity>> = rows.map { it.values.toList() }
        override suspend fun get(id: String) = rows.value[id]
        override suspend fun upsert(entity: LeaveEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<LeaveEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String) =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.id }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    private class FakeScheduleDao : OfficeScheduleDao {
        val rows = MutableStateFlow<Map<String, OfficeScheduleEntity>>(emptyMap())
        override fun observeAll(): Flow<List<OfficeScheduleEntity>> = rows.map { it.values.toList() }
        override suspend fun get(id: String) = rows.value[id]
        override suspend fun upsert(entity: OfficeScheduleEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<OfficeScheduleEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String) =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.id }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    private class FakeAllowanceDao : LeaveAllowanceDao {
        val rows = MutableStateFlow<Map<String, LeaveAllowanceEntity>>(emptyMap())
        override fun observeAll(): Flow<List<LeaveAllowanceEntity>> = rows.map { it.values.toList() }
        override suspend fun get(id: String) = rows.value[id]
        override suspend fun upsert(entity: LeaveAllowanceEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<LeaveAllowanceEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String) =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.id }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    private class FakeRemote : OfficeRemote {
        val scheduleCreates = mutableListOf<OfficeScheduleEntity>()
        val scheduleUpdates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val scheduleDeletes = mutableListOf<String>()
        val allowanceCreates = mutableListOf<LeaveAllowanceEntity>()
        val allowanceUpdates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val patternCreates = mutableListOf<OfficePatternEntity>()
        val patternUpdates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val exceptionCreates = mutableListOf<OfficeExceptionEntity>()
        val exceptionUpdates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val exceptionDeletes = mutableListOf<String>()
        val holidayCreates = mutableListOf<HolidayEntity>()
        val holidayUpdates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val holidayDeletes = mutableListOf<String>()
        val leaveCreates = mutableListOf<LeaveEntity>()
        val leaveUpdates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val leaveDeletes = mutableListOf<String>()
        private fun write() = RemoteWrite { }

        override fun createPattern(space: ActiveSpace, entity: OfficePatternEntity) = write().also { patternCreates += entity }
        override fun updatePattern(space: ActiveSpace, uid: String, changes: Map<String, Any?>) =
            write().also { patternUpdates += uid to changes }
        override fun createException(space: ActiveSpace, entity: OfficeExceptionEntity) = write().also { exceptionCreates += entity }
        override fun updateException(space: ActiveSpace, id: String, changes: Map<String, Any?>) =
            write().also { exceptionUpdates += id to changes }
        override fun deleteException(space: ActiveSpace, id: String) = write().also { exceptionDeletes += id }
        override fun createHoliday(space: ActiveSpace, entity: HolidayEntity) = write().also { holidayCreates += entity }
        override fun updateHoliday(space: ActiveSpace, id: String, changes: Map<String, Any?>) =
            write().also { holidayUpdates += id to changes }
        override fun deleteHoliday(space: ActiveSpace, id: String) = write().also { holidayDeletes += id }
        override fun createLeave(space: ActiveSpace, entity: LeaveEntity) = write().also { leaveCreates += entity }
        override fun updateLeave(space: ActiveSpace, id: String, changes: Map<String, Any?>) =
            write().also { leaveUpdates += id to changes }
        override fun deleteLeave(space: ActiveSpace, id: String) = write().also { leaveDeletes += id }
        override fun createSchedule(space: ActiveSpace, entity: OfficeScheduleEntity) = write().also { scheduleCreates += entity }
        override fun updateSchedule(space: ActiveSpace, id: String, changes: Map<String, Any?>) =
            write().also { scheduleUpdates += id to changes }
        override fun deleteSchedule(space: ActiveSpace, id: String) = write().also { scheduleDeletes += id }
        override fun createAllowance(space: ActiveSpace, entity: LeaveAllowanceEntity) = write().also { allowanceCreates += entity }
        override fun updateAllowance(space: ActiveSpace, id: String, changes: Map<String, Any?>) =
            write().also { allowanceUpdates += id to changes }
    }

    private class FakeReporter : SyncReporter {
        override fun reportWriteFailure(error: Throwable) = Unit
        override fun reportListenerFailure(error: Throwable) = Unit
        override fun reportUnreadable(count: Int) = Unit
        override fun listenerRecovered() = Unit
    }

    private val now = Instant.parse("2027-01-01T08:00:00Z")
    private val space = ActiveSpace("couple1", "alice")
    private val patterns = FakePatternDao()
    private val exceptions = FakeExceptionDao()
    private val holidays = FakeHolidayDao()
    private val leaves = FakeLeaveDao()
    private val allowances = FakeAllowanceDao()
    private val schedules = FakeScheduleDao()
    private val remote = FakeRemote()
    private val holder = ActiveSpaceHolder().also { it.set(space) }

    private fun TestScope.repo() = OfficeRepositoryImpl(
        patterns, exceptions, holidays, leaves, allowances, schedules, remote, holder, WriteTracker(FakeReporter(), backgroundScope),
        Clock.fixed(now, ZoneId.of("UTC")),
    )

    private val weekdays = DayOfWeek.entries.associateWith {
        if (it == DayOfWeek.SATURDAY || it == DayOfWeek.SUNDAY) WorkMode.OFF else WorkMode.OFFICE
    }
    private val d = LocalDate.of(2027, 3, 10)

    private fun leaveEdit(start: LocalDate, end: LocalDate, kind: LeaveKind = LeaveKind.ANNUAL) =
        LeaveEdit(start, end, kind, " trip ")

    // ---- pattern -------------------------------------------------------------------------------------------

    @Test
    fun savePattern_firstTimeCreates_thenSendsOnlyChangedDays_thenNothingWhenSame() = runTest {
        val r = repo()
        r.savePattern(weekdays).getOrThrow()
        val saved = patterns.rows.value.getValue("alice")
        assertEquals("office", saved.mon)
        assertEquals("off", saved.sun)
        assertTrue(saved.pendingSync)
        assertEquals(listOf(saved), remote.patternCreates)

        r.savePattern(weekdays + (DayOfWeek.WEDNESDAY to WorkMode.HOME)).getOrThrow()
        assertEquals(listOf("alice" to mapOf("wed" to "home")), remote.patternUpdates)
        assertEquals("home", patterns.rows.value.getValue("alice").wed)

        r.savePattern(weekdays + (DayOfWeek.WEDNESDAY to WorkMode.HOME)).getOrThrow()
        assertEquals(1, remote.patternUpdates.size)
    }

    @Test
    fun observePatterns_isKeyedByOwner_andSkipsUnreadableRows() = runTest {
        val r = repo()
        r.savePattern(weekdays).getOrThrow()
        patterns.upsert(patterns.rows.value.getValue("alice").copy(uid = "bob", mon = "garbage"))
        val seen = r.observePatterns().first()
        assertEquals(setOf("alice"), seen.keys)
        assertEquals(WorkMode.OFFICE, seen.getValue("alice").modeOn(DayOfWeek.MONDAY))
    }

    // ---- exceptions ------------------------------------------------------------------------------------------

    @Test
    fun setException_usesUidDateId_createsThenUpdatesOnlyChangedFields() = runTest {
        val r = repo()
        r.setException(d, WorkMode.HOME, " plumber ").getOrThrow()
        val id = "alice_2027-03-10"
        assertEquals("plumber", exceptions.rows.value.getValue(id).note)
        assertEquals(1, remote.exceptionCreates.size)

        r.setException(d, WorkMode.OFFICE, "plumber").getOrThrow()
        assertEquals(listOf(id to mapOf("mode" to "office")), remote.exceptionUpdates)

        r.setException(d, WorkMode.OFFICE, "plumber").getOrThrow()
        assertEquals(1, remote.exceptionUpdates.size)
    }

    @Test
    fun setException_rejectsALongNote_andClearIsIdempotent() = runTest {
        val r = repo()
        assertTrue(r.setException(d, WorkMode.HOME, "x".repeat(201)).exceptionOrNull() is OfficeException.InvalidException)
        assertTrue(exceptions.rows.value.isEmpty())

        assertTrue(r.clearException(d).isSuccess)
        assertTrue(remote.exceptionDeletes.isEmpty())

        r.setException(d, WorkMode.HOME, "").getOrThrow()
        r.clearException(d).getOrThrow()
        assertEquals(listOf("alice_2027-03-10"), remote.exceptionDeletes)
        assertTrue(exceptions.rows.value.isEmpty())
    }

    // ---- holidays ----------------------------------------------------------------------------------------------

    @Test
    fun holiday_addUpdateDelete() = runTest {
        val r = repo()
        val id = r.addHoliday(d, " Holi ").getOrThrow()
        assertEquals("Holi", holidays.rows.value.getValue(id).name)
        assertTrue(holidays.rows.value.getValue(id).pendingSync)

        r.updateHoliday(id, d, "Holi").getOrThrow()
        assertTrue(remote.holidayUpdates.isEmpty())

        r.updateHoliday(id, d.plusDays(1), "Holi").getOrThrow()
        assertEquals(listOf(id to mapOf("date" to "2027-03-11")), remote.holidayUpdates)

        r.deleteHoliday(id).getOrThrow()
        assertEquals(listOf(id), remote.holidayDeletes)
        assertTrue(r.deleteHoliday(id).exceptionOrNull() is OfficeException.NotFound)
    }

    @Test
    fun holiday_isOwnedByItsCreator_soTheOtherPartnerCannotChangeOrDeleteIt() = runTest {
        val r = repo()
        // A holiday my partner added (different office): I can see it, not change it.
        val theirs = HolidayEntity(
            id = "h-bob", coupleId = "couple1", date = d.toString(), name = "Ugadi", createdBy = "bob",
            createdAtMs = 1L, updatedAtMs = 1L, pendingSync = false,
        )
        holidays.upsert(theirs)
        assertTrue(r.updateHoliday("h-bob", d, "Mine now").exceptionOrNull() is OfficeException.NotYours)
        assertTrue(r.deleteHoliday("h-bob").exceptionOrNull() is OfficeException.NotYours)
        assertEquals(theirs, holidays.rows.value.getValue("h-bob"))
        assertTrue(remote.holidayUpdates.isEmpty())
        assertTrue(remote.holidayDeletes.isEmpty())
        // ...and my own holiday is created with me as its owner.
        val mine = r.addHoliday(d, "Holi").getOrThrow()
        assertEquals("alice", holidays.rows.value.getValue(mine).createdBy)
    }

    @Test
    fun holiday_validation() = runTest {
        val r = repo()
        val e = r.addHoliday(d, "  ").exceptionOrNull() as OfficeException.InvalidHoliday
        assertEquals(HolidayValidationError.NameEmpty, e.error)
        assertTrue(holidays.rows.value.isEmpty())
    }

    // ---- leave ---------------------------------------------------------------------------------------------------

    @Test
    fun leave_addSavesPendingAndSendsOneWrite() = runTest {
        val id = repo().addLeave(leaveEdit(d, d.plusDays(2), LeaveKind.SICK)).getOrThrow()
        val saved = leaves.rows.value.getValue(id)
        assertEquals("alice", saved.uid)
        assertEquals("sick", saved.kind)
        assertEquals("trip", saved.note)
        assertEquals("2027-03-12", saved.endDate)
        assertTrue(saved.pendingSync)
        assertEquals(listOf(saved), remote.leaveCreates)
    }

    @Test
    fun leave_otherKeepsItsCustomName_otherKindsDropIt() = runTest {
        val r = repo()
        val named = r.addLeave(LeaveEdit(d, d, LeaveKind.OTHER, "", " Study leave ")).getOrThrow()
        assertEquals("Study leave", leaves.rows.value.getValue(named).typeName)

        val casual = r.addLeave(LeaveEdit(d.plusDays(2), d.plusDays(2), LeaveKind.CASUAL, "", "Ignored")).getOrThrow()
        assertEquals("casual", leaves.rows.value.getValue(casual).kind)
        assertEquals("", leaves.rows.value.getValue(casual).typeName)
    }

    @Test
    fun leave_updateSendsTheNameOnlyWhenItChanges() = runTest {
        val r = repo()
        val id = r.addLeave(LeaveEdit(d, d, LeaveKind.OTHER, "", "Study")).getOrThrow()
        remote.leaveUpdates.clear()
        r.updateLeave(id, LeaveEdit(d, d, LeaveKind.OTHER, "", "Study leave")).getOrThrow()
        assertEquals(setOf(LeaveFields.TYPE_NAME), remote.leaveUpdates.single().second.keys)
    }

    @Test
    fun leave_rejectsATooLongCustomName() = runTest {
        val e = repo().addLeave(LeaveEdit(d, d, LeaveKind.OTHER, "", "x".repeat(31))).exceptionOrNull() as OfficeException.InvalidLeave
        assertEquals(LeaveValidationError.TypeNameTooLong, e.error)
        assertTrue(leaves.rows.value.isEmpty())
    }

    @Test
    fun leave_rejectsBadRange_andOverlapOfOwnLeave_butNotThePartners() = runTest {
        val r = repo()
        val bad = r.addLeave(leaveEdit(d, d.minusDays(1))).exceptionOrNull() as OfficeException.InvalidLeave
        assertEquals(LeaveValidationError.EndBeforeStart, bad.error)

        r.addLeave(leaveEdit(d, d.plusDays(4))).getOrThrow()
        assertTrue(r.addLeave(leaveEdit(d.plusDays(4), d.plusDays(6))).exceptionOrNull() is OfficeException.LeaveOverlaps)
        r.addLeave(leaveEdit(d.plusDays(5), d.plusDays(6))).getOrThrow()

        // The partner's leave does not block mine.
        leaves.upsert(leaves.rows.value.values.first().copy(id = "b1", uid = "bob", startDate = "2027-06-01", endDate = "2027-06-05"))
        r.addLeave(leaveEdit(LocalDate.of(2027, 6, 2), LocalDate.of(2027, 6, 3))).getOrThrow()
    }

    @Test
    fun leave_editSendsChangedFields_andDoesNotCountItselfAsAnOverlap() = runTest {
        val r = repo()
        val id = r.addLeave(leaveEdit(d, d.plusDays(2))).getOrThrow()
        r.updateLeave(id, leaveEdit(d, d.plusDays(3))).getOrThrow()
        assertEquals(listOf(id to mapOf("endDate" to "2027-03-13")), remote.leaveUpdates)
        r.updateLeave(id, leaveEdit(d, d.plusDays(3))).getOrThrow()
        assertEquals(1, remote.leaveUpdates.size)
    }

    // ---- quarter schedules -------------------------------------------------------------------------------------------

    private val threeDays = mapOf(
        DayOfWeek.MONDAY to WorkMode.OFFICE, DayOfWeek.TUESDAY to WorkMode.OFFICE, DayOfWeek.WEDNESDAY to WorkMode.OFFICE,
        DayOfWeek.THURSDAY to WorkMode.HOME, DayOfWeek.FRIDAY to WorkMode.HOME,
        DayOfWeek.SATURDAY to WorkMode.OFF, DayOfWeek.SUNDAY to WorkMode.OFF,
    )
    private val twoDays = threeDays + (DayOfWeek.WEDNESDAY to WorkMode.HOME)
    private val quarterStart = LocalDate.of(2027, 4, 1)
    private fun scheduleEdit(start: LocalDate = quarterStart, anchor: Int = 0, weeks: List<Map<DayOfWeek, WorkMode>> = listOf(threeDays, twoDays)) =
        PatternPeriodEdit(start, weeks, anchor)

    @Test
    fun schedule_firstSaveCreates_thenSendsOnlyTheChangedFields_thenNothingWhenSame() = runTest {
        val r = repo()
        r.saveSchedule(scheduleEdit()).getOrThrow()
        val created = schedules.rows.value.getValue("alice_2027-04-01")
        assertEquals(2, created.repeatWeeks)
        assertEquals("ooohhxx", created.w1) // Mon-Wed office, Thu-Fri home, weekend off
        assertEquals("oohhhxx", created.w2) // the second week has Wednesday at home
        assertEquals("xxxxxxx", created.w3) // weeks past the repeat are stored as all off
        assertTrue(created.pendingSync)
        assertEquals(listOf(created), remote.scheduleCreates)

        r.saveSchedule(scheduleEdit(), replacing = quarterStart).getOrThrow()
        assertTrue(remote.scheduleUpdates.isEmpty())

        r.saveSchedule(scheduleEdit(anchor = 1), replacing = quarterStart).getOrThrow()
        assertEquals(listOf("alice_2027-04-01" to mapOf("anchor" to 1)), remote.scheduleUpdates)
    }

    @Test
    fun schedule_changingTheRepeatSendsTheRepeatAndTheWeeksThatChanged() = runTest {
        val r = repo()
        r.saveSchedule(scheduleEdit(weeks = listOf(threeDays))).getOrThrow()
        r.saveSchedule(scheduleEdit(weeks = listOf(threeDays, twoDays, twoDays)), replacing = quarterStart).getOrThrow()
        assertEquals(mapOf("repeat" to 3, "w2" to "oohhhxx", "w3" to "oohhhxx"), remote.scheduleUpdates.single().second)
    }

    @Test
    fun schedule_aSecondOneOnTheSameStartDateIsRefused_soNothingIsReplacedByAccident() = runTest {
        val r = repo()
        r.saveSchedule(scheduleEdit()).getOrThrow()
        assertTrue(r.saveSchedule(scheduleEdit(anchor = 1)).exceptionOrNull() is OfficeException.ScheduleStartTaken)
        assertEquals(0, schedules.rows.value.getValue("alice_2027-04-01").anchorWeek)
        // ...and so is moving a different schedule onto it.
        val july = LocalDate.of(2027, 7, 1)
        r.saveSchedule(scheduleEdit(start = july)).getOrThrow()
        assertTrue(r.saveSchedule(scheduleEdit(start = quarterStart), replacing = july).exceptionOrNull() is OfficeException.ScheduleStartTaken)
        assertEquals(2, schedules.rows.value.size)
    }

    @Test
    fun schedule_movingItToANewStartDateCreatesTheNewOneAndRemovesTheOld() = runTest {
        val r = repo()
        r.saveSchedule(scheduleEdit()).getOrThrow()
        r.saveSchedule(scheduleEdit(start = LocalDate.of(2027, 4, 5)), replacing = quarterStart).getOrThrow()
        assertEquals(setOf("alice_2027-04-05"), schedules.rows.value.keys)
        assertEquals(listOf("alice_2027-04-01"), remote.scheduleDeletes)
        assertEquals(2, remote.scheduleCreates.size)
    }

    @Test
    fun schedule_deleteRemovesMyOwn_andAMissingOneIsNotFound() = runTest {
        val r = repo()
        r.saveSchedule(scheduleEdit()).getOrThrow()
        r.deleteSchedule(quarterStart).getOrThrow()
        assertTrue(schedules.rows.value.isEmpty())
        assertEquals(listOf("alice_2027-04-01"), remote.scheduleDeletes)
        assertTrue(r.deleteSchedule(quarterStart).exceptionOrNull() is OfficeException.NotFound)
    }

    @Test
    fun schedule_rejectsAnEmptyOrTooLongRepeatAndABadAnchor_andWritesNothing() = runTest {
        val r = repo()
        suspend fun errorOf(edit: PatternPeriodEdit) = (r.saveSchedule(edit).exceptionOrNull() as OfficeException.InvalidPeriod).error
        assertEquals(PeriodValidationError.BadRepeat, errorOf(scheduleEdit(weeks = emptyList())))
        assertEquals(PeriodValidationError.BadRepeat, errorOf(scheduleEdit(weeks = List(5) { threeDays })))
        assertEquals(PeriodValidationError.BadAnchor, errorOf(scheduleEdit(anchor = 2)))
        assertEquals(PeriodValidationError.BadAnchor, errorOf(scheduleEdit(anchor = -1)))
        assertEquals(PeriodValidationError.IncompleteWeek, errorOf(scheduleEdit(weeks = listOf(threeDays - DayOfWeek.SUNDAY))))
        assertTrue(schedules.rows.value.isEmpty())
        assertTrue(remote.scheduleCreates.isEmpty())
    }

    // ---- half days and the yearly allowance ----------------------------------------------------------------------

    @Test
    fun leave_halfDayIsStoredAsOneDayWithItsPart() = runTest {
        val id = repo().addLeave(LeaveEdit(d, d, LeaveKind.CASUAL, "", "", LeavePart.SECOND_HALF)).getOrThrow()
        assertEquals("second", leaves.rows.value.getValue(id).part)
        assertEquals("second", remote.leaveCreates.single().part)
    }

    @Test
    fun leave_aHalfDayMustBeASingleDay() = runTest {
        val e = repo().addLeave(LeaveEdit(d, d.plusDays(1), LeaveKind.ANNUAL, "", "", LeavePart.FIRST_HALF)).exceptionOrNull() as OfficeException.InvalidLeave
        assertEquals(LeaveValidationError.HalfDayNeedsOneDay, e.error)
        assertTrue(leaves.rows.value.isEmpty())
    }

    @Test
    fun leave_twoDifferentHalvesOfTheSameDayAreAllowed_butNotTheSameHalfOrAWholeDay() = runTest {
        val r = repo()
        r.addLeave(LeaveEdit(d, d, LeaveKind.ANNUAL, "", "", LeavePart.FIRST_HALF)).getOrThrow()
        r.addLeave(LeaveEdit(d, d, LeaveKind.SICK, "", "", LeavePart.SECOND_HALF)).getOrThrow()
        assertTrue(r.addLeave(LeaveEdit(d, d, LeaveKind.ANNUAL, "", "", LeavePart.FIRST_HALF)).exceptionOrNull() is OfficeException.LeaveOverlaps)
        assertTrue(r.addLeave(leaveEdit(d, d)).exceptionOrNull() is OfficeException.LeaveOverlaps)
    }

    @Test
    fun leave_changingAFullDayIntoAHalfDaySendsOnlyThePart() = runTest {
        val r = repo()
        val id = r.addLeave(leaveEdit(d, d)).getOrThrow()
        r.updateLeave(id, LeaveEdit(d, d, LeaveKind.ANNUAL, " trip ", "", LeavePart.FIRST_HALF)).getOrThrow()
        assertEquals(listOf(id to mapOf("part" to "first")), remote.leaveUpdates)
    }

    private fun allowanceEdit(annual: Int = 1800, earned: List<Int> = List(12) { 0 }) = LeaveAllowanceEdit(
        enabled = setOf(LeaveKind.ANNUAL, LeaveKind.EARNED),
        allowed = mapOf(LeaveKind.ANNUAL to annual),
        earnedByMonth = earned,
    )

    @Test
    fun allowance_firstSaveCreates_thenSendsOnlyTheChangedFields_thenNothingWhenSame() = runTest {
        val r = repo()
        r.saveAllowance(2027, allowanceEdit()).getOrThrow()
        val created = allowances.rows.value.getValue("alice_2027")
        assertTrue(created.pendingSync)
        assertEquals(1800, created.annual)
        assertTrue(created.onEarned)
        assertFalse(created.onCasual)
        assertEquals(listOf(created), remote.allowanceCreates)

        r.saveAllowance(2027, allowanceEdit()).getOrThrow()
        assertTrue(remote.allowanceUpdates.isEmpty())

        r.saveAllowance(2027, allowanceEdit(annual = 2000, earned = List(12) { if (it == 2) 125 else 0 })).getOrThrow()
        assertEquals(
            listOf("alice_2027" to mapOf("annual" to 2000, "earned03" to 125)),
            remote.allowanceUpdates,
        )
    }

    @Test
    fun allowance_isWrittenAsTheSignedInPerson_forTheYearGiven() = runTest {
        val r = repo()
        r.saveAllowance(2028, allowanceEdit()).getOrThrow()
        val saved = allowances.rows.value.getValue("alice_2028")
        assertEquals("alice", saved.uid)
        assertEquals(2028, saved.year)
        assertEquals(1, allowances.rows.value.size)
    }

    @Test
    fun allowance_rejectsNegativeTooBigAndWrongMonthCount_andWritesNothing() = runTest {
        val r = repo()
        val negative = r.saveAllowance(2027, allowanceEdit(annual = -1)).exceptionOrNull() as OfficeException.InvalidAllowance
        assertEquals(AllowanceValidationError.NegativeOrTooBig, negative.error)
        val tooBig = r.saveAllowance(2027, allowanceEdit(earned = List(12) { 100_000 })).exceptionOrNull() as OfficeException.InvalidAllowance
        assertEquals(AllowanceValidationError.NegativeOrTooBig, tooBig.error)
        val months = r.saveAllowance(2027, allowanceEdit(earned = List(11) { 0 })).exceptionOrNull() as OfficeException.InvalidAllowance
        assertEquals(AllowanceValidationError.WrongMonthCount, months.error)
        assertTrue(allowances.rows.value.isEmpty())
        assertTrue(remote.allowanceCreates.isEmpty())
    }

    @Test
    fun leave_partnersLeaveCannotBeChangedOrDeleted() = runTest {
        val r = repo()
        val mine = r.addLeave(leaveEdit(d, d)).getOrThrow()
        leaves.upsert(leaves.rows.value.getValue(mine).copy(id = "b1", uid = "bob"))

        assertTrue(r.updateLeave("b1", leaveEdit(d, d.plusDays(1))).exceptionOrNull() is OfficeException.NotYours)
        assertTrue(r.deleteLeave("b1").exceptionOrNull() is OfficeException.NotYours)
        assertTrue(remote.leaveUpdates.isEmpty())
        assertTrue(remote.leaveDeletes.isEmpty())

        r.deleteLeave(mine).getOrThrow()
        assertEquals(listOf(mine), remote.leaveDeletes)
        assertTrue(r.deleteLeave(mine).exceptionOrNull() is OfficeException.NotFound)
    }

    @Test
    fun withoutAnActiveSpace_everyWriteFailsCleanly() = runTest {
        val r = repo()
        holder.set(null)
        assertTrue(r.savePattern(weekdays).exceptionOrNull() is OfficeException.NoActiveSpace)
        assertTrue(r.setException(d, WorkMode.HOME, "").exceptionOrNull() is OfficeException.NoActiveSpace)
        assertTrue(r.clearException(d).exceptionOrNull() is OfficeException.NoActiveSpace)
        assertTrue(r.addHoliday(d, "x").exceptionOrNull() is OfficeException.NoActiveSpace)
        assertTrue(r.addLeave(leaveEdit(d, d)).exceptionOrNull() is OfficeException.NoActiveSpace)
        assertTrue(r.saveAllowance(2027, allowanceEdit()).exceptionOrNull() is OfficeException.NoActiveSpace)
        assertTrue(r.saveSchedule(scheduleEdit()).exceptionOrNull() is OfficeException.NoActiveSpace)
        assertTrue(r.deleteSchedule(quarterStart).exceptionOrNull() is OfficeException.NoActiveSpace)
        assertFalse(patterns.rows.value.isNotEmpty() || exceptions.rows.value.isNotEmpty() || holidays.rows.value.isNotEmpty())
    }
}
