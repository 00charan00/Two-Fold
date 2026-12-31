package com.twofold.app.domain

import com.twofold.app.domain.model.CalendarInputs
import com.twofold.app.domain.model.CalendarOwner
import com.twofold.app.domain.model.CalendarSource
import com.twofold.app.domain.model.DayException
import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.HomeCalendarLogic
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.WeeklyPattern
import com.twofold.app.domain.model.WorkMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class HomeCalendarPeriodOfficeTest {
    private val zone = ZoneId.of("UTC")
    private val from = LocalDate.of(2026, 6, 1)
    private val to = LocalDate.of(2026, 6, 30)

    @Test
    fun periodDaysAreMineOnHerPhoneAndPartnersOnHis() {
        val periods = listOf(PeriodRecord(id = "p", start = "2026-06-10", end = "2026-06-12"))
        val girl = HomeCalendarLogic.events(CalendarInputs("me", periods = periods, periodOwnerIsMe = true), from, to, zone)
        assertEquals(listOf(10, 11, 12), girl.filter { it.source == CalendarSource.PERIOD }.map { it.date.dayOfMonth })
        assertTrue(girl.all { it.owner == CalendarOwner.MINE })
        val boy = HomeCalendarLogic.events(CalendarInputs("me", periods = periods, periodOwnerIsMe = false), from, to, zone)
        assertTrue(boy.all { it.owner == CalendarOwner.PARTNER })
    }

    @Test
    fun noPeriodDaysWhenGenderIsUnknown() {
        val periods = listOf(PeriodRecord(id = "p", start = "2026-06-10", end = "2026-06-12"))
        assertTrue(HomeCalendarLogic.events(CalendarInputs("me", periods = periods, periodOwnerIsMe = null), from, to, zone).isEmpty())
    }

    @Test
    fun anOpenPeriodStopsAtToday() {
        val periods = listOf(PeriodRecord(id = "p", start = "2026-06-10"))
        val events = HomeCalendarLogic.events(
            CalendarInputs("me", periods = periods, periodOwnerIsMe = true, usualPeriodDays = 5, today = LocalDate.of(2026, 6, 11)),
            from, to, zone,
        )
        assertEquals(listOf(10, 11), events.map { it.date.dayOfMonth })
    }

    @Test
    fun officeShowsOfficeAndHomeForBothAndSkipsUsualDaysOff() {
        val week = mapOf(
            DayOfWeek.MONDAY to WorkMode.OFFICE, DayOfWeek.TUESDAY to WorkMode.HOME, DayOfWeek.WEDNESDAY to WorkMode.OFF,
            DayOfWeek.THURSDAY to WorkMode.OFF, DayOfWeek.FRIDAY to WorkMode.OFF, DayOfWeek.SATURDAY to WorkMode.OFF, DayOfWeek.SUNDAY to WorkMode.OFF,
        )
        val pattern = { uid: String -> WeeklyPattern(uid, week, Instant.EPOCH, false) }
        val oneOff = DayException("partner", LocalDate.of(2026, 6, 3), WorkMode.OFF, "", Instant.EPOCH, false)
        val board = OfficeBoard("me", "partner", "Sharu", "Boy", mapOf("me" to pattern("me"), "partner" to pattern("partner")), listOf(oneOff), emptyList(), emptyList())
        val events = HomeCalendarLogic.events(CalendarInputs("me", board = board), LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 7), zone)
            .filter { it.source == CalendarSource.OFFICE }
        // Mon 1 office, Tue 2 home (both people), Wed 3 only the partner's one-day Off.
        assertEquals(5, events.size)
        val mon = events.filter { it.date.dayOfMonth == 1 }
        assertEquals(setOf("Sharu", "Boy"), mon.map { it.title }.toSet())
        assertTrue(mon.all { it.officeKind == DayKind.OFFICE })
        assertTrue(events.filter { it.date.dayOfMonth == 2 }.all { it.officeKind == DayKind.HOME })
        val wed = events.filter { it.date.dayOfMonth == 3 }
        assertEquals(1, wed.size)
        assertEquals(DayKind.OFF, wed.single().officeKind)
        assertEquals(CalendarOwner.PARTNER, wed.single().owner)
    }
}
