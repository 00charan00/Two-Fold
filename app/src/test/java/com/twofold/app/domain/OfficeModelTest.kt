package com.twofold.app.domain

import com.twofold.app.domain.model.DayException
import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.DaySource
import com.twofold.app.domain.model.DayStatus
import com.twofold.app.domain.model.ExceptionValidationError
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.model.HolidayValidationError
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.LeavePart
import com.twofold.app.domain.model.LeaveValidationError
import com.twofold.app.domain.model.OfficeLogic
import com.twofold.app.domain.model.OfficeValidation
import com.twofold.app.domain.model.WorkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class OfficeModelTest {
    // 2027-03-01 is a Monday.
    private val mon = LocalDate.of(2027, 3, 1)
    private val sat = LocalDate.of(2027, 3, 6)

    /** Mon-Fri office, Sat/Sun off, for every date (what a schedule covering the date says). */
    private val pattern: (LocalDate) -> WorkMode? = { d -> OFFICE_WEEK[d.dayOfWeek] }

    private fun exception(date: LocalDate, mode: WorkMode, note: String = "") =
        DayException("me", date, mode, note, Instant.EPOCH, false)

    private fun holiday(date: LocalDate, name: String = "Holi") =
        Holiday("h-$date", date, name, "me", Instant.EPOCH, false)

    private fun leave(start: LocalDate, end: LocalDate, kind: LeaveKind = LeaveKind.ANNUAL, note: String = "") =
        Leave("l-$start", "me", start, end, kind, note, Instant.EPOCH, Instant.EPOCH, false)

    private fun status(
        date: LocalDate,
        p: (LocalDate) -> WorkMode? = pattern,
        e: List<DayException> = emptyList(),
        h: List<Holiday> = emptyList(),
        l: List<Leave> = emptyList(),
    ) = OfficeLogic.statusOnBy(date, p, e, h, l)

    // ---- single-day status --------------------------------------------------------------------

    @Test
    fun patternDecidesAnOrdinaryDay() {
        assertEquals(DayKind.OFFICE, status(mon).kind)
        assertEquals(DaySource.PATTERN, status(mon).source)
        assertEquals(DayKind.OFF, status(sat).kind)
    }

    @Test
    fun noScheduleMeansUnknownNotInvented() {
        val s = status(mon, p = { null })
        assertEquals(DayKind.UNSET, s.kind)
        assertEquals(DaySource.NONE, s.source)
        assertFalse(s.isFree)
    }

    @Test
    fun exceptionBeatsEverythingElse() {
        val s = status(
            mon,
            e = listOf(exception(mon, WorkMode.HOME, "plumber")),
            h = listOf(holiday(mon)),
            l = listOf(leave(mon, mon)),
        )
        assertEquals(DayKind.HOME, s.kind)
        assertEquals(DaySource.EXCEPTION, s.source)
        assertEquals("plumber", s.label)
    }

    @Test
    fun holidayBeatsLeaveSoLeaveIsNotUsedUp() {
        val s = status(mon, h = listOf(holiday(mon, "Diwali")), l = listOf(leave(mon, mon)))
        assertEquals(DayKind.HOLIDAY, s.kind)
        assertEquals("Diwali", s.label)
    }

    @Test
    fun leaveBeatsPatternAndIncludesBothEndDays() {
        val l = listOf(leave(mon, mon.plusDays(2), LeaveKind.SICK, "flu"))
        assertEquals(DayKind.LEAVE, status(mon, l = l).kind)
        assertEquals(DayKind.LEAVE, status(mon.plusDays(2), l = l).kind)
        assertEquals(DayKind.OFFICE, status(mon.plusDays(3), l = l).kind)
        assertEquals(LeaveKind.SICK, status(mon, l = l).leaveKind)
        assertEquals("flu", status(mon, l = l).label)
    }

    @Test
    fun exceptionOnOneDayDoesNotLeakToAnother() {
        val e = listOf(exception(mon, WorkMode.HOME))
        assertEquals(DayKind.OFFICE, status(mon.plusDays(1), e = e).kind)
    }

    @Test
    fun workingFromHomeIsNotFree() {
        assertFalse(status(mon, e = listOf(exception(mon, WorkMode.HOME))).isFree)
        assertTrue(status(sat).isFree)
        assertTrue(status(mon, l = listOf(leave(mon, mon))).isFree)
        assertTrue(status(mon, h = listOf(holiday(mon))).isFree)
        assertFalse(status(mon).isFree)
    }

    @Test
    fun emptyRangeGivesNoDays() {
        assertTrue(OfficeLogic.datesBetween(mon, mon.minusDays(1)).isEmpty())
        assertEquals(listOf(mon), OfficeLogic.datesBetween(mon, mon))
    }

    // ---- leave counting ---------------------------------------------------------------------------

    @Test
    fun leaveDoesNotUseUpWeekendsOrHolidays() {
        // Mon 1 Mar .. Mon 8 Mar: 6 weekdays (Mon-Fri + Mon), minus one holiday on Wednesday = 5.
        val used = OfficeLogic.leaveUsedBy(
            2027, pattern, listOf(holiday(mon.plusDays(2))), listOf(leave(mon, mon.plusDays(7))),
        )
        assertEquals(500, used[LeaveKind.ANNUAL]) // amounts are hundredths of a day
        assertEquals(0, used[LeaveKind.SICK])
    }

    @Test
    fun leaveIsCountedPerKindAndOnlyInsideTheYear() {
        val l = listOf(
            leave(LocalDate.of(2026, 12, 30), LocalDate.of(2027, 1, 1), LeaveKind.ANNUAL), // Wed 30, Thu 31, Fri 1 Jan
            leave(mon, mon, LeaveKind.SICK),
        )
        val used = OfficeLogic.leaveUsedBy(2027, pattern, emptyList(), l)
        assertEquals(100, used[LeaveKind.ANNUAL]) // only 1 Jan 2027 is in 2027
        assertEquals(100, used[LeaveKind.SICK])
    }

    @Test
    fun withoutAScheduleWeekdaysCountButAWeekendDoesNot() {
        // Fri 5 Mar to Tue 9 Mar: Fri, Mon and Tue count; Sat and Sun are never leave days.
        val used = OfficeLogic.leaveUsedBy(2027, { null }, emptyList(), listOf(leave(mon.plusDays(4), mon.plusDays(8))))
        assertEquals(300, used[LeaveKind.ANNUAL])
    }

    @Test
    fun overlapDetectionIncludesTouchingEnds() {
        val existing = leave(mon, mon.plusDays(4))
        assertTrue(OfficeLogic.overlaps(mon.plusDays(4), mon.plusDays(6), existing))
        assertTrue(OfficeLogic.overlaps(mon.minusDays(3), mon, existing))
        assertFalse(OfficeLogic.overlaps(mon.plusDays(5), mon.plusDays(6), existing))
        assertFalse(OfficeLogic.overlaps(mon.minusDays(3), mon.minusDays(1), existing))
    }

    // ---- validation -------------------------------------------------------------------------------

    @Test
    fun holidayNameRules() {
        assertEquals(HolidayValidationError.NameEmpty, OfficeValidation.validateHoliday("   "))
        assertEquals(HolidayValidationError.NameTooLong, OfficeValidation.validateHoliday("x".repeat(61)))
        assertNull(OfficeValidation.validateHoliday("x".repeat(60)))
    }

    @Test
    fun leaveRules() {
        assertEquals(LeaveValidationError.EndBeforeStart, OfficeValidation.validateLeave(mon, mon.minusDays(1), ""))
        assertNull(OfficeValidation.validateLeave(mon, mon, ""))
        assertNull(OfficeValidation.validateLeave(mon, mon.plusDays(365), ""))
        assertEquals(LeaveValidationError.TooLong, OfficeValidation.validateLeave(mon, mon.plusDays(366), ""))
        assertEquals(LeaveValidationError.NoteTooLong, OfficeValidation.validateLeave(mon, mon, "x".repeat(201)))
        assertNull(OfficeValidation.validateLeave(mon, mon, "x".repeat(200)))
    }

    @Test
    fun leaveTypeName_isLimitedToThirtyCharacters() {
        assertNull(OfficeValidation.validateLeave(mon, mon, "", "x".repeat(30)))
        assertEquals(LeaveValidationError.TypeNameTooLong, OfficeValidation.validateLeave(mon, mon, "", "x".repeat(31)))
        // Spaces around the name do not count.
        assertNull(OfficeValidation.validateLeave(mon, mon, "", "  " + "x".repeat(30) + " "))
    }

    @Test
    fun leaveTypeName_isOnlyKeptForOtherLeave() {
        assertEquals("Maternity", OfficeValidation.leaveTypeName(LeaveKind.OTHER, " Maternity "))
        assertEquals("", OfficeValidation.leaveTypeName(LeaveKind.ANNUAL, "Maternity"))
        assertEquals("", OfficeValidation.leaveTypeName(LeaveKind.CASUAL, "Maternity"))
        assertEquals("", OfficeValidation.leaveTypeName(LeaveKind.OTHER, "   "))
    }

    @Test
    fun statusOn_carriesTheLeaveKindAndItsCustomName() {
        val named = Leave("l1", "me", mon, mon, LeaveKind.OTHER, "", Instant.EPOCH, Instant.EPOCH, false, typeName = "Study leave")
        val s = status(mon, l = listOf(named))
        assertEquals(LeaveKind.OTHER, s.leaveKind)
        assertEquals("Study leave", s.leaveName)
        assertEquals(LeaveKind.CASUAL, status(mon, l = listOf(leave(mon, mon, LeaveKind.CASUAL))).leaveKind)
    }

    @Test
    fun leaveKindKeys_matchTheSecurityRules() {
        // Mirrors `d.kind in [...]` in firestore.rules (the key is the lower-case name). Update the rules too if this fails.
        assertEquals(
            setOf("annual", "sick", "casual", "other", "bereavement", "earned"),
            LeaveKind.entries.map { it.name.lowercase() }.toSet(),
        )
    }

    @Test
    fun casualLeave_usesWorkingDaysLikeAnyOtherKind() {
        val used = OfficeLogic.leaveUsedBy(2027, pattern, emptyList(), listOf(leave(mon, mon.plusDays(6), LeaveKind.CASUAL)))
        assertEquals(500, used[LeaveKind.CASUAL]) // Mon-Fri; the weekend does not count
        assertEquals(0, used[LeaveKind.ANNUAL])
    }

    @Test
    fun bereavementAndEarnedLeave_areCountedLikeAnyOtherKind() {
        val used = OfficeLogic.leaveUsedBy(
            2027, pattern, emptyList(),
            listOf(leave(mon, mon.plusDays(1), LeaveKind.BEREAVEMENT), leave(mon.plusDays(7), mon.plusDays(7), LeaveKind.EARNED)),
        )
        assertEquals(200, used[LeaveKind.BEREAVEMENT])
        assertEquals(100, used[LeaveKind.EARNED])
    }

    // ---- half days --------------------------------------------------------------------------------------------

    private fun halfDay(date: LocalDate, part: LeavePart = LeavePart.FIRST_HALF, kind: LeaveKind = LeaveKind.ANNUAL) =
        Leave("half-$date-${part.key}", "me", date, date, kind, "", Instant.EPOCH, Instant.EPOCH, false, part = part)

    @Test
    fun aHalfDayCountsAsHalfADayOfLeave() {
        val used = OfficeLogic.leaveUsedBy(2027, pattern, emptyList(), listOf(halfDay(mon), halfDay(mon.plusDays(1), LeavePart.SECOND_HALF, LeaveKind.CASUAL)))
        assertEquals(50, used[LeaveKind.ANNUAL])
        assertEquals(50, used[LeaveKind.CASUAL])
    }

    @Test
    fun aHalfDayOnADayOffOrAHolidayUsesNothing() {
        assertEquals(0, OfficeLogic.leaveUsedBy(2027, pattern, emptyList(), listOf(halfDay(sat)))[LeaveKind.ANNUAL]) // Saturday is off
        assertEquals(0, OfficeLogic.leaveUsedBy(2027, pattern, listOf(holiday(mon)), listOf(halfDay(mon)))[LeaveKind.ANNUAL])
    }

    @Test
    fun twoHalvesOfTheSameDayMakeAWholeDay() {
        val used = OfficeLogic.leaveUsedBy(2027, pattern, emptyList(), listOf(halfDay(mon, LeavePart.FIRST_HALF), halfDay(mon, LeavePart.SECOND_HALF)))
        assertEquals(100, used[LeaveKind.ANNUAL])
    }

    @Test
    fun aHalfDayKeepsTheWorkingDayAWorkingDay_soItIsNotFreeTime() {
        val s = status(mon, l = listOf(halfDay(mon, LeavePart.SECOND_HALF, LeaveKind.SICK)))
        assertEquals(DayKind.OFFICE, s.kind) // the day is still an office day
        assertFalse(s.isFree)
        assertEquals(LeavePart.SECOND_HALF, s.halfLeave)
        assertEquals(LeaveKind.SICK, s.leaveKind)
    }

    @Test
    fun aHalfDayOnAHomeDayAlsoCarriesTheMark_butNotOnAnOffDayOrHoliday() {
        val homeOnMonday = status(mon, e = listOf(exception(mon, WorkMode.HOME)), l = listOf(halfDay(mon)))
        assertEquals(DayKind.HOME, homeOnMonday.kind)
        assertEquals(LeavePart.FIRST_HALF, homeOnMonday.halfLeave)
        assertNull(status(sat, l = listOf(halfDay(sat))).halfLeave)
        assertNull(status(mon, h = listOf(holiday(mon)), l = listOf(halfDay(mon))).halfLeave)
    }

    @Test
    fun aFullDayLeaveBeatsAHalfDayOnTheSameDay() {
        val s = status(mon, l = listOf(halfDay(mon), leave(mon, mon)))
        assertEquals(DayKind.LEAVE, s.kind)
        assertNull(s.halfLeave)
    }

    @Test
    fun differentHalvesOfOneDayDoNotOverlap_butTheSameHalfOrAWholeDayDoes() {
        val first = halfDay(mon, LeavePart.FIRST_HALF)
        assertFalse(OfficeLogic.overlaps(mon, mon, first, LeavePart.SECOND_HALF))
        assertTrue(OfficeLogic.overlaps(mon, mon, first, LeavePart.FIRST_HALF))
        assertTrue(OfficeLogic.overlaps(mon, mon, first, LeavePart.FULL))
        assertTrue(OfficeLogic.overlaps(mon, mon.plusDays(2), first, LeavePart.FULL))
        assertTrue(OfficeLogic.overlaps(mon, mon, leave(mon, mon), LeavePart.FIRST_HALF))
    }

    @Test
    fun aHalfDayMustBeASingleDay() {
        assertEquals(LeaveValidationError.HalfDayNeedsOneDay, OfficeValidation.validateLeave(mon, mon.plusDays(1), "", "", LeavePart.FIRST_HALF))
        assertNull(OfficeValidation.validateLeave(mon, mon, "", "", LeavePart.SECOND_HALF))
        assertNull(OfficeValidation.validateLeave(mon, mon.plusDays(3), "", "", LeavePart.FULL))
    }

    @Test
    fun leavePartKeys_matchTheSecurityRules() {
        assertEquals(setOf("full", "first", "second"), LeavePart.entries.map { it.key }.toSet())
        assertEquals(LeavePart.SECOND_HALF, LeavePart.fromKey("second"))
        assertNull(LeavePart.fromKey("third"))
        assertEquals(listOf(100, 50, 50), LeavePart.entries.map { it.units })
    }

    @Test
    fun exceptionNoteRules() {
        assertNull(OfficeValidation.validateException("x".repeat(200)))
        assertEquals(ExceptionValidationError.NoteTooLong, OfficeValidation.validateException("x".repeat(201)))
    }

    @Test
    fun dayStatusFreeFlagMatchesKinds() {
        fun s(k: DayKind) = DayStatus(mon, k, DaySource.NONE)
        assertEquals(
            listOf(false, false, true, true, true, false),
            listOf(DayKind.OFFICE, DayKind.HOME, DayKind.OFF, DayKind.LEAVE, DayKind.HOLIDAY, DayKind.UNSET).map { s(it).isFree },
        )
    }
}
