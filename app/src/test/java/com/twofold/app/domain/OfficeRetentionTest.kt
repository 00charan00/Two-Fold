package com.twofold.app.domain

import com.twofold.app.domain.model.OfficeRetention
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class OfficeRetentionTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test
    fun quarterEndsAreTheLastDayOfMarchJuneSeptemberAndDecember() {
        assertEquals(d(2027, 3, 31), OfficeRetention.quarterEnd(d(2027, 1, 1)))
        assertEquals(d(2027, 3, 31), OfficeRetention.quarterEnd(d(2027, 3, 31)))
        assertEquals(d(2027, 6, 30), OfficeRetention.quarterEnd(d(2027, 4, 1)))
        assertEquals(d(2027, 9, 30), OfficeRetention.quarterEnd(d(2027, 8, 15)))
        assertEquals(d(2027, 12, 31), OfficeRetention.quarterEnd(d(2027, 12, 31)))
    }

    @Test
    fun schedulesAndOneDayChangesAreKeptThroughTheNextQuarter() {
        // Data from January to March goes after 30 June, April to June after 30 September, and so on.
        assertEquals(d(2027, 6, 30), OfficeRetention.keepQuarterRecordUntil(d(2027, 1, 1)))
        assertEquals(d(2027, 6, 30), OfficeRetention.keepQuarterRecordUntil(d(2027, 3, 31)))
        assertEquals(d(2027, 9, 30), OfficeRetention.keepQuarterRecordUntil(d(2027, 4, 1)))
        assertEquals(d(2028, 3, 31), OfficeRetention.keepQuarterRecordUntil(d(2027, 10, 20))) // across New Year
        assertEquals(d(2028, 3, 31), OfficeRetention.keepQuarterRecordUntil(d(2027, 12, 31)))
    }

    @Test
    fun aJanuaryToMarchScheduleStaysThrough30JuneAndGoesOn1July() {
        val end = d(2027, 3, 31)
        assertFalse(OfficeRetention.scheduleExpired(end, d(2027, 4, 1)))
        assertFalse(OfficeRetention.scheduleExpired(end, d(2027, 6, 30)))
        assertTrue(OfficeRetention.scheduleExpired(end, d(2027, 7, 1)))
    }

    @Test
    fun aScheduleThatRunsIntoTheNextQuarterIsJudgedByItsLastDay() {
        val end = d(2027, 4, 10) // starts in Q1, ends in Q2
        assertFalse(OfficeRetention.scheduleExpired(end, d(2027, 9, 30)))
        assertTrue(OfficeRetention.scheduleExpired(end, d(2027, 10, 1)))
    }

    @Test
    fun aOneDayChangeFollowsTheSameQuarterRule() {
        assertFalse(OfficeRetention.exceptionExpired(d(2027, 2, 2), d(2027, 6, 30)))
        assertTrue(OfficeRetention.exceptionExpired(d(2027, 2, 2), d(2027, 7, 1)))
    }

    @Test
    fun holidaysLeaveAndAllowancesAreKeptForTheirYearAndTheNext() {
        assertEquals(d(2028, 12, 31), OfficeRetention.keepYearRecordUntil(2027))
        // Data from 2027 goes on 1 January 2029.
        assertFalse(OfficeRetention.holidayExpired(d(2027, 1, 1), d(2028, 12, 31)))
        assertTrue(OfficeRetention.holidayExpired(d(2027, 1, 1), d(2029, 1, 1)))
        assertFalse(OfficeRetention.allowanceExpired(2027, d(2028, 12, 31)))
        assertTrue(OfficeRetention.allowanceExpired(2027, d(2029, 1, 1)))
        assertFalse(OfficeRetention.leaveExpired(d(2027, 5, 5), d(2028, 6, 1)))
        assertTrue(OfficeRetention.leaveExpired(d(2027, 5, 5), d(2029, 1, 1)))
    }

    @Test
    fun leaveThatRunsOverNewYearIsKeptAsLongAsTheLaterYear() {
        val end = d(2028, 1, 3) // 30 Dec 2027 - 3 Jan 2028
        assertFalse(OfficeRetention.leaveExpired(end, d(2029, 12, 31)))
        assertTrue(OfficeRetention.leaveExpired(end, d(2030, 1, 1)))
    }

    @Test
    fun theLeaveBalanceOfAYearNeverLosesItsInputsWhileThatYearIsTheCurrentOrThePreviousOne() {
        // Leave, holidays and the allowance of 2027 all survive at least until 2029, so 2027's balance (and the year before
        // the current one, which the screen can show) is always worked out from complete data.
        val today = d(2028, 7, 1)
        assertFalse(OfficeRetention.leaveExpired(d(2027, 12, 20), today))
        assertFalse(OfficeRetention.holidayExpired(d(2027, 1, 26), today))
        assertFalse(OfficeRetention.allowanceExpired(2027, today))
    }
}
