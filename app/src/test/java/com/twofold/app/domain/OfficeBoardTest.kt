package com.twofold.app.domain

import com.twofold.app.domain.model.DayException
import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.DaySource
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.OfficeLogic
import com.twofold.app.domain.model.WorkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

class OfficeBoardTest {
    private val mon = LocalDate.of(2027, 3, 1) // a Monday
    private val sat = LocalDate.of(2027, 3, 6)

    private fun board(
        partnerPattern: Boolean = true,
        exceptions: List<DayException> = emptyList(),
        holidays: List<Holiday> = emptyList(),
        leaves: List<Leave> = emptyList(),
        partnerUid: String? = "bob",
    ): OfficeBoard {
        val patterns = buildMap {
            put("alice", OfficeLogic.defaultPattern("alice"))
            if (partnerPattern) put("bob", OfficeLogic.defaultPattern("bob"))
        }
        return OfficeBoard("alice", partnerUid, "Alice", "Bob", patterns, exceptions, holidays, leaves)
    }

    private fun exception(uid: String, date: LocalDate, mode: WorkMode) =
        DayException(uid, date, mode, "", Instant.EPOCH, false)

    private fun leave(uid: String, start: LocalDate, end: LocalDate, kind: LeaveKind = LeaveKind.ANNUAL) =
        Leave("l-$uid-$start", uid, start, end, kind, "", Instant.EPOCH, Instant.EPOCH, false)

    private fun holiday(date: LocalDate, by: String = "alice") = Holiday("h-$date-$by", date, "Holi", by, Instant.EPOCH, false)

    @Test
    fun eachPersonGetsTheirOwnStatus() {
        val b = board(exceptions = listOf(exception("alice", mon, WorkMode.HOME)))
        assertEquals(DayKind.HOME, b.mine(mon).kind)
        assertEquals(DayKind.OFFICE, b.partners(mon).kind) // Alice's exception must not leak to Bob
    }

    @Test
    fun leaveBelongsToOnePerson() {
        val b = board(leaves = listOf(leave("bob", mon, mon.plusDays(1))))
        assertEquals(DayKind.OFFICE, b.mine(mon).kind)
        assertEquals(DayKind.LEAVE, b.partners(mon).kind)
        assertEquals(1, b.leavesOf("bob").size)
        assertTrue(b.leavesOf("alice").isEmpty())
    }

    @Test
    fun aHolidayBelongsToThePersonWhoAddedIt() {
        // You work at different offices: Alice's holiday is not Bob's.
        val b = board(holidays = listOf(holiday(mon, by = "alice")))
        assertEquals(DayKind.HOLIDAY, b.mine(mon).kind)
        assertEquals(DayKind.OFFICE, b.partners(mon).kind)
        assertTrue(b.sharedFreeDays(mon, mon).isEmpty()) // only one of them is free
        assertEquals(1, b.holidaysOf("alice").size)
        assertTrue(b.holidaysOf("bob").isEmpty())
    }

    @Test
    fun bothHolidaysOnTheSameDayMakeItAFreeDayTogether() {
        val b = board(holidays = listOf(holiday(mon, by = "alice"), holiday(mon, by = "bob")))
        assertEquals(DayKind.HOLIDAY, b.mine(mon).kind)
        assertEquals(DayKind.HOLIDAY, b.partners(mon).kind)
        assertEquals(listOf(mon), b.sharedFreeDays(mon, mon))
    }

    @Test
    fun leaveUsedSkipsOnlyThePersonsOwnHolidays() {
        // Alice has leave Mon-Wed; Mon is HER holiday (not charged). Bob's holiday on Tue does not help Alice.
        val tue = mon.plusDays(1)
        val b = board(
            holidays = listOf(holiday(mon, by = "alice"), holiday(tue, by = "bob")),
            leaves = listOf(leave("alice", mon, mon.plusDays(2))),
        )
        assertEquals(200, b.leaveUsed("alice", 2027)[LeaveKind.ANNUAL])
    }

    @Test
    fun unknownPersonOrMissingPatternIsNotSetAndNeverFree() {
        val noPartner = board(partnerUid = null)
        assertEquals(DayKind.UNSET, noPartner.partners(sat).kind)
        assertTrue(noPartner.sharedFreeDays(sat, sat.plusDays(1)).isEmpty())

        val noPattern = board(partnerPattern = false)
        assertFalse(noPattern.hasPattern("bob"))
        assertEquals(DayKind.UNSET, noPattern.partners(mon).kind)
        assertTrue(noPattern.sharedFreeDays(sat, sat.plusDays(1)).isEmpty())
    }

    @Test
    fun sharedFreeDaysFindTheWeekend() {
        val b = board()
        assertEquals(listOf(sat, sat.plusDays(1)), b.sharedFreeDays(mon, mon.plusDays(6)))
    }

    @Test
    fun exceptionLookupAndSource() {
        val b = board(exceptions = listOf(exception("alice", mon, WorkMode.OFF)))
        assertNotNull(b.exceptionOf("alice", mon))
        assertNull(b.exceptionOf("alice", mon.plusDays(1)))
        assertNull(b.exceptionOf("bob", mon))
        assertEquals(DaySource.EXCEPTION, b.mine(mon).source)
        assertTrue(b.mine(mon).isFree)
    }

    @Test
    fun leaveUsedCountsOnlyWorkingDaysOfThatPerson() {
        // Mon 1 - Sun 7 March: five weekdays of leave; Alice's Sat/Sun are off so they do not count.
        val b = board(leaves = listOf(leave("alice", mon, mon.plusDays(6)), leave("bob", mon, mon)))
        assertEquals(500, b.leaveUsed("alice", 2027)[LeaveKind.ANNUAL])
        assertEquals(100, b.leaveUsed("bob", 2027)[LeaveKind.ANNUAL])
        assertEquals(0, b.leaveUsed(null, 2027)[LeaveKind.ANNUAL])
    }

    @Test
    fun emptyBoardIsAllUnknown() {
        val b = OfficeBoard.EMPTY
        assertEquals(DayKind.UNSET, b.mine(mon).kind)
        assertEquals(DayOfWeek.MONDAY, mon.dayOfWeek)
    }
}
