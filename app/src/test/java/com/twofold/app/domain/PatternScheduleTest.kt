package com.twofold.app.domain

import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.OfficeLogic
import com.twofold.app.domain.model.OfficeValidation
import com.twofold.app.domain.model.PatternPeriod
import com.twofold.app.domain.model.PatternPeriodEdit
import com.twofold.app.domain.model.PatternSchedule
import com.twofold.app.domain.model.PeriodValidationError
import com.twofold.app.domain.model.WeekLetters
import com.twofold.app.domain.model.WorkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

class PatternScheduleTest {
    // 2027-03-29 is a Monday, so Thursday 1 April 2027 (the start of a quarter) is in the week of Monday 29 March.
    private val thu1Apr = LocalDate.of(2027, 4, 1)
    private val mon5Apr = LocalDate.of(2027, 4, 5)
    private val mon12Apr = LocalDate.of(2027, 4, 12)
    private val end30Jun = LocalDate.of(2027, 6, 30)

    private fun week(vararg office: DayOfWeek): Map<DayOfWeek, WorkMode> = DayOfWeek.entries.associateWith { day ->
        when {
            day in office -> WorkMode.OFFICE
            day == DayOfWeek.SATURDAY || day == DayOfWeek.SUNDAY -> WorkMode.OFF
            else -> WorkMode.HOME
        }
    }

    /** Three office days (Mon, Tue, Wed) and two at home. */
    private val threeDays = week(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY)

    /** Two office days (Mon, Tue) and three at home. */
    private val twoDays = week(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)

    private fun period(
        start: LocalDate = thu1Apr,
        end: LocalDate = end30Jun,
        weeks: List<Map<DayOfWeek, WorkMode>> = listOf(threeDays, twoDays),
        anchor: Int = 0,
        uid: String = "alice",
    ) = PatternPeriod(uid, start, weeks, anchor, Instant.EPOCH, false, endDate = end)

    private fun officeDaysIn(p: PatternPeriod, weekStart: LocalDate) =
        OfficeLogic.datesBetween(weekStart, weekStart.plusDays(6)).count { p.modeOn(it) == WorkMode.OFFICE }

    // ---- alternating weeks ---------------------------------------------------------------------------------------

    @Test
    fun aOneWeekRepeatIsTheSameEveryWeek() {
        val p = period(weeks = listOf(threeDays))
        assertEquals(3, officeDaysIn(p, mon5Apr))
        assertEquals(3, officeDaysIn(p, mon12Apr))
        assertEquals(3, officeDaysIn(p, mon12Apr.plusDays(70)))
    }

    @Test
    fun oneWeekThreeDaysThenTwoDaysAlternates() {
        // The week of 29 March is week 1 (3 days); the next week, from Monday 5 April, is week 2 (2 days); then 3 again.
        val p = period(anchor = 0)
        assertEquals(WorkMode.HOME, p.modeOn(thu1Apr)) // Thursday of week 1: at home
        assertEquals(2, officeDaysIn(p, mon5Apr))
        assertEquals(3, officeDaysIn(p, mon12Apr))
        assertEquals(2, officeDaysIn(p, mon12Apr.plusDays(7)))
        assertEquals(3, officeDaysIn(p, mon12Apr.plusDays(14)))
    }

    @Test
    fun theAnchorSaysWhichWeekOfTheRepeatTheStartWeekIs() {
        val p = period(anchor = 1) // the week containing the start date is week 2 (2 days)
        assertEquals(WorkMode.HOME, p.modeOn(thu1Apr)) // week 2 has Thursday at home too
        assertEquals(3, officeDaysIn(p, mon5Apr)) // so the next week is week 1 (3 days)
        assertEquals(2, officeDaysIn(p, mon12Apr))
    }

    @Test
    fun aThreeWeekAndAFourWeekRepeatGoRound() {
        val a = week(DayOfWeek.MONDAY)
        val b = week(DayOfWeek.MONDAY, DayOfWeek.TUESDAY)
        val c = week(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY)
        val d = week(DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY)
        val three = period(weeks = listOf(a, b, c))
        val counts = (0 until 7).map { officeDaysIn(three, LocalDate.of(2027, 3, 29).plusWeeks(it.toLong())) }
        assertEquals(listOf(1, 2, 3, 1, 2, 3, 1), counts)
        val four = period(weeks = listOf(a, b, c, d), anchor = 2)
        val fourCounts = (0 until 6).map { officeDaysIn(four, LocalDate.of(2027, 3, 29).plusWeeks(it.toLong())) }
        assertEquals(listOf(3, 4, 1, 2, 3, 4), fourCounts)
    }

    @Test
    fun theRotationGoesOnAcrossAYearChange() {
        val p = period(start = LocalDate.of(2027, 12, 20), end = LocalDate.of(2028, 3, 31), weeks = listOf(threeDays, twoDays)) // Monday 20 Dec
        assertEquals(3, officeDaysIn(p, LocalDate.of(2027, 12, 20)))
        assertEquals(2, officeDaysIn(p, LocalDate.of(2027, 12, 27)))
        assertEquals(3, officeDaysIn(p, LocalDate.of(2028, 1, 3)))
        assertEquals(2, officeDaysIn(p, LocalDate.of(2028, 1, 10)))
    }

    @Test
    fun theStartWeekIsCountedFromItsMonday_evenWhenTheStartIsMidWeek() {
        // Starting on a Sunday: that Sunday is the last day of week 1 of the repeat, and Monday starts week 2.
        val sunday = LocalDate.of(2027, 4, 4)
        val p = period(start = sunday)
        assertEquals(WorkMode.OFF, p.modeOn(sunday))
        assertEquals(2, officeDaysIn(p, mon5Apr))
    }

    // ---- start and end dates -------------------------------------------------------------------------------------

    @Test
    fun aScheduleCoversItsFirstAndLastDayAndNothingOutside() {
        val p = period()
        assertFalse(p.covers(thu1Apr.minusDays(1)))
        assertTrue(p.covers(thu1Apr))
        assertTrue(p.covers(end30Jun))
        assertFalse(p.covers(end30Jun.plusDays(1)))
    }

    @Test
    fun aDayAfterTheEndStaysBlankUntilTheNextScheduleStarts() {
        val s = PatternSchedule(listOf(period()))
        assertEquals(WorkMode.OFFICE, s.modeOn(LocalDate.of(2027, 6, 28))) // a Monday, inside
        assertNull(s.modeOn(LocalDate.of(2027, 7, 5))) // a Monday after the end: blank
        assertNull(s.modeOn(LocalDate.of(2027, 3, 29))) // and before the start
    }

    @Test
    fun overlapsIsTrueWhenEvenOneDayIsShared() {
        val p = period() // 1 Apr - 30 Jun
        assertTrue(p.overlaps(end30Jun, LocalDate.of(2027, 9, 30))) // shares 30 Jun
        assertTrue(p.overlaps(LocalDate.of(2027, 1, 1), thu1Apr)) // shares 1 Apr
        assertTrue(p.overlaps(LocalDate.of(2027, 5, 1), LocalDate.of(2027, 5, 2))) // inside
        assertFalse(p.overlaps(LocalDate.of(2027, 7, 1), LocalDate.of(2027, 9, 30))) // starts the day after
        assertFalse(p.overlaps(LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 31))) // ends the day before
    }

    @Test
    fun aScheduleSavedWithoutAnEndDateRunsAboutAQuarter() {
        val p = PatternPeriod("alice", thu1Apr, listOf(threeDays), 0, Instant.EPOCH, false)
        assertEquals(thu1Apr.plusDays(89), p.endDate)
    }

    // ---- which schedule applies on a date ------------------------------------------------------------------------------

    @Test
    fun eachScheduleAppliesOnlyBetweenItsOwnDates_andTheOtherQuartersAreUntouched() {
        val april = period(start = thu1Apr, end = end30Jun, weeks = listOf(threeDays))
        val july = period(start = LocalDate.of(2027, 7, 1), end = LocalDate.of(2027, 9, 30), weeks = listOf(twoDays))
        val both = PatternSchedule(listOf(july, april)) // the order given does not matter
        assertEquals(listOf(april, july), both.periods)
        assertNull(both.periodOn(LocalDate.of(2027, 3, 31)))
        assertEquals(april, both.periodOn(thu1Apr))
        assertEquals(april, both.periodOn(end30Jun))
        assertEquals(july, both.periodOn(LocalDate.of(2027, 7, 1)))
        assertNull(both.periodOn(LocalDate.of(2027, 10, 1)))
        // Adding the July schedule did not change a single day of April to June.
        val aprilOnly = PatternSchedule(listOf(april))
        for (d in OfficeLogic.datesBetween(thu1Apr, end30Jun)) assertEquals(aprilOnly.modeOn(d), both.modeOn(d))
        assertEquals(WorkMode.HOME, both.modeOn(LocalDate.of(2027, 7, 7))) // July's schedule has Wednesday at home
    }

    @Test
    fun withNoScheduleNothingIsKnown() {
        val s = PatternSchedule(listOf(period()))
        assertNull(s.modeOn(LocalDate.of(2027, 3, 31)))
        assertFalse(s.isEmpty)
        assertTrue(PatternSchedule(emptyList()).isEmpty)
        assertNull(PatternSchedule(emptyList()).modeOn(thu1Apr))
    }

    // ---- the board, calendar and leave use the schedule --------------------------------------------------------------

    private fun board(
        periods: List<PatternPeriod> = emptyList(),
        leaves: List<Leave> = emptyList(),
    ) = OfficeBoard("alice", "bob", "Alice", "Bob", emptyList(), emptyList(), leaves, emptyList(), periods)

    @Test
    fun aPersonWithASchedule_hasTheirDaysFollowIt_andOtherDaysStayBlank() {
        val b = board(periods = listOf(period()))
        assertTrue(b.hasSchedule("alice"))
        assertFalse(b.hasSchedule("bob"))
        assertEquals(DayKind.OFFICE, b.statusOf("alice", mon5Apr).kind) // Monday of the 2-day week
        assertEquals(DayKind.HOME, b.statusOf("alice", mon5Apr.plusDays(2)).kind) // Wednesday of the 2-day week
        assertEquals(DayKind.OFFICE, b.statusOf("alice", mon12Apr.plusDays(2)).kind) // Wednesday of the 3-day week
        assertEquals(DayKind.OFF, b.statusOf("alice", mon5Apr.plusDays(5)).kind)
        assertEquals(DayKind.UNSET, b.statusOf("alice", LocalDate.of(2027, 3, 30)).kind) // before the schedule
        assertEquals(DayKind.UNSET, b.statusOf("alice", LocalDate.of(2027, 7, 6)).kind) // after its end
        assertEquals(1, b.periodsOf("alice").size)
        assertTrue(b.periodsOf("bob").isEmpty())
    }

    @Test
    fun aDayOffInTheScheduleIsNotChargedAgainstLeave() {
        // Week A has Wednesday off: five days of leave Mon-Fri in that week use only four.
        val withWednesdayOff = threeDays + (DayOfWeek.WEDNESDAY to WorkMode.OFF)
        val p = period(start = LocalDate.of(2027, 3, 29), weeks = listOf(withWednesdayOff), anchor = 0)
        val leave = Leave("l1", "alice", LocalDate.of(2027, 3, 29), LocalDate.of(2027, 4, 2), LeaveKind.ANNUAL, "", Instant.EPOCH, Instant.EPOCH, false)
        assertEquals(400, board(periods = listOf(p), leaves = listOf(leave)).leaveUsed("alice", 2027)[LeaveKind.ANNUAL])
    }

    // ---- storage format and validation -----------------------------------------------------------------------------------

    @Test
    fun weekLettersRoundTrip_andRefuseAnythingElse() {
        val week = week(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)
        assertEquals("ohhhoxx", WeekLetters.encode(week))
        assertEquals(week, WeekLetters.decode("ohhhoxx"))
        assertEquals("xxxxxxx", WeekLetters.OFF_WEEK)
        for (bad in listOf("", "ooooo", "oooooxxx", "ooooozz", "OOOOOXX", "ooooo x")) assertNull("\"$bad\"", WeekLetters.decode(bad))
    }

    @Test
    fun aMissingDayIsStoredAsOff() {
        assertEquals("oxxxxxx", WeekLetters.encode(mapOf(DayOfWeek.MONDAY to WorkMode.OFFICE)))
    }

    @Test
    fun scheduleValidation() {
        fun edit(
            weeks: List<Map<DayOfWeek, WorkMode>> = listOf(threeDays),
            anchor: Int = 0,
            end: LocalDate = end30Jun,
        ) = PatternPeriodEdit(thu1Apr, weeks, anchor, end)
        assertNull(OfficeValidation.validatePeriod(edit()))
        assertNull(OfficeValidation.validatePeriod(edit(List(4) { threeDays }, anchor = 3)))
        assertEquals(PeriodValidationError.BadRepeat, OfficeValidation.validatePeriod(edit(emptyList())))
        assertEquals(PeriodValidationError.BadRepeat, OfficeValidation.validatePeriod(edit(List(5) { threeDays })))
        assertEquals(PeriodValidationError.IncompleteWeek, OfficeValidation.validatePeriod(edit(listOf(threeDays - DayOfWeek.MONDAY))))
        assertEquals(PeriodValidationError.BadAnchor, OfficeValidation.validatePeriod(edit(listOf(threeDays), anchor = 1)))
        assertEquals(PeriodValidationError.BadAnchor, OfficeValidation.validatePeriod(edit(listOf(threeDays, twoDays), anchor = -1)))
    }

    @Test
    fun theEndDateMustNotBeBeforeTheStart_andTheScheduleCannotRunMoreThanAYear() {
        fun edit(end: LocalDate) = PatternPeriodEdit(thu1Apr, listOf(threeDays), 0, end)
        assertNull(OfficeValidation.validatePeriod(edit(thu1Apr))) // a single day is fine
        assertEquals(PeriodValidationError.EndBeforeStart, OfficeValidation.validatePeriod(edit(thu1Apr.minusDays(1))))
        assertNull(OfficeValidation.validatePeriod(edit(thu1Apr.plusDays(365)))) // 366 days
        assertEquals(PeriodValidationError.TooLong, OfficeValidation.validatePeriod(edit(thu1Apr.plusDays(366))))
    }

    @Test
    fun scheduleId_matchesTheSecurityRules() {
        // Mirrors `scheduleId == d.uid + '_' + d.startDate` in firestore.rules.
        assertEquals("alice_2027-04-01", PatternPeriod.id("alice", thu1Apr))
    }

    // ---- telling the partner their schedule changed -----------------------------------------------------------------------

    @Test
    fun aNewOrChangedScheduleOfThePartnerIsReported() {
        fun bobBoard(periods: List<PatternPeriod>) = board(periods)
        val today = LocalDate.of(2027, 3, 1)
        val before = OfficeChangeDetector.snapshotOf(bobBoard(emptyList()), today)
        val added = OfficeChangeDetector.detect(before, bobBoard(listOf(period(uid = "bob"))), today)
        assertEquals(1, added.changes.size)
        assertEquals(ChangeTopic.USUAL_WEEK, added.changes.single().topic)

        val same = OfficeChangeDetector.detect(added.snapshot, bobBoard(listOf(period(uid = "bob"))), today)
        assertTrue(same.changes.isEmpty())

        val changed = OfficeChangeDetector.detect(added.snapshot, bobBoard(listOf(period(uid = "bob", anchor = 1))), today)
        assertEquals(ChangeTopic.USUAL_WEEK, changed.changes.single().topic)

        // My own schedule is never reported to me.
        val mine = OfficeChangeDetector.detect(before, bobBoard(listOf(period(uid = "alice"))), today)
        assertTrue(mine.changes.isEmpty())
    }
}
