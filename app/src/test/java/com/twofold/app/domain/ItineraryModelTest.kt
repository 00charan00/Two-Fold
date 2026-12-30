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
        position: Int = 0,
    ) = ItineraryItem(
        id = id, tripId = "t", date = date, time = time, title = "Item $id", place = "", notes = "", position = position,
        createdBy = "u1", createdAt = Instant.ofEpochMilli(createdAtMs), updatedAt = Instant.EPOCH, pendingSync = false,
    )

    private fun edit(
        title: String = "Dinner",
        place: String = "",
        notes: String = "",
        date: LocalDate = start,
        time: LocalTime? = LocalTime.of(19, 30),
        endTime: LocalTime? = null,
    ) = ItineraryEdit(date = date, time = time, title = title, place = place, notes = notes, endTime = endTime)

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
    fun endTime_mustBeLaterThanTheStart() {
        assertNull(ItineraryValidation.validate(edit(endTime = LocalTime.of(21, 0)), start, end))
        assertEquals(
            ItineraryValidationError.EndNotAfterStart,
            ItineraryValidation.validate(edit(endTime = LocalTime.of(19, 30)), start, end),
        )
        assertEquals(
            ItineraryValidationError.EndNotAfterStart,
            ItineraryValidation.validate(edit(endTime = LocalTime.of(18, 0)), start, end),
        )
        // One minute later is enough; the last minute of the day is allowed.
        assertNull(ItineraryValidation.validate(edit(endTime = LocalTime.of(19, 31)), start, end))
        assertNull(ItineraryValidation.validate(edit(time = LocalTime.of(23, 0), endTime = LocalTime.of(23, 59)), start, end))
    }

    @Test
    fun endTime_needsAStartTime() {
        assertEquals(
            ItineraryValidationError.EndWithoutStart,
            ItineraryValidation.validate(edit(time = null, endTime = LocalTime.of(20, 0)), start, end),
        )
        assertNull(ItineraryValidation.validate(edit(time = null, endTime = null), start, end))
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

    // ---- reordering -------------------------------------------------------------------------

    @Test
    fun ordered_usesPositionToSettleItemsThatShareATime() {
        val first = item("first", time = LocalTime.of(19, 0), createdAtMs = 50, position = 0)
        val second = item("second", time = LocalTime.of(19, 0), createdAtMs = 10, position = 1)
        // `second` was created earlier but placed after `first`.
        assertEquals(listOf("first", "second"), ItineraryLogic.ordered(listOf(second, first)).map { it.id })
    }

    @Test
    fun ordered_timeStillBeatsPosition() {
        val late = item("late", time = LocalTime.of(20, 0), position = 0)
        val early = item("early", time = LocalTime.of(9, 0), position = 5)
        assertEquals(listOf("early", "late"), ItineraryLogic.ordered(listOf(late, early)).map { it.id })
    }

    @Test
    fun nextPosition_isOnePastTheHighest_andZeroForAnEmptyDay() {
        assertEquals(0, ItineraryLogic.nextPosition(emptyList()))
        assertEquals(1, ItineraryLogic.nextPosition(listOf(item("a", position = 0))))
        assertEquals(8, ItineraryLogic.nextPosition(listOf(item("a", position = 3), item("b", position = 7))))
    }

    @Test
    fun move_swapsTwoAllDayItems() {
        val a = item("a", position = 0)
        val b = item("b", position = 1)
        val down = ItineraryLogic.move(listOf(a, b), "a", up = false)
        assertEquals(setOf("a" to 1, "b" to 0), down?.toSet())
        val up = ItineraryLogic.move(listOf(a, b), "b", up = true)
        assertEquals(setOf("a" to 1, "b" to 0), up?.toSet())
    }

    @Test
    fun move_cannotGoPastTheEndOfItsGroup() {
        val a = item("a", position = 0)
        val b = item("b", position = 1)
        assertNull(ItineraryLogic.move(listOf(a, b), "a", up = true))
        assertNull(ItineraryLogic.move(listOf(a, b), "b", up = false))
    }

    @Test
    fun move_neverSwapsItemsAtDifferentTimes() {
        val allDay = item("all", position = 0)
        val morning = item("morning", time = LocalTime.of(9, 0), position = 0)
        val evening = item("evening", time = LocalTime.of(19, 0), position = 0)
        val day = listOf(allDay, morning, evening)
        day.forEach { entry ->
            assertNull("${entry.id} is alone at its time", ItineraryLogic.move(day, entry.id, up = true))
            assertNull("${entry.id} is alone at its time", ItineraryLogic.move(day, entry.id, up = false))
        }
    }

    @Test
    fun move_onlyShufflesWithinItsOwnTimeGroup() {
        val a = item("a", time = LocalTime.of(19, 0), position = 0)
        val b = item("b", time = LocalTime.of(19, 0), position = 1)
        val c = item("c", time = LocalTime.of(19, 0), position = 2)
        val other = item("other", time = LocalTime.of(9, 0), position = 0)
        val moves = ItineraryLogic.move(listOf(a, b, c, other), "c", up = true)
        // c goes between a and b: a stays 0, c becomes 1, b becomes 2. `other` is untouched.
        assertEquals(setOf("c" to 1, "b" to 2), moves?.toSet())
    }

    @Test
    fun move_settlesOldItemsThatAllHavePositionZero() {
        // Items saved before positions existed all read as 0 and are ordered by creation time.
        val a = item("a", createdAtMs = 1)
        val b = item("b", createdAtMs = 2)
        val moves = ItineraryLogic.move(listOf(a, b), "b", up = true)
        // b moves before a: b -> 0 (unchanged), a -> 1.
        assertEquals(listOf("a" to 1), moves)
        assertTrue(ItineraryLogic.canMove(listOf(a, b), "b", up = true))
        assertTrue(!ItineraryLogic.canMove(listOf(a, b), "a", up = true))
    }

    @Test
    fun move_ofAnUnknownItemDoesNothing() {
        assertNull(ItineraryLogic.move(listOf(item("a")), "missing", up = true))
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
