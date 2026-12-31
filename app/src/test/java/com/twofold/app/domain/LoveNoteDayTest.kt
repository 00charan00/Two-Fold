package com.twofold.app.domain

import com.twofold.app.domain.model.LoveNote
import com.twofold.app.domain.model.LoveNoteLogic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class LoveNoteDayTest {
    private fun note(uid: String, written: String) = LoveNote(
        authorUid = uid, text = "hi", createdAt = Instant.parse(written), updatedAt = Instant.parse(written),
        heartedAt = null, pendingSync = false,
    )

    private val today = LocalDate.of(2027, 3, 10)

    @Test
    fun aNoteLastsForTheDayItWasWritten() {
        val zone = ZoneId.of("UTC")
        assertTrue(LoveNoteLogic.isCurrent(note("a", "2027-03-10T00:00:00Z"), today, zone))
        assertTrue(LoveNoteLogic.isCurrent(note("a", "2027-03-10T23:59:00Z"), today, zone))
        assertFalse(LoveNoteLogic.isCurrent(note("a", "2027-03-09T23:59:59Z"), today, zone))
    }

    @Test
    fun theDayIsTheOneOnThePhonesClock() {
        // 20:00 UTC on 9 March is already 10 March in India, so it counts as today there and as yesterday in UTC.
        val written = note("a", "2027-03-09T20:00:00Z")
        assertTrue(LoveNoteLogic.isCurrent(written, today, ZoneId.of("Asia/Kolkata")))
        assertFalse(LoveNoteLogic.isCurrent(written, today, ZoneId.of("UTC")))
    }

    @Test
    fun onlyCurrentNotesAreKept() {
        val zone = ZoneId.of("UTC")
        val kept = LoveNoteLogic.current(listOf(note("a", "2027-03-10T05:00:00Z"), note("b", "2027-03-08T05:00:00Z")), today, zone)
        assertEquals(listOf("a"), kept.map { it.authorUid })
    }
}
