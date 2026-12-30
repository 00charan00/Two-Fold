package com.twofold.app.domain

import com.twofold.app.domain.model.ItineraryEdit
import com.twofold.app.domain.model.ItineraryItem
import com.twofold.app.domain.model.ItineraryLogic
import com.twofold.app.domain.model.ItineraryValidation
import com.twofold.app.domain.model.ItineraryValidationError
import com.twofold.app.domain.model.Trip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

class ItineraryModelTest {
    private val start = LocalDate.of(2027, 7, 1)
    private val end = LocalDate.of(2027, 7, 3)

    private val trip = Trip(
        id = "t", name = "Lisbon", destination = "Lisbon", startDate = start, endDate = end, notes = "",
        createdBy = "u1", createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, pendingSync = false,
    )

    private fun item(
        id: String,
        date: LocalDate = start,
        time: LocalTime? = null,
        createdAtMs: Long = 0,
    ) = ItineraryItem(
        id = id, tripId = "t", date = date, time = time, title = "Item $id", place = "", notes = "",
        createdBy = "u1", createdAt = Instant.ofEpochMilli(createdAtMs), updatedAt = Instant.EPOCH, pendingSync = false,
    )

    private fun edit(
        title: String = "Dinner",
        place: String = "",
        notes: String = "",
        date: LocalDate = start,
    ) = ItineraryEdit(date = date, time = LocalTime.of(19, 30), title = title, place = place, notes = notes)

    // ---- validation -------------------------------------------------------------------------

    @Test
    fun validEdit_hasNoError() {
        assertNull(ItineraryValidation.validate(edit(), start, end))
    }

    @Test
    fun blankTitle_isRejected() {
        assertEquals(ItineraryValidationError.TitleEmpty, ItineraryValidation.validate(edit(title = "  "), start, end))
    }

    @Test
    fun overlongText_isRejected_andBoundariesAreAccepted() {
        assertEquals(ItineraryValidationError.TitleTooLong, ItineraryValidation.validate(edit(title = "x".repeat(121)), start, end))
        assertEquals(ItineraryValidationError.PlaceTooLong, ItineraryValidation.validate(edit(place = "x".repeat(121)), start, end))
        assertEquals(ItineraryValidationError.NotesTooLong, ItineraryValidation.validate(edit(notes = "x".repeat(1001)), start, end))
        assertNull(
            ItineraryValidation.validate(edit(title = "x".repeat(120), place = "y".repeat(120), notes = "z".repeat(1000)), start, end),
        )
    }

    @Test
    fun date_mustBeOneOfTheTripDays_includingTheFirstAndLast() {
        assertNull(ItineraryValidation.validate(edit(date = start), start, end))
        assertNull(ItineraryValidation.validate(edit(date = end), start, end))
        assertEquals(
            ItineraryValidationError.DateOutsideTrip,
            ItineraryValidation.validate(edit(date = start.minusDays(1)), start, end),
        )
        assertEquals(
            ItineraryValidationError.DateOutsideTrip,
            ItineraryValidation.validate(edit(date = end.plusDays(1)), start, end),
        )
    }

    @Test
    fun normalize_trimsText() {
        val clean = ItineraryValidation.normalize(edit(title = " Dinner ", place = " Alfama ", notes = " book "))
        assertEquals("Dinner", clean.title)
        assertEquals("Alfama", clean.place)
        assertEquals("book", clean.notes)
    }

    // ---- ordering and layout ----------------------------------------------------------------

    @Test
    fun ordered_putsAllDayItemsFirst_thenTimesInOrder_thenCreationOrder() {
        val allDayLate = item("a", createdAtMs = 20)
        val allDayEarly = item("b", createdAtMs = 10)
        val morning = item("c", time = LocalTime.of(9, 0))
        val evening = item("d", time = LocalTime.of(19, 30))
        val eveningLater = item("e", time = LocalTime.of(19, 30), createdAtMs = 5)

        val ids = ItineraryLogic.ordered(listOf(evening, morning, allDayLate, eveningLater, allDayEarly)).map { it.id }

        // All-day items first (b was created before a); then 09:00; then the two 19:30 items, oldest first (d, then e).
        assertEquals(listOf("b", "a", "c", "d", "e"), ids)
    }

    @Test
    fun ordered_isStableForFullTies_byId() {
        val ids = ItineraryLogic.ordered(listOf(item("b"), item("a"), item("c"))).map { it.id }
        assertEquals(listOf("a", "b", "c"), ids)
    }

    @Test
    fun midnightSortsBeforeNoon_andAfterAllDayItems() {
        val allDay = item("all")
        val midnight = item("mid", time = LocalTime.MIDNIGHT)
        val noon = item("noon", time = LocalTime.NOON)
        assertEquals(listOf("all", "mid", "noon"), ItineraryLogic.ordered(listOf(noon, midnight, allDay)).map { it.id })
    }

    @Test
    fun schedule_hasEveryTripDay_evenEmptyOnes_withOneBasedNumbers() {
        val schedule = ItineraryLogic.schedule(trip, listOf(item("x", date = start.plusDays(1))))

        assertEquals(listOf(start, start.plusDays(1), end), schedule.days.map { it.date })
        assertEquals(listOf(1, 2, 3), schedule.days.map { it.dayNumber })
        assertEquals(listOf(0, 1, 0), schedule.days.map { it.items.size })
        assertTrue(schedule.outsideTrip.isEmpty())
    }

    @Test
    fun schedule_keepsItemsOutsideTheTripVisible_notDropped() {
        val before = item("before", date = start.minusDays(2))
        val after = item("after", date = end.plusDays(1))
        val inside = item("inside", date = end)

        val schedule = ItineraryLogic.schedule(trip, listOf(after, inside, before))

        assertEquals(listOf("before", "after"), schedule.outsideTrip.map { it.id })
        assertEquals(listOf("inside"), schedule.days.last().items.map { it.id })
    }

    @Test
    fun schedule_ordersItemsWithinADay() {
        val dinner = item("dinner", time = LocalTime.of(20, 0))
        val breakfast = item("breakfast", time = LocalTime.of(8, 0))
        val note = item("note")

        val day = ItineraryLogic.schedule(trip, listOf(dinner, breakfast, note)).days.first()

        assertEquals(listOf("note", "breakfast", "dinner"), day.items.map { it.id })
    }

    @Test
    fun suggestedDate_isTodayDuringTheTrip_otherwiseTheFirstDay() {
        assertEquals(start.plusDays(1), ItineraryLogic.suggestedDate(trip, start.plusDays(1)))
        assertEquals(start, ItineraryLogic.suggestedDate(trip, start))
        assertEquals(end, ItineraryLogic.suggestedDate(trip, end))
        assertEquals(start, ItineraryLogic.suggestedDate(trip, start.minusDays(10)))
        assertEquals(start, ItineraryLogic.suggestedDate(trip, end.plusDays(10)))
    }
}
