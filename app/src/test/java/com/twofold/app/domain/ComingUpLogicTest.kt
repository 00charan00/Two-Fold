package com.twofold.app.domain

import com.twofold.app.domain.model.ComingUpKind
import com.twofold.app.domain.model.ComingUpLogic
import com.twofold.app.domain.model.ImportantDate
import com.twofold.app.domain.model.ImportantDateKind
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

class ComingUpLogicTest {
    private val zone = ZoneId.of("UTC")
    private val today = LocalDate.of(2026, 6, 10)

    private fun reminder(id: String, due: String, done: Boolean = false) = Reminder(
        id = id, scope = ReminderScope.SHARED, ownerUid = "me", title = id, description = "", dueAt = Instant.parse(due), anchorAt = Instant.parse(due),
        recurrence = Recurrence.NONE, remindBeforeMinutes = 0, completed = done, completedAt = null, createdBy = "me",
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

    private fun build(
        reminders: List<Reminder> = emptyList(),
        dates: List<ImportantDate> = emptyList(),
        trips: List<Trip> = emptyList(),
        leaves: List<Leave> = emptyList(),
    ) = ComingUpLogic.build(reminders, dates, trips, emptyList(), leaves, "me", today, zone)

    @Test
    fun overdueFirstThenByDateAndDoneOrFarOnesAreLeftOut() {
        val items = build(
            reminders = listOf(
                reminder("later", "2026-06-12T09:00:00Z"),
                reminder("overdue", "2026-06-08T09:00:00Z"),
                reminder("done", "2026-06-11T09:00:00Z", done = true),
                reminder("far", "2026-07-30T09:00:00Z"),
                reminder("today", "2026-06-10T18:00:00Z"),
            ),
        )
        assertEquals(listOf("overdue", "today", "later"), items.map { it.title })
        assertTrue(items.first().overdue)
        assertEquals(today, items.first().date)
    }

    @Test
    fun aRunningTripShowsAsOngoingTodayAndACancelledOneNot() {
        val items = build(trips = listOf(trip("2026-06-08", "2026-06-12")))
        assertEquals(1, items.size)
        assertTrue(items.single().ongoing)
        assertEquals(ComingUpKind.TRIP, items.single().kind)
        assertTrue(build(trips = listOf(trip("2026-06-11", "2026-06-12", TripStatus.CANCELLED))).isEmpty())
        assertTrue(build(trips = listOf(trip("2026-06-01", "2026-06-05"))).isEmpty())
    }

    @Test
    fun leaveKnowsWhoseItIs() {
        val items = build(leaves = listOf(leave("me", "2026-06-11", "2026-06-12"), leave("partner", "2026-06-13", "2026-06-13")))
        assertEquals(listOf(false, true), items.map { it.partners })
    }

    @Test
    fun aBirthdayInTheWindowAppears() {
        val birthday = ImportantDate(
            id = "d", kind = ImportantDateKind.BIRTHDAY, title = "Birthday", date = LocalDate.of(1995, 6, 14), yearly = true,
            createdBy = "me", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, pendingSync = false,
        )
        val items = build(dates = listOf(birthday))
        assertEquals(LocalDate.of(2026, 6, 14), items.single().date)
        assertEquals(ComingUpKind.SPECIAL_DAY, items.single().kind)
    }

    @Test
    fun theListIsCapped() {
        val many = (0 until 12).map { reminder("r$it", "2026-06-11T0${it % 10}:00:00Z") }
        assertEquals(ComingUpLogic.LIMIT, build(reminders = many).size)
        assertFalse(build().isNotEmpty())
    }
}
