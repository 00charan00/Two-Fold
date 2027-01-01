package com.twofold.app.domain

import com.twofold.app.domain.model.DayException
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.PatternPeriod
import com.twofold.app.domain.model.WorkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

class OfficeChangeDetectorTest {
    // 2027-03-01 is a Monday.
    private val today = LocalDate.of(2027, 3, 1)
    private val tomorrow = today.plusDays(1)

    private fun board(
        exceptions: List<DayException> = emptyList(),
        holidays: List<Holiday> = emptyList(),
        leaves: List<Leave> = emptyList(),
        bobPeriod: PatternPeriod? = weeklyPeriod("bob"),
    ): OfficeBoard {
        val periods = listOfNotNull(weeklyPeriod("alice"), bobPeriod)
        return OfficeBoard("alice", "bob", "Alice", "Bob", exceptions, holidays, leaves, periods = periods)
    }

    private fun exception(uid: String, date: LocalDate, mode: WorkMode, note: String = "") =
        DayException(uid, date, mode, note, Instant.EPOCH, false)

    private fun leave(uid: String, start: LocalDate, end: LocalDate = start, id: String = "l-$uid-$start", kind: LeaveKind = LeaveKind.ANNUAL) =
        Leave(id, uid, start, end, kind, "", Instant.EPOCH, Instant.EPOCH, false)

    private fun holiday(id: String, date: LocalDate, by: String = "bob", name: String = "Holi") =
        Holiday(id, date, name, by, Instant.EPOCH, false)

    /** The picture of [board] as this phone would have stored it. */
    private fun snapshot(board: OfficeBoard) = OfficeChangeDetector.snapshotOf(board, today)

    private fun detect(previous: OfficeBoard?, now: OfficeBoard, day: LocalDate = today) =
        OfficeChangeDetector.detect(previous?.let { OfficeChangeDetector.snapshotOf(it, day) }, now, day)

    // ---- first look and no change -----------------------------------------------------------------------------

    @Test
    fun theFirstLook_reportsNothing_butRemembersThePicture() {
        val report = OfficeChangeDetector.detect(null, board(exceptions = listOf(exception("bob", tomorrow, WorkMode.HOME))), today)
        assertTrue(report.changes.isEmpty())
        assertTrue("exc|$tomorrow" in report.snapshot)
    }

    @Test
    fun nothingChanged_reportsNothing() {
        val b = board(exceptions = listOf(exception("bob", tomorrow, WorkMode.HOME)), leaves = listOf(leave("bob", tomorrow)))
        assertTrue(detect(b, b).changes.isEmpty())
    }

    // ---- one-day changes ----------------------------------------------------------------------------------------

    @Test
    fun aNewOneDayChange_isReportedAsAdded_withItsMode() {
        val change = detect(board(), board(exceptions = listOf(exception("bob", tomorrow, WorkMode.HOME)))).changes.single()
        assertEquals(ChangeTopic.DAY, change.topic)
        assertEquals(ChangeAction.ADDED, change.action)
        assertEquals(tomorrow, change.date)
        assertEquals(WorkMode.HOME, change.mode)
    }

    @Test
    fun anEditedOneDayChange_isReportedAsChanged_withTheNewMode() {
        val before = board(exceptions = listOf(exception("bob", tomorrow, WorkMode.HOME)))
        val after = board(exceptions = listOf(exception("bob", tomorrow, WorkMode.OFF)))
        val change = detect(before, after).changes.single()
        assertEquals(ChangeAction.CHANGED, change.action)
        assertEquals(WorkMode.OFF, change.mode)
    }

    @Test
    fun aChangedNote_countsAsAChange() {
        val before = board(exceptions = listOf(exception("bob", tomorrow, WorkMode.HOME, "dentist")))
        val after = board(exceptions = listOf(exception("bob", tomorrow, WorkMode.HOME, "plumber")))
        assertEquals(ChangeAction.CHANGED, detect(before, after).changes.single().action)
    }

    @Test
    fun aRemovedOneDayChange_isReportedAsRemoved() {
        val before = board(exceptions = listOf(exception("bob", tomorrow, WorkMode.HOME)))
        val change = detect(before, board()).changes.single()
        assertEquals(ChangeAction.REMOVED, change.action)
        assertEquals(ChangeTopic.DAY, change.topic)
    }

    @Test
    fun myOwnOneDayChanges_areNeverReported() {
        val mine = board(exceptions = listOf(exception("alice", tomorrow, WorkMode.HOME)))
        assertTrue(detect(board(), mine).changes.isEmpty())
    }

    @Test
    fun aDayThatHasPassed_droppingOffThePicture_isNotAChange() {
        val before = board(exceptions = listOf(exception("bob", today, WorkMode.HOME)))
        // A day later, today's change is in the past and no longer part of the picture.
        val report = OfficeChangeDetector.detect(snapshot(before), before, today.plusDays(1))
        assertTrue(report.changes.isEmpty())
    }

    @Test
    fun aChangeInThePast_isNeverReportedAsNew() {
        val past = board(exceptions = listOf(exception("bob", today.minusDays(3), WorkMode.HOME)))
        assertTrue(detect(board(), past).changes.isEmpty())
    }

    // ---- leave ------------------------------------------------------------------------------------------------------

    @Test
    fun newLeave_isReported_withItsDatesAndKind() {
        val l = leave("bob", tomorrow, tomorrow.plusDays(2), kind = LeaveKind.SICK)
        val change = detect(board(), board(leaves = listOf(l))).changes.single()
        assertEquals(ChangeTopic.LEAVE, change.topic)
        assertEquals(ChangeAction.ADDED, change.action)
        assertEquals(tomorrow, change.date)
        assertEquals(tomorrow.plusDays(2), change.endDate)
        assertEquals(LeaveKind.SICK, change.leaveKind)
    }

    @Test
    fun movedLeave_isReportedAsChanged_notAsAddedAndRemoved() {
        val before = board(leaves = listOf(leave("bob", tomorrow, id = "L")))
        val after = board(leaves = listOf(leave("bob", tomorrow.plusDays(5), id = "L")))
        val changes = detect(before, after).changes
        assertEquals(1, changes.size)
        assertEquals(ChangeAction.CHANGED, changes.single().action)
    }

    @Test
    fun cancelledLeave_isReported_evenWhenItAlreadyStarted() {
        val running = leave("bob", today.minusDays(1), today.plusDays(3), id = "L")
        val change = detect(board(leaves = listOf(running)), board()).changes.single()
        assertEquals(ChangeAction.REMOVED, change.action)
        assertEquals(ChangeTopic.LEAVE, change.topic)
    }

    @Test
    fun leaveThatSimplyEnded_isNotReportedAsCancelled() {
        val ended = board(leaves = listOf(leave("bob", today, today.plusDays(1), id = "L")))
        val report = OfficeChangeDetector.detect(snapshot(ended), ended, today.plusDays(3))
        assertTrue(report.changes.isEmpty())
    }

    @Test
    fun myOwnLeave_isNeverReported() {
        assertTrue(detect(board(), board(leaves = listOf(leave("alice", tomorrow)))).changes.isEmpty())
    }

    // ---- schedule ---------------------------------------------------------------------------------------------------

    private val allHome = DayOfWeek.entries.associateWith { WorkMode.HOME }

    @Test
    fun aChangedSchedule_isReported() {
        val change = detect(board(), board(bobPeriod = weeklyPeriod("bob", allHome))).changes.single()
        assertEquals(ChangeTopic.USUAL_WEEK, change.topic)
    }

    @Test
    fun aChangedEndDate_isReported() {
        val shorter = weeklyPeriod("bob").copy(endDate = LocalDate.of(2030, 1, 1))
        assertEquals(ChangeTopic.USUAL_WEEK, detect(board(), board(bobPeriod = shorter)).changes.single().topic)
    }

    @Test
    fun aScheduleAddedForTheFirstTime_isReportedAsAdded() {
        val change = detect(board(bobPeriod = null), board()).changes.single()
        assertEquals(ChangeTopic.USUAL_WEEK, change.topic)
        assertEquals(ChangeAction.ADDED, change.action)
    }

    @Test
    fun myOwnSchedule_isNotPartOfThePartnersPicture() {
        val changedMine = OfficeBoard(
            "alice", "bob", "Alice", "Bob", emptyList(), emptyList(), emptyList(),
            periods = listOf(weeklyPeriod("alice", allHome), weeklyPeriod("bob")),
        )
        assertTrue(detect(board(), changedMine).changes.isEmpty())
    }

    @Test
    fun theOldUsualWeekEntryInAStoredPicture_disappearingIsNotAChange() {
        // A phone that still remembers the removed "usual week" must not announce that it vanished.
        val stored = snapshot(board()) + (
            "week" to ChangeEntry("week", "OFFICE", null, ScheduleChange(ChangeTopic.USUAL_WEEK, ChangeAction.CHANGED, null, ""))
            )
        assertTrue(OfficeChangeDetector.detect(stored, board(), today).changes.isEmpty())
    }

    // ---- holidays ---------------------------------------------------------------------------------------------------

    @Test
    fun aHolidayThePartnerAdds_isReported_butMyOwnIsNot() {
        val theirs = detect(board(), board(holidays = listOf(holiday("h1", tomorrow, by = "bob")))).changes.single()
        assertEquals(ChangeTopic.HOLIDAY, theirs.topic)
        assertEquals("Holi", theirs.detail)
        assertTrue(detect(board(), board(holidays = listOf(holiday("h2", tomorrow, by = "alice")))).changes.isEmpty())
    }

    @Test
    fun aRenamedHoliday_isReportedAsChanged_andADeletedOneAsRemoved() {
        val before = board(holidays = listOf(holiday("h1", tomorrow, name = "Holi")))
        val renamed = board(holidays = listOf(holiday("h1", tomorrow, name = "Festival")))
        assertEquals(ChangeAction.CHANGED, detect(before, renamed).changes.single().action)
        assertEquals(ChangeAction.REMOVED, detect(before, board()).changes.single().action)
    }

    // ---- ordering and several changes ----------------------------------------------------------------------------------

    @Test
    fun severalChanges_comeOutUsualWeekFirst_thenByDate() {
        val later = tomorrow.plusDays(4)
        val after = board(
            exceptions = listOf(exception("bob", later, WorkMode.HOME), exception("bob", tomorrow, WorkMode.OFF)),
            bobPeriod = weeklyPeriod("bob", allHome),
        )
        val changes = detect(board(), after).changes
        assertEquals(listOf(ChangeTopic.USUAL_WEEK, ChangeTopic.DAY, ChangeTopic.DAY), changes.map { it.topic })
        assertEquals(listOf(null, tomorrow, later), changes.map { it.date })
    }

    @Test
    fun theSnapshotItReturns_isTheCurrentPicture_soTheSameChangeIsNotReportedTwice() {
        val after = board(exceptions = listOf(exception("bob", tomorrow, WorkMode.HOME)))
        val first = OfficeChangeDetector.detect(snapshot(board()), after, today)
        assertEquals(1, first.changes.size)
        assertTrue(OfficeChangeDetector.detect(first.snapshot, after, today).changes.isEmpty())
        assertNotNull(first.snapshot["exc|$tomorrow"])
    }
}
