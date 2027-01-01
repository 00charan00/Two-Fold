package com.twofold.app.domain

import com.twofold.app.domain.model.CalendarInputs
import com.twofold.app.domain.model.CalendarOwner
import com.twofold.app.domain.model.CalendarSource
import com.twofold.app.domain.model.HomeCalendarFilter
import com.twofold.app.domain.model.HomeCalendarLogic
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.Recurrence
import com.twofold.app.domain.model.Reminder
import com.twofold.app.domain.model.ReminderScope
import com.twofold.app.domain.model.Trip
import com.twofold.app.domain.model.TripStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class HomeCalendarLogicTest {
    private val zone = ZoneId.of("UTC")
    private val from = LocalDate.of(2026, 6, 1)
    private val to = LocalDate.of(2026, 6, 30)

    private fun reminder(id: String, scope: ReminderScope, owner: String, due: String, done: Boolean = false) = Reminder(
        id = id, scope = scope, ownerUid = owner, title = id, description = "", dueAt = Instant.parse(due), anchorAt = Instant.parse(due),
        recurrence = Recurrence.NONE, remindBeforeMinutes = 0, completed = done, completedAt = null, createdBy = owner,
        createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, pendingSync = false,
    )

    private fun trip(start: String, end: String, status: TripStatus = TripStatus.UPCOMING) = Trip(
        id = "t", name = "Goa", destination = "Goa", startDate = LocalDate.parse(start), endDate = LocalDate.parse(end), notes = "",
        status = status, createdBy = "me", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, pendingSync = false,
    )

    private fun leave(uid: String, start: String, end: String) = Leave(
        id = "l", uid = uid, startDate = LocalDate.parse(start), endDate = LocalDate.parse(end), kind = LeaveKind.ANNUAL, note = "",
        createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, pendingSync = false,
    )

    @Test
    fun remindersGetTheRightColourAndSkipDoneOnes() {
        val inputs = CalendarInputs(
            meUid = "me",
            reminders = listOf(
                reminder("shared", ReminderScope.SHARED, "partner", "2026-06-10T09:30:00Z"),
                reminder("mine", ReminderScope.PERSONAL, "me", "2026-06-10T10:00:00Z"),
                reminder("theirs", ReminderScope.PERSONAL, "partner", "2026-06-11T10:00:00Z"),
                reminder("done", ReminderScope.SHARED, "me", "2026-06-12T10:00:00Z", done = true),
                reminder("outside", ReminderScope.SHARED, "me", "2026-07-02T10:00:00Z"),
            ),
        )
        val events = HomeCalendarLogic.events(inputs, from, to, zone)
        assertEquals(listOf("shared", "mine", "theirs"), events.map { it.title })
        assertEquals(listOf(CalendarOwner.SHARED, CalendarOwner.MINE, CalendarOwner.PARTNER), events.map { it.owner })
    }

    @Test
    fun aTripAppearsOnEachDayAndIsClippedToTheWindow() {
        val inputs = CalendarInputs(meUid = "me", trips = listOf(trip("2026-05-30", "2026-06-02")))
        val days = HomeCalendarLogic.events(inputs, from, to, zone).map { it.date }
        assertEquals(listOf(LocalDate.of(2026, 6, 1), LocalDate.of(2026, 6, 2)), days)
    }

    @Test
    fun aCancelledTripIsLeftOut() {
        val inputs = CalendarInputs(meUid = "me", trips = listOf(trip("2026-06-03", "2026-06-04", TripStatus.CANCELLED)))
        assertTrue(HomeCalendarLogic.events(inputs, from, to, zone).isEmpty())
    }

    @Test
    fun leaveAndHolidaysAreColouredByWhoOwnsThem() {
        // You work at different offices, so a holiday belongs to the person who added it, like leave does.
        val inputs = CalendarInputs(
            meUid = "me",
            leaves = listOf(leave("me", "2026-06-05", "2026-06-05"), leave("partner", "2026-06-06", "2026-06-06")),
            holidays = listOf(
                Holiday("h", LocalDate.of(2026, 6, 7), "Diwali", "me", Instant.EPOCH, false),
                Holiday("h2", LocalDate.of(2026, 6, 8), "Ugadi", "partner", Instant.EPOCH, false),
            ),
        )
        val events = HomeCalendarLogic.events(inputs, from, to, zone)
        assertEquals(
            listOf(CalendarOwner.MINE, CalendarOwner.PARTNER, CalendarOwner.MINE, CalendarOwner.PARTNER),
            events.map { it.owner },
        )
        assertEquals(
            listOf(CalendarSource.LEAVE, CalendarSource.LEAVE, CalendarSource.HOLIDAY, CalendarSource.HOLIDAY),
            events.map { it.source },
        )
    }

    @Test
    fun filterHidesWhatIsSwitchedOff() {
        val inputs = CalendarInputs(
            meUid = "me",
            reminders = listOf(reminder("r", ReminderScope.PERSONAL, "me", "2026-06-10T09:00:00Z")),
            holidays = listOf(Holiday("h", LocalDate.of(2026, 6, 10), "Holi", "partner", Instant.EPOCH, false)),
        )
        val events = HomeCalendarLogic.events(inputs, from, to, zone)
        val day = LocalDate.of(2026, 6, 10)

        assertEquals(2, HomeCalendarLogic.byDay(events, HomeCalendarFilter())[day]?.size)

        val noPartnerColour = HomeCalendarFilter().toggle(CalendarOwner.PARTNER)
        assertTrue(noPartnerColour.isActive)
        assertEquals(listOf("r"), HomeCalendarLogic.byDay(events, noPartnerColour)[day]?.map { it.title })

        val noReminders = HomeCalendarFilter().toggle(CalendarSource.REMINDER)
        assertEquals(listOf("Holi"), HomeCalendarLogic.byDay(events, noReminders)[day]?.map { it.title })

        assertFalse(noPartnerColour.toggle(CalendarOwner.PARTNER).isActive)
    }

    @Test
    fun anEmptyWindowGivesNothing() {
        assertTrue(HomeCalendarLogic.events(CalendarInputs(meUid = "me"), to, from, zone).isEmpty())
    }
}
