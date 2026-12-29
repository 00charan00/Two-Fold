package com.twofold.app.domain

import com.twofold.app.domain.model.Recurrence
import com.twofold.app.domain.model.RecurrenceUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class RecurrenceCalculatorTest {
    private val utc = ZoneId.of("UTC")
    private val newYork = ZoneId.of("America/New_York")

    private fun at(zone: ZoneId, text: String): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()
    private fun Instant.local(zone: ZoneId): String = atZone(zone).toLocalDateTime().toString()

    private fun next(anchor: String, recurrence: Recurrence, after: String, zone: ZoneId = utc): String? =
        RecurrenceCalculator.nextAfter(at(zone, anchor), recurrence, at(zone, after), zone)?.local(zone)

    @Test
    fun nonRecurring_hasNoNextOccurrence() {
        assertNull(next("2027-01-01T09:00", Recurrence.NONE, "2027-01-01T10:00"))
    }

    @Test
    fun daily_returnsTheNextDay() {
        assertEquals("2027-01-02T09:00", next("2027-01-01T09:00", Recurrence.DAILY, "2027-01-01T09:00"))
        assertEquals("2027-01-02T09:00", next("2027-01-01T09:00", Recurrence.DAILY, "2027-01-01T20:00"))
    }

    @Test
    fun theAnchorItselfCountsAsTheFirstOccurrence() {
        assertEquals("2027-01-10T09:00", next("2027-01-10T09:00", Recurrence.DAILY, "2027-01-05T00:00"))
    }

    @Test
    fun missedOccurrences_areSkipped() {
        // Completed on 10 Jan though due on 1 Jan: the next one is in the future, not 2 Jan.
        assertEquals("2027-01-11T09:00", next("2027-01-01T09:00", Recurrence.DAILY, "2027-01-10T15:00"))
    }

    @Test
    fun weekly_keepsTheWeekday() {
        assertEquals("2027-01-11T09:00", next("2027-01-04T09:00", Recurrence.WEEKLY, "2027-01-04T09:00"))
    }

    @Test
    fun customInterval_everyThreeDays_andEveryTwoWeeks() {
        assertEquals("2027-01-07T08:30", next("2027-01-01T08:30", Recurrence(RecurrenceUnit.DAY, 3), "2027-01-04T08:30"))
        assertEquals("2027-01-29T08:30", next("2027-01-01T08:30", Recurrence(RecurrenceUnit.WEEK, 2), "2027-01-15T08:30"))
    }

    @Test
    fun monthly_doesNotDriftAfterAShortMonth() {
        val anchor = "2027-01-31T09:00"
        assertEquals("2027-02-28T09:00", next(anchor, Recurrence.MONTHLY, "2027-01-31T09:00"))
        assertEquals("2027-03-31T09:00", next(anchor, Recurrence.MONTHLY, "2027-02-28T09:00"))
        assertEquals("2027-04-30T09:00", next(anchor, Recurrence.MONTHLY, "2027-03-31T09:00"))
    }

    @Test
    fun monthly_acrossLeapYear() {
        assertEquals("2028-02-29T09:00", next("2028-01-31T09:00", Recurrence.MONTHLY, "2028-01-31T09:00"))
    }

    @Test
    fun everyThreeMonths() {
        assertEquals("2027-04-15T12:00", next("2027-01-15T12:00", Recurrence(RecurrenceUnit.MONTH, 3), "2027-01-15T12:00"))
    }

    @Test
    fun localTimeIsKeptAcrossDaylightSavingChanges() {
        // US clocks spring forward on 14 March 2027; 09:00 local must stay 09:00 local.
        val result = RecurrenceCalculator.nextAfter(
            at(newYork, "2027-03-13T09:00"), Recurrence.DAILY, at(newYork, "2027-03-13T09:00"), newYork,
        )!!
        assertEquals("2027-03-14T09:00", result.local(newYork))
        // ...which is only 23 real hours later.
        assertEquals(23L * 3600, result.epochSecond - at(newYork, "2027-03-13T09:00").epochSecond)
    }

    @Test
    fun aTimeThatDoesNotExistThatDay_movesForwardInsteadOfFailing() {
        // 02:30 does not exist in New York on 14 March 2027 (02:00 -> 03:00).
        val result = RecurrenceCalculator.nextAfter(
            at(newYork, "2027-03-13T02:30"), Recurrence.DAILY, at(newYork, "2027-03-13T02:30"), newYork,
        )!!
        assertEquals("2027-03-14T03:30", result.local(newYork))
    }

    @Test
    fun farFutureLookups_areFast_andCorrect() {
        // Ten years of a daily reminder: must not walk 3,650 steps one at a time to be correct, and must be exact.
        assertEquals("2037-01-02T09:00", next("2027-01-01T09:00", Recurrence.DAILY, "2037-01-01T10:00"))
    }

    @Test
    fun invalidInterval_isTreatedAsNoRecurrence() {
        assertNull(next("2027-01-01T09:00", Recurrence(RecurrenceUnit.DAY, 0), "2027-01-01T10:00"))
    }
}
