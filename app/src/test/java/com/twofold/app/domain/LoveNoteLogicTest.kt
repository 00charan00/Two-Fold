package com.twofold.app.domain

import com.twofold.app.domain.model.LoveNote
import com.twofold.app.domain.model.LoveNoteLogic
import com.twofold.app.domain.model.LoveNoteValidationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class LoveNoteLogicTest {
    private fun note(author: String) = LoveNote(author, "hi from $author", Instant.EPOCH, Instant.EPOCH, null, false)

    @Test
    fun validate_emptyAndTooLong() {
        assertEquals(LoveNoteValidationError.Empty, LoveNoteLogic.validate("   "))
        assertEquals(LoveNoteValidationError.TooLong, LoveNoteLogic.validate("x".repeat(281)))
        assertNull(LoveNoteLogic.validate("x".repeat(280)))
        assertNull(LoveNoteLogic.validate("  ${"x".repeat(280)}  ")) // spaces around do not count
    }

    @Test
    fun split_findsMineAndMyPartners() {
        val notes = listOf(note("alice"), note("bob"))
        val split = LoveNoteLogic.split(notes, myUid = "alice", partnerUid = "bob")
        assertEquals("alice", split.mine?.authorUid)
        assertEquals("bob", split.partners?.authorUid)
    }

    @Test
    fun split_withoutAPartnerOrIdentityShowsNothingOfTheirs() {
        val notes = listOf(note("alice"), note("bob"))
        assertNull(LoveNoteLogic.split(notes, myUid = "alice", partnerUid = null).partners)
        assertNull(LoveNoteLogic.split(notes, myUid = null, partnerUid = null).mine)
        assertNull(LoveNoteLogic.split(listOf(note("alice")), "alice", "bob").partners)
    }
}
