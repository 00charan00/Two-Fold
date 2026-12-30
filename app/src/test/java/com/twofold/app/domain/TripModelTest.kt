package com.twofold.app.domain

import com.twofold.app.domain.model.Trip
import com.twofold.app.domain.model.TripEdit
import com.twofold.app.domain.model.TripLogic
import com.twofold.app.domain.model.TripStatus
import com.twofold.app.domain.model.TripValidation
import com.twofold.app.domain.model.TripValidationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class TripModelTest {
    private val today = LocalDate.of(2026, 6, 10)

    private fun trip(
        id: String = "t",
        name: String = "Trip",
        start: LocalDate = LocalDate.of(2026, 6, 10),
        end: LocalDate = LocalDate.of(2026, 6, 12),
        status: TripStatus = TripStatus.UPCOMING,
    ) = Trip(
        id = id,
        name = name,
        destination = "Lisbon",
        startDate = start,
        endDate = end,
        notes = "",
        status = status,
        createdBy = "u1",
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
        pendingSync = false,
    )

    private fun edit(
        name: String = "Summer in Lisbon",
        destination: String = "Lisbon",
        start: LocalDate = LocalDate.of(2026, 7, 1),
        end: LocalDate = LocalDate.of(2026, 7, 8),
        notes: String = "",
    ) = TripEdit(name, destination, start, end, notes)

    // ---- validation -------------------------------------------------------------------------

    @Test
    fun validEdit_hasNoError() {
        assertNull(TripValidation.validate(edit()))
    }

    @Test
    fun blankNameOrDestination_isRejected() {
        assertEquals(TripValidationError.NameEmpty, TripValidation.validate(edit(name = "   ")))
        assertEquals(TripValidationError.DestinationEmpty, TripValidation.validate(edit(destination = " ")))
    }

    @Test
    fun overlongText_isRejected() {
        assertEquals(TripValidationError.NameTooLong, TripValidation.validate(edit(name = "x".repeat(81))))
        assertEquals(TripValidationError.DestinationTooLong, TripValidation.validate(edit(destination = "x".repeat(81))))
        assertEquals(TripValidationError.NotesTooLong, TripValidation.validate(edit(notes = "x".repeat(2001))))
        assertNull(TripValidation.validate(edit(name = "x".repeat(80), notes = "x".repeat(2000))))
    }

    @Test
    fun endBeforeStart_isRejected_butSameDayIsFine() {
        val day = LocalDate.of(2026, 7, 1)
        assertEquals(TripValidationError.EndBeforeStart, TripValidation.validate(edit(start = day, end = day.minusDays(1))))
        assertNull(TripValidation.validate(edit(start = day, end = day)))
    }

    @Test
    fun tripLongerThanAYear_isRejected() {
        val start = LocalDate.of(2026, 1, 1)
        assertNull(TripValidation.validate(edit(start = start, end = start.plusDays(365))))
        assertEquals(TripValidationError.TooLong, TripValidation.validate(edit(start = start, end = start.plusDays(366))))
    }

    @Test
    fun normalize_trimsText() {
        val clean = TripValidation.normalize(edit(name = "  Trip ", destination = " Rome  ", notes = " hi "))
        assertEquals("Trip", clean.name)
        assertEquals("Rome", clean.destination)
        assertEquals("hi", clean.notes)
    }

    // ---- duration and status ----------------------------------------------------------------

    @Test
    fun duration_countsBothEndDays() {
        assertEquals(1, trip(start = today, end = today).durationDays)
        assertEquals(3, trip(start = today, end = today.plusDays(2)).durationDays)
    }

    @Test
    fun duration_acrossMonthAndLeapDay() {
        val start = LocalDate.of(2028, 2, 28)
        assertEquals(3, trip(start = start, end = LocalDate.of(2028, 3, 1)).durationDays)
        assertEquals(2, trip(start = LocalDate.of(2026, 1, 31), end = LocalDate.of(2026, 2, 1)).durationDays)
    }

    @Test
    fun status_isOngoingOnFirstAndLastDay() {
        assertEquals(TripStatus.ONGOING, TripLogic.status(trip(start = today, end = today.plusDays(3)), today))
        assertEquals(TripStatus.ONGOING, TripLogic.status(trip(start = today.minusDays(3), end = today), today))
    }

    @Test
    fun status_upcomingAndCompleted() {
        assertEquals(TripStatus.UPCOMING, TripLogic.status(trip(start = today.plusDays(1), end = today.plusDays(4)), today))
        assertEquals(TripStatus.COMPLETED, TripLogic.status(trip(start = today.minusDays(5), end = today.minusDays(1)), today))
    }

    @Test
    fun status_beforeTheStartKeepsTheChosenPlanningOrUpcoming() {
        val future = today.plusDays(10) to today.plusDays(14)
        assertEquals(TripStatus.PLANNING, TripLogic.status(trip(start = future.first, end = future.second, status = TripStatus.PLANNING), today))
        assertEquals(TripStatus.UPCOMING, TripLogic.status(trip(start = future.first, end = future.second, status = TripStatus.UPCOMING), today))
    }

    @Test
    fun status_aPlanningTripAdvancesByItselfOnceItsDatesArrive() {
        val planning = TripStatus.PLANNING
        assertEquals(TripStatus.ONGOING, TripLogic.status(trip(start = today, end = today.plusDays(2), status = planning), today))
        assertEquals(TripStatus.COMPLETED, TripLogic.status(trip(start = today.minusDays(5), end = today.minusDays(1), status = planning), today))
    }

    @Test
    fun status_cancelledNeverChanges_whateverTheDates() {
        val cancelled = TripStatus.CANCELLED
        assertEquals(TripStatus.CANCELLED, TripLogic.status(trip(start = today.plusDays(3), end = today.plusDays(4), status = cancelled), today))
        assertEquals(TripStatus.CANCELLED, TripLogic.status(trip(start = today, end = today.plusDays(2), status = cancelled), today))
        assertEquals(TripStatus.CANCELLED, TripLogic.status(trip(start = today.minusDays(9), end = today.minusDays(5), status = cancelled), today))
    }

    @Test
    fun status_aTripMarkedCompletedOrOngoingByHandIsRespected() {
        val future = today.plusDays(5) to today.plusDays(8)
        assertEquals(TripStatus.COMPLETED, TripLogic.status(trip(start = future.first, end = future.second, status = TripStatus.COMPLETED), today))
        assertEquals(TripStatus.ONGOING, TripLogic.status(trip(start = future.first, end = future.second, status = TripStatus.ONGOING), today))
    }

    @Test
    fun statusKeys_roundTrip_andMatchTheSecurityRules() {
        TripStatus.entries.forEach { assertEquals(it, TripStatus.fromKey(it.key)) }
        assertNull(TripStatus.fromKey("done"))
        assertNull(TripStatus.fromKey(null))
        // Mirrors `d.status in [...]` in firestore.rules. If this fails, update the rules too.
        assertEquals(
            setOf("planning", "upcoming", "ongoing", "completed", "cancelled"),
            TripStatus.entries.map { it.key }.toSet(),
        )
    }

    @Test
    fun daysUntilStart_isNegativeOnceStarted() {
        assertEquals(5, TripLogic.daysUntilStart(trip(start = today.plusDays(5), end = today.plusDays(7)), today))
        assertEquals(0, TripLogic.daysUntilStart(trip(start = today, end = today), today))
        assertEquals(-2, TripLogic.daysUntilStart(trip(start = today.minusDays(2), end = today), today))
    }

    @Test
    fun dayNumber_isOneBasedAndNullOutsideTheTrip() {
        val t = trip(start = today.minusDays(1), end = today.plusDays(1))
        assertEquals(1, TripLogic.dayNumber(t, today.minusDays(1)))
        assertEquals(2, TripLogic.dayNumber(t, today))
        assertEquals(3, TripLogic.dayNumber(t, today.plusDays(1)))
        assertNull(TripLogic.dayNumber(t, today.minusDays(2)))
        assertNull(TripLogic.dayNumber(t, today.plusDays(2)))
    }

    @Test
    fun endAfterStartChange_keepsALaterEnd_andPullsAnEarlierEndToTheStart() {
        val end = LocalDate.of(2027, 7, 8)
        assertEquals(end, TripLogic.endAfterStartChange(LocalDate.of(2027, 7, 2), end))
        assertEquals(end, TripLogic.endAfterStartChange(end, end))
        assertEquals(LocalDate.of(2027, 7, 9), TripLogic.endAfterStartChange(LocalDate.of(2027, 7, 9), end))
    }

    @Test
    fun days_listsEveryDateInOrder() {
        val t = trip(start = LocalDate.of(2026, 12, 30), end = LocalDate.of(2027, 1, 2))
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 30),
                LocalDate.of(2026, 12, 31),
                LocalDate.of(2027, 1, 1),
                LocalDate.of(2027, 1, 2),
            ),
            TripLogic.days(t),
        )
    }

    // ---- ordering ---------------------------------------------------------------------------

    @Test
    fun ordered_planningSitsWithUpcomingByDate_andCancelledGoesLast() {
        val planning = trip("plan", start = today.plusDays(5), end = today.plusDays(6), status = TripStatus.PLANNING)
        val upcoming = trip("up", start = today.plusDays(9), end = today.plusDays(10))
        val cancelled = trip("cx", start = today.plusDays(1), end = today.plusDays(2), status = TripStatus.CANCELLED)
        val completed = trip("done", start = today.minusDays(9), end = today.minusDays(7))

        val ids = TripLogic.ordered(listOf(cancelled, completed, upcoming, planning), today).map { it.id }

        // Statuses group in the order Ongoing, Upcoming, Planning, Completed, Cancelled; dates order within each group.
        assertEquals(listOf("up", "plan", "done", "cx"), ids)
    }

    @Test
    fun ordered_ongoingThenUpcomingSoonestFirstThenPastMostRecentFirst() {
        val past1 = trip("past-old", start = today.minusDays(60), end = today.minusDays(55))
        val past2 = trip("past-new", start = today.minusDays(10), end = today.minusDays(8))
        val soon = trip("soon", start = today.plusDays(2), end = today.plusDays(4))
        val later = trip("later", start = today.plusDays(30), end = today.plusDays(35))
        val now = trip("now", start = today.minusDays(1), end = today.plusDays(1))

        val ids = TripLogic.ordered(listOf(past1, later, past2, now, soon), today).map { it.id }

        assertEquals(listOf("now", "soon", "later", "past-new", "past-old"), ids)
    }

    @Test
    fun ordered_isStableForTies() {
        val a = trip("b", name = "Alpha", start = today.plusDays(3), end = today.plusDays(4))
        val b = trip("a", name = "alpha", start = today.plusDays(3), end = today.plusDays(4))
        val c = trip("c", name = "Beta", start = today.plusDays(3), end = today.plusDays(4))

        assertEquals(listOf("a", "b", "c"), TripLogic.ordered(listOf(c, a, b), today).map { it.id })
    }
}
