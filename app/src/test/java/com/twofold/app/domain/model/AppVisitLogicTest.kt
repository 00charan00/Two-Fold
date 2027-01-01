package com.twofold.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class AppVisitLogicTest {
    private val zone = ZoneId.of("UTC")

    private fun visitOn(day: LocalDate, uid: String = "alice") = AppVisit(
        id = day.toString() + uid,
        ownerUid = uid,
        visitedAt = day.atTime(10, 0).atZone(zone).toInstant(),
    )

    @Test
    fun visitFromToday_isNeverExpired() {
        val today = LocalDate.of(2027, 1, 7)
        assertFalse(AppVisitLogic.isExpired(visitOn(today), today, zone))
    }

    @Test
    fun visitFromYesterday_isStillShown_throughTheNextNight() {
        val monday = LocalDate.of(2027, 1, 4)
        val tuesday = monday.plusDays(1)
        assertFalse(AppVisitLogic.isExpired(visitOn(monday), tuesday, zone))
    }

    @Test
    fun visitFromTwoDaysAgo_isExpired() {
        val monday = LocalDate.of(2027, 1, 4)
        val wednesday = monday.plusDays(2)
        assertTrue(AppVisitLogic.isExpired(visitOn(monday), wednesday, zone))
    }

    @Test
    fun onDay_keepsOnlyThatPersonsVisitsFromThatDay_sortedByTime() {
        val today = LocalDate.of(2027, 1, 7)
        val early = AppVisit("1", "alice", today.atTime(8, 0).atZone(zone).toInstant())
        val late = AppVisit("2", "alice", today.atTime(20, 0).atZone(zone).toInstant())
        val partner = AppVisit("3", "bob", today.atTime(9, 0).atZone(zone).toInstant())
        val yesterday = AppVisit("4", "alice", today.minusDays(1).atTime(9, 0).atZone(zone).toInstant())

        val result = AppVisitLogic.onDay(listOf(late, partner, yesterday, early), "alice", today, zone)

        assertEquals(listOf(early, late), result)
    }

    @Test
    fun isExpired_usesTheGivenZone_notUtc() {
        // In UTC this instant is already 2027-01-05, but in UTC-05:00 it is still the 4th locally.
        val instant = Instant.parse("2027-01-05T02:00:00Z")
        val twoLocalDaysLater = LocalDate.of(2027, 1, 6)
        assertTrue(AppVisitLogic.isExpired(AppVisit("1", "alice", instant), twoLocalDaysLater, ZoneId.of("-05:00")))
        assertFalse(AppVisitLogic.isExpired(AppVisit("1", "alice", instant), twoLocalDaysLater, ZoneId.of("UTC")))
    }
}
