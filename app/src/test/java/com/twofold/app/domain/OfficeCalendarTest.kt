package com.twofold.app.domain

import com.twofold.app.domain.model.CalendarFilter
import com.twofold.app.domain.model.CalendarLogic
import com.twofold.app.domain.model.DayException
import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.DaySource
import com.twofold.app.domain.model.DayStatus
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.OfficeLogic
import com.twofold.app.domain.model.PeopleFilter
import com.twofold.app.domain.model.WeeklyPattern
import com.twofold.app.domain.model.WorkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

class OfficeCalendarTest {
    // 2027-03-01 is a Monday. Alice (me): Mon-Fri office. Bob: Mon-Fri office too, unless changed per test.
    private val mon = LocalDate.of(2027, 3, 1)

    private fun status(kind: DayKind) = DayStatus(mon, kind, DaySource.NONE)

    private fun board(
        exceptions: List<DayException> = emptyList(),
        holidays: List<Holiday> = emptyList(),
        bobPattern: WeeklyPattern? = OfficeLogic.defaultPattern("bob"),
    ): OfficeBoard {
        val patterns = buildMap {
            put("alice", OfficeLogic.defaultPattern("alice"))
            if (bobPattern != null) put("bob", bobPattern)
        }
        return OfficeBoard("alice", "bob", "Alice", "Bob", patterns, exceptions, holidays, emptyList())
    }

    private fun home(uid: String, date: LocalDate) = DayException(uid, date, WorkMode.HOME, "", Instant.EPOCH, false)

    // ---- the filter itself --------------------------------------------------------------------------

    @Test
    fun noFilter_isNotActive_andEveryDayMatches() {
        val filter = CalendarFilter()
        assertFalse(filter.isActive)
        assertTrue(CalendarLogic.matches(filter, status(DayKind.OFF), status(DayKind.UNSET)))
    }

    @Test
    fun filterIsActive_forOnePersonOrChosenKinds() {
        assertTrue(CalendarFilter(people = PeopleFilter.ME).isActive)
        assertTrue(CalendarFilter(people = PeopleFilter.PARTNER).isActive)
        assertTrue(CalendarFilter(kinds = setOf(DayKind.OFFICE)).isActive)
    }

    @Test
    fun whoIsShown_followsThePeopleChoice() {
        assertTrue(CalendarFilter(people = PeopleFilter.BOTH).showsMe && CalendarFilter(people = PeopleFilter.BOTH).showsPartner)
        assertTrue(CalendarFilter(people = PeopleFilter.ME).showsMe)
        assertFalse(CalendarFilter(people = PeopleFilter.ME).showsPartner)
        assertFalse(CalendarFilter(people = PeopleFilter.PARTNER).showsMe)
        assertTrue(CalendarFilter(people = PeopleFilter.PARTNER).showsPartner)
    }

    @Test
    fun toggled_addsAndRemovesAKind() {
        val on = CalendarFilter().toggled(DayKind.LEAVE)
        assertEquals(setOf(DayKind.LEAVE), on.kinds)
        assertEquals(setOf(DayKind.LEAVE, DayKind.HOME), on.toggled(DayKind.HOME).kinds)
        assertTrue(on.toggled(DayKind.LEAVE).kinds.isEmpty())
    }

    @Test
    fun matches_withKinds_needsAShownPersonDoingOneOfThem() {
        val office = CalendarFilter(kinds = setOf(DayKind.OFFICE))
        assertTrue(CalendarLogic.matches(office, status(DayKind.OFFICE), status(DayKind.HOME)))
        assertTrue(CalendarLogic.matches(office, status(DayKind.HOME), status(DayKind.OFFICE)))
        assertFalse(CalendarLogic.matches(office, status(DayKind.HOME), status(DayKind.OFF)))
    }

    @Test
    fun matches_ignoresAPersonWhoIsNotShown() {
        val onlyMine = CalendarFilter(people = PeopleFilter.ME, kinds = setOf(DayKind.OFFICE))
        assertFalse(CalendarLogic.matches(onlyMine, status(DayKind.HOME), status(DayKind.OFFICE)))
        assertTrue(CalendarLogic.matches(onlyMine, status(DayKind.OFFICE), status(DayKind.HOME)))

        val onlyPartner = CalendarFilter(people = PeopleFilter.PARTNER, kinds = setOf(DayKind.OFFICE))
        assertTrue(CalendarLogic.matches(onlyPartner, status(DayKind.HOME), status(DayKind.OFFICE)))
        assertFalse(CalendarLogic.matches(onlyPartner, status(DayKind.OFFICE), status(DayKind.HOME)))
    }

    @Test
    fun matches_severalKinds_anyOfThemIsEnough() {
        val leaveOrHoliday = CalendarFilter(kinds = setOf(DayKind.LEAVE, DayKind.HOLIDAY))
        assertTrue(CalendarLogic.matches(leaveOrHoliday, status(DayKind.OFFICE), status(DayKind.HOLIDAY)))
        assertFalse(CalendarLogic.matches(leaveOrHoliday, status(DayKind.OFFICE), status(DayKind.HOME)))
    }

    // ---- weeks ------------------------------------------------------------------------------------

    @Test
    fun weekStart_isTheFirstDayOfTheWeekThatContainsTheDate() {
        val wednesday = mon.plusDays(2)
        assertEquals(mon, CalendarLogic.weekStart(wednesday, DayOfWeek.MONDAY))
        assertEquals(mon, CalendarLogic.weekStart(mon, DayOfWeek.MONDAY))
        assertEquals(mon, CalendarLogic.weekStart(mon.plusDays(6), DayOfWeek.MONDAY)) // Sunday still belongs to that week
        assertEquals(mon.minusDays(1), CalendarLogic.weekStart(wednesday, DayOfWeek.SUNDAY))
        assertEquals(mon.minusDays(2), CalendarLogic.weekStart(wednesday, DayOfWeek.SATURDAY))
    }

    @Test
    fun weekDays_areSevenConsecutiveDates_acrossAMonthEnd() {
        val days = CalendarLogic.weekDays(LocalDate.of(2027, 2, 26))
        assertEquals(7, days.size)
        assertEquals(LocalDate.of(2027, 3, 4), days.last())
        assertEquals(days, days.sorted())
    }

    // ---- agenda -----------------------------------------------------------------------------------

    @Test
    fun agenda_listsEveryDayFromTodayWhenNothingIsFiltered() {
        val agenda = CalendarLogic.agenda(board(), mon, 10, CalendarFilter())
        assertEquals(10, agenda.size)
        assertEquals(mon, agenda.first().date)
        assertEquals(mon.plusDays(9), agenda.last().date)
    }

    @Test
    fun agenda_withKinds_keepsOnlyMatchingDays() {
        // Over a 7-day stretch from Monday: Mon-Fri are office for both, Sat/Sun are off.
        val offDays = CalendarLogic.agenda(board(), mon, 7, CalendarFilter(kinds = setOf(DayKind.OFF)))
        assertEquals(listOf(mon.plusDays(5), mon.plusDays(6)), offDays.map { it.date })
    }

    @Test
    fun agenda_showsWhatEachPersonIsDoing() {
        val withChange = board(exceptions = listOf(home("bob", mon)))
        val first = CalendarLogic.agenda(withChange, mon, 1, CalendarFilter()).single()
        assertEquals(DayKind.OFFICE, first.mine.kind)
        assertEquals(DayKind.HOME, first.partners.kind)
    }

    @Test
    fun agenda_forOnePerson_onlyConsidersThatPersonsDays() {
        val bobHomeMonday = board(exceptions = listOf(home("bob", mon)))
        val filter = CalendarFilter(people = PeopleFilter.PARTNER, kinds = setOf(DayKind.HOME))
        assertEquals(listOf(mon), CalendarLogic.agenda(bobHomeMonday, mon, 7, filter).map { it.date })
        val mineFilter = CalendarFilter(people = PeopleFilter.ME, kinds = setOf(DayKind.HOME))
        assertTrue(CalendarLogic.agenda(bobHomeMonday, mon, 7, mineFilter).isEmpty())
    }

    @Test
    fun agenda_picksOutHolidays_forBothPartners() {
        val holiday = Holiday("h", mon.plusDays(2), "Holi", "alice", Instant.EPOCH, false)
        val days = CalendarLogic.agenda(board(holidays = listOf(holiday)), mon, 7, CalendarFilter(kinds = setOf(DayKind.HOLIDAY)))
        assertEquals(listOf(mon.plusDays(2)), days.map { it.date })
    }

    @Test
    fun agenda_ofZeroOrNegativeDays_isEmpty() {
        assertTrue(CalendarLogic.agenda(board(), mon, 0, CalendarFilter()).isEmpty())
        assertTrue(CalendarLogic.agenda(board(), mon, -3, CalendarFilter()).isEmpty())
    }

    @Test
    fun agenda_whenThePartnerHasNoPattern_theirDaysAreNotSet_andDoNotMatchAKindFilter() {
        val noPartnerWeek = board(bobPattern = null)
        val partnerOffice = CalendarFilter(people = PeopleFilter.PARTNER, kinds = setOf(DayKind.OFFICE))
        assertTrue(CalendarLogic.agenda(noPartnerWeek, mon, 7, partnerOffice).isEmpty())
        assertEquals(DayKind.UNSET, CalendarLogic.agenda(noPartnerWeek, mon, 1, CalendarFilter()).single().partners.kind)
    }
}
