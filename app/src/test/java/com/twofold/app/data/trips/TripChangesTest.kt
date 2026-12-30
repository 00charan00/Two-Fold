package com.twofold.app.data.trips

import com.twofold.app.data.local.TripEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TripChangesTest {
    private val base = TripEntity(
        id = "t1", coupleId = "c1", name = "Summer in Lisbon", destination = "Lisbon",
        startDate = "2027-07-01", endDate = "2027-07-08", notes = "", status = "planning", createdBy = "alice",
        createdAtMs = 10L, updatedAtMs = 10L, pendingSync = false,
    )

    @Test
    fun identicalEntities_produceNoChanges_soNoWriteIsSent() {
        assertTrue(tripChanges(base, base.copy(pendingSync = true, updatedAtMs = 99L)).isEmpty())
    }

    @Test
    fun onlyChangedFieldsAreIncluded() {
        val changes = tripChanges(base, base.copy(name = "Lisbon", notes = "book the tram"))
        assertEquals(setOf(TripFields.NAME, TripFields.NOTES), changes.keys)
        assertEquals("book the tram", changes[TripFields.NOTES])
    }

    @Test
    fun changingTheStatus_sendsOnlyTheStatusKey() {
        val changes = tripChanges(base, base.copy(status = "cancelled"))
        assertEquals(setOf(TripFields.STATUS), changes.keys)
        assertEquals("cancelled", changes[TripFields.STATUS])
    }

    @Test
    fun dates_areSentAsPlainText_neverAsATimestamp() {
        val changes = tripChanges(base, base.copy(startDate = "2027-07-02", endDate = "2027-07-09"))
        assertEquals("2027-07-02", changes[TripFields.START_DATE])
        assertEquals("2027-07-09", changes[TripFields.END_DATE])
    }

    @Test
    fun identityAndServerFields_areNeverSent() {
        val changes = tripChanges(
            base,
            base.copy(id = "x", coupleId = "y", createdBy = "bob", createdAtMs = 1L, name = "New"),
        )
        assertEquals(setOf(TripFields.NAME), changes.keys)
    }
}
