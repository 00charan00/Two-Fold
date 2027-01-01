package com.twofold.app.domain

import com.twofold.app.domain.model.DayException
import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.OfficeLogic
import com.twofold.app.domain.model.WorkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class OfficeReminderPlannerTest {
    private val utc: ZoneId = ZoneOffset.UTC

    // 2027-03-01 is a Monday; the default pattern is Mon-Fri office, Sat/Sun off.
    private val mon = LocalDate.of(2027, 3, 1)
    private val tue = mon.plusDays(1)
    private val wed = mon.plusDays(2)

    private fun at(text: String): Instant = Instant.parse(text)

    private fun board(
        me: String? = "me",
        exceptions: List<DayException> = emptyList(),
        holidays: List<Holiday> = emptyList(),
        leaves: List<Leave> = emptyList(),
        partnerPattern: Boolean = true,
    ): OfficeBoard {
        val patterns = buildMap {
            put("me", OfficeLogic.defaultPattern("me"))
            if (partnerPattern) put("bob", OfficeLogic.defaultPattern("bob"))
        }
        return OfficeBoard(me, "bob", "Me", "Bob", patterns, exceptions, holidays, leaves)
    }

    private fun leave(
        start: LocalDate,
        end: LocalDate = start,
        uid: String = "me",
        createdAt: Instant = Instant.EPOCH,
    ) = Leave("l-$uid-$start", uid, start, end, LeaveKind.ANNUAL, "", createdAt, createdAt, false)

    private val leaveOnly = OfficeReminderSettings(leaveReminders = true, morningReminder = false, holidayReminders = false)
    private val morningOnly = OfficeReminderSettings(leaveReminders = false, morningReminder = true, holidayReminders = false) // 08:00
    private val holidayOnly = OfficeReminderSettings(leaveReminders = false, morningReminder = false, holidayReminders = true)

    private fun holiday(date: LocalDate, id: String = "h-$date", updatedAt: Instant = Instant.EPOCH) =
        Holiday(id, date, "Holi", "bob", updatedAt, false)

    private fun plan(
        board: OfficeBoard,
        settings: OfficeReminderSettings,
        now: String,
        notified: Set<String> = emptySet(),
    ) = OfficeReminderPlanner.plan(board, settings, at(now), utc, notified)

    // ---- switches --------------------------------------------------------------------------------------------

    @Test
    fun nothingEnabled_meansNothingDueAndNoAlarm() {
        val b = board(leaves = listOf(leave(wed)))
        val noneOn = OfficeReminderSettings(leaveReminders = false, morningReminder = false, holidayReminders = false)
        val result = plan(b, noneOn, "2027-03-02T18:30:00Z")
        assertTrue(result.due.isEmpty())
        assertNull(result.nextWakeUp)
    }

    @Test
    fun settings_areNormalisedIntoAValidMinuteOfDay() {
        assertEquals(0, OfficeReminderSettings(morningMinuteOfDay = -5).normalized().morningMinuteOfDay)
        assertEquals(1439, OfficeReminderSettings(morningMinuteOfDay = 5000).normalized().morningMinuteOfDay)
    }

    @Test
    fun withoutKnowingWhoIAm_nothingIsDue() {
        val result = plan(board(me = null, leaves = listOf(leave(wed))), leaveOnly, "2027-03-02T18:30:00Z")
        assertTrue(result.due.isEmpty())
        assertTrue(result.nextWakeUp != null)
    }

    // ---- leave starts tomorrow -----------------------------------------------------------------------------------

    @Test
    fun leave_isArmedForSixPmTheEveningBefore() {
        val result = plan(board(leaves = listOf(leave(wed))), leaveOnly, "2027-03-01T10:00:00Z")
        assertTrue(result.due.isEmpty())
        assertEquals(at("2027-03-02T18:00:00Z"), result.nextWakeUp)
    }

    @Test
    fun leave_isDueOnceTheEveningBeforeHasCome() {
        val l = leave(wed, wed.plusDays(2))
        val result = plan(board(leaves = listOf(l)), leaveOnly, "2027-03-02T18:00:00Z")
        val notice = result.due.single() as OfficeNotice.LeaveTomorrow
        assertEquals(OfficeReminderPlanner.leaveKey(l.id, wed), notice.key)
        assertEquals(wed, notice.start)
        assertEquals(wed.plusDays(2), notice.end)
    }

    @Test
    fun leave_missedEveningIsStillShownLaterThatNight() {
        val result = plan(board(leaves = listOf(leave(wed))), leaveOnly, "2027-03-02T23:30:00Z")
        assertEquals(1, result.due.size)
    }

    @Test
    fun leave_isShownOnlyOnce() {
        val l = leave(wed)
        val key = OfficeReminderPlanner.leaveKey(l.id, wed)
        val result = plan(board(leaves = listOf(l)), leaveOnly, "2027-03-02T19:00:00Z", notified = setOf(key))
        assertTrue(result.due.isEmpty())
    }

    @Test
    fun leave_movedToAnotherDateIsAnnouncedAgain() {
        val moved = leave(wed.plusDays(1)).copy(id = "l-me-$wed") // same leave id, new start date
        val oldKey = OfficeReminderPlanner.leaveKey(moved.id, wed)
        val result = plan(board(leaves = listOf(moved)), leaveOnly, "2027-03-03T18:30:00Z", notified = setOf(oldKey))
        assertEquals(1, result.due.size)
    }

    @Test
    fun leave_justAddedAfterTheNoticeTimeIsNotAnnounced() {
        val l = leave(wed, createdAt = at("2027-03-02T20:00:00Z"))
        val result = plan(board(leaves = listOf(l)), leaveOnly, "2027-03-02T20:05:00Z")
        assertTrue(result.due.isEmpty())
    }

    @Test
    fun leave_thatHasAlreadyStartedIsNotAnnounced() {
        val result = plan(board(leaves = listOf(leave(mon, wed))), leaveOnly, "2027-03-01T18:30:00Z")
        assertTrue(result.due.isEmpty())
    }

    @Test
    fun leave_ofThePartnerIsAnnouncedWithTheirName() {
        val result = plan(board(leaves = listOf(leave(wed, uid = "bob"))), leaveOnly, "2027-03-02T18:30:00Z")
        val notice = result.due.single() as OfficeNotice.LeaveTomorrow
        assertEquals("Bob", notice.ownerName)
    }

    @Test
    fun leave_ofMineHasNoOwnerName() {
        val result = plan(board(leaves = listOf(leave(wed))), leaveOnly, "2027-03-02T18:30:00Z")
        assertNull((result.due.single() as OfficeNotice.LeaveTomorrow).ownerName)
    }

    @Test
    fun leave_ofBothPartnersStartingTogether_givesTwoNotices() {
        val b = board(leaves = listOf(leave(wed), leave(wed, uid = "bob")))
        assertEquals(2, plan(b, leaveOnly, "2027-03-02T18:30:00Z").due.size)
    }

    @Test
    fun leave_ofThePartnerAddedAfterTheNoticeTime_isNotAnnounced() {
        val late = leave(wed, uid = "bob", createdAt = at("2027-03-02T20:00:00Z"))
        assertTrue(plan(board(leaves = listOf(late)), leaveOnly, "2027-03-02T20:05:00Z").due.isEmpty())
    }

    // ---- holiday tomorrow ---------------------------------------------------------------------------------------

    @Test
    fun holiday_isArmedForSixPmTheEveningBefore_andDueOnceItHasCome() {
        val b = board(holidays = listOf(holiday(wed)))
        val before = plan(b, holidayOnly, "2027-03-01T10:00:00Z")
        assertTrue(before.due.isEmpty())
        assertEquals(at("2027-03-02T18:00:00Z"), before.nextWakeUp)

        val result = plan(b, holidayOnly, "2027-03-02T18:30:00Z")
        val notice = result.due.single() as OfficeNotice.HolidayTomorrow
        assertEquals(wed, notice.date)
        assertEquals("Holi", notice.name)
    }

    @Test
    fun holiday_ofMineIsNotNamed_andThePartnersIsNamedAfterThem() {
        // You work at different offices, so each of you is told about your own holidays, and about your partner's by name.
        val mine = Holiday("h-me", wed, "Diwali", "me", Instant.EPOCH, false)
        val theirs = Holiday("h-bob", wed, "Ugadi", "bob", Instant.EPOCH, false)
        val due = plan(board(holidays = listOf(mine, theirs)), holidayOnly, "2027-03-02T18:30:00Z").due
            .filterIsInstance<OfficeNotice.HolidayTomorrow>().associateBy { it.name }
        assertEquals(2, due.size)
        assertNull(due.getValue("Diwali").ownerName)
        assertEquals("Bob", due.getValue("Ugadi").ownerName)
    }

    @Test
    fun holiday_isShownOnlyOnce_andNotWhenItHasStartedOrWasAddedLate() {
        val h = holiday(wed)
        val shown = setOf(OfficeReminderPlanner.holidayKey(h.id, wed))
        assertTrue(plan(board(holidays = listOf(h)), holidayOnly, "2027-03-02T19:00:00Z", notified = shown).due.isEmpty())
        // The holiday day itself, and later, is not "tomorrow".
        assertTrue(plan(board(holidays = listOf(h)), holidayOnly, "2027-03-03T09:00:00Z").due.isEmpty())
        val late = holiday(wed, updatedAt = at("2027-03-02T20:00:00Z"))
        assertTrue(plan(board(holidays = listOf(late)), holidayOnly, "2027-03-02T20:05:00Z").due.isEmpty())
    }

    @Test
    fun holiday_switchOff_meansNoNotice() {
        val b = board(holidays = listOf(holiday(wed)))
        assertTrue(plan(b, leaveOnly, "2027-03-02T18:30:00Z").due.isEmpty())
    }

    @Test
    fun scheduleChangeAlertsAlone_needNoAlarm_butStillCountAsEnabled() {
        val only = OfficeReminderSettings(
            leaveReminders = false, morningReminder = false, holidayReminders = false, scheduleChangeAlerts = true,
        )
        assertTrue(only.anyEnabled)
        assertFalse(only.needsAlarm)
        assertNull(plan(board(), only, "2027-03-01T10:00:00Z").nextWakeUp)
    }

    @Test
    fun leave_nextAlarmIsTheEarliestOfSeveral() {
        val later = leave(wed.plusDays(7))
        val sooner = leave(wed)
        val result = plan(board(leaves = listOf(later, sooner)), leaveOnly, "2027-03-01T10:00:00Z")
        assertEquals(at("2027-03-02T18:00:00Z"), result.nextWakeUp)
    }

    @Test
    fun afterEverythingIsShown_theAlarmFallsBackToTheLookAheadHorizon() {
        val l = leave(wed)
        val key = OfficeReminderPlanner.leaveKey(l.id, wed)
        val result = plan(board(leaves = listOf(l)), leaveOnly, "2027-03-02T19:00:00Z", notified = setOf(key))
        val horizon = tue.plusDays(OfficeReminderPlanner.LOOKAHEAD_DAYS).atTime(0, 5).atZone(utc).toInstant()
        assertEquals(horizon, result.nextWakeUp)
    }

    // ---- morning note -----------------------------------------------------------------------------------------------

    @Test
    fun morning_isArmedForTheConfiguredTime() {
        val result = plan(board(), morningOnly, "2027-03-01T07:00:00Z")
        assertTrue(result.due.isEmpty())
        assertEquals(at("2027-03-01T08:00:00Z"), result.nextWakeUp)
    }

    @Test
    fun morning_isDueWithPartnersStatus() {
        val result = plan(board(), morningOnly, "2027-03-01T08:30:00Z")
        val notice = result.due.single() as OfficeNotice.Morning
        assertEquals(OfficeReminderPlanner.morningKey(mon), notice.key)
        assertEquals(DayKind.OFFICE, notice.mine.kind)
        assertEquals(DayKind.OFFICE, notice.partner?.kind)
        assertEquals("Bob", notice.partnerName)
    }

    @Test
    fun morning_omitsPartnerWhenTheirStatusIsUnknown() {
        val result = plan(board(partnerPattern = false), morningOnly, "2027-03-01T08:30:00Z")
        assertNull((result.due.single() as OfficeNotice.Morning).partner)
    }

    @Test
    fun morning_tooLateIsDroppedAndTomorrowIsArmed() {
        val result = plan(board(), morningOnly, "2027-03-01T12:00:00Z")
        assertTrue(result.due.isEmpty())
        assertEquals(at("2027-03-02T08:00:00Z"), result.nextWakeUp)
    }

    @Test
    fun morning_isShownOnlyOnce() {
        val key = OfficeReminderPlanner.morningKey(mon)
        val result = plan(board(), morningOnly, "2027-03-01T08:30:00Z", notified = setOf(key))
        assertTrue(result.due.isEmpty())
        assertEquals(at("2027-03-02T08:00:00Z"), result.nextWakeUp)
    }

    @Test
    fun morning_skipsDaysOff() {
        val result = plan(board(), morningOnly, "2027-03-06T07:00:00Z") // Saturday
        assertEquals(at("2027-03-08T08:00:00Z"), result.nextWakeUp) // Monday
    }

    @Test
    fun morning_skipsHolidaysAndLeave() {
        val b = board(holidays = listOf(Holiday("h", mon, "Holi", "me", Instant.EPOCH, false)), leaves = listOf(leave(tue)))
        val result = plan(b, morningOnly, "2027-03-01T07:00:00Z")
        assertEquals(at("2027-03-03T08:00:00Z"), result.nextWakeUp) // Wednesday
    }

    @Test
    fun morning_followsOneDayChanges() {
        val exception = DayException("me", mon, WorkMode.HOME, "Plumber coming", Instant.EPOCH, false)
        val result = plan(board(exceptions = listOf(exception)), morningOnly, "2027-03-01T08:10:00Z")
        val notice = result.due.single() as OfficeNotice.Morning
        assertEquals(DayKind.HOME, notice.mine.kind)
        assertEquals("Plumber coming", notice.mine.label)
    }

    @Test
    fun morning_usesTheChosenTime() {
        val settings = morningOnly.copy(morningMinuteOfDay = 9 * 60 + 30)
        val result = plan(board(), settings, "2027-03-01T07:00:00Z")
        assertEquals(at("2027-03-01T09:30:00Z"), result.nextWakeUp)
    }

    @Test
    fun morning_followsTheDevicesTimeZone() {
        val kolkata = ZoneId.of("Asia/Kolkata") // UTC+5:30
        val result = OfficeReminderPlanner.plan(board(), morningOnly, at("2027-03-01T01:00:00Z"), kolkata, emptySet())
        // 08:00 in Kolkata on Monday is 02:30 UTC.
        assertEquals(at("2027-03-01T02:30:00Z"), result.nextWakeUp)
    }

    @Test
    fun bothSwitches_giveTheEarlierAlarm() {
        val both = OfficeReminderSettings(leaveReminders = true, morningReminder = true, holidayReminders = false)
        val result = plan(board(leaves = listOf(leave(wed))), both, "2027-03-01T10:00:00Z")
        assertEquals(at("2027-03-02T08:00:00Z"), result.nextWakeUp) // Tuesday morning before the 18:00 leave note
    }
}
