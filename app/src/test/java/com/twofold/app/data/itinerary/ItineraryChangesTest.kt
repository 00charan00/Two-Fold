package com.twofold.app.data.itinerary

import com.twofold.app.data.local.ItineraryItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class ItineraryChangesTest {
    private val base = ItineraryItemEntity(
        id = "i1", coupleId = "c1", tripId = "t1", date = "2027-07-02", time = "19:30", title = "Dinner",
        place = "Alfama", notes = "", endTime = null, position = 0, createdBy = "alice", createdAtMs = 10L,
        updatedAtMs = 10L, pendingSync = false,
    )

    @Test
    fun identicalEntities_produceNoChanges_soNoWriteIsSent() {
        assertTrue(itineraryChanges(base, base.copy(pendingSync = true, updatedAtMs = 99L)).isEmpty())
    }

    @Test
    fun onlyChangedFieldsAreIncluded() {
        val changes = itineraryChanges(base, base.copy(title = "Late dinner", notes = "book ahead"))
        assertEquals(setOf(ItineraryFields.TITLE, ItineraryFields.NOTES), changes.keys)
    }

    @Test
    fun dateAndTime_areSentAsPlainText_neverAsATimestamp() {
        val changes = itineraryChanges(base, base.copy(date = "2027-07-03", time = "08:05"))
        assertEquals("2027-07-03", changes[ItineraryFields.DATE])
        assertEquals("08:05", changes[ItineraryFields.TIME])
    }

    @Test
    fun clearingTheTime_sendsAnExplicitNull() {
        val cleared = itineraryChanges(base, base.copy(time = null))
        assertTrue("clearing must be sent, not skipped", cleared.containsKey(ItineraryFields.TIME))
        assertNull(cleared[ItineraryFields.TIME])

        val set = itineraryChanges(base.copy(time = null), base)
        assertEquals("19:30", set[ItineraryFields.TIME])
    }

    @Test
    fun endTime_isSentAsText_andClearingItSendsAnExplicitNull() {
        val set = itineraryChanges(base, base.copy(endTime = "21:00"))
        assertEquals(setOf(ItineraryFields.END_TIME), set.keys)
        assertEquals("21:00", set[ItineraryFields.END_TIME])

        val cleared = itineraryChanges(base.copy(endTime = "21:00"), base)
        assertTrue("clearing must be sent, not skipped", cleared.containsKey(ItineraryFields.END_TIME))
        assertNull(cleared[ItineraryFields.END_TIME])
    }

    @Test
    fun movingAnItem_sendsOnlyItsPosition() {
        val changes = itineraryChanges(base, base.copy(position = 2))
        assertEquals(setOf(ItineraryFields.POSITION), changes.keys)
        assertEquals(2, changes[ItineraryFields.POSITION])
    }

    @Test
    fun identityFields_areNeverSent() {
        val changes = itineraryChanges(
            base,
            base.copy(id = "x", coupleId = "y", tripId = "other", createdBy = "bob", createdAtMs = 1L, title = "New"),
        )
        assertEquals(setOf(ItineraryFields.TITLE), changes.keys)
    }

    @Test
    fun timeText_isAlwaysHoursAndMinutesWithoutSeconds() {
        assertEquals("09:05", LocalTime.of(9, 5).toStorageText())
        assertEquals("00:00", LocalTime.MIDNIGHT.toStorageText())
        assertEquals("23:59", LocalTime.of(23, 59, 59).toStorageText())
    }
}
