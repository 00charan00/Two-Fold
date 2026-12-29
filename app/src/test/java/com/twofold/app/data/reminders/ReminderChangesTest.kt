package com.twofold.app.data.reminders

import com.twofold.app.data.local.ReminderEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ReminderChangesTest {
    private val base = ReminderEntity(
        id = "r1", coupleId = "c1", scope = "shared", ownerUid = "alice",
        title = "Pay rent", description = "", dueAtMs = 1_000L, anchorAtMs = 1_000L,
        recurrenceUnit = "NONE", recurrenceInterval = 1, remindBeforeMinutes = 0,
        completed = false, completedAtMs = null, createdBy = "alice", createdAtMs = 10L, updatedAtMs = 10L,
        pendingSync = false,
    )

    @Test
    fun identicalEntities_produceNoChanges_soNoWriteIsSent() {
        assertTrue(reminderChanges(base, base.copy(pendingSync = true, updatedAtMs = 99L)).isEmpty())
    }

    @Test
    fun onlyTheChangedFieldsAreIncluded() {
        val changes = reminderChanges(base, base.copy(title = "Pay rent today", remindBeforeMinutes = 30))
        assertEquals(setOf(ReminderFields.TITLE, ReminderFields.REMIND_BEFORE), changes.keys)
        assertEquals("Pay rent today", changes[ReminderFields.TITLE])
        assertEquals(30, changes[ReminderFields.REMIND_BEFORE])
    }

    @Test
    fun times_areSentAsInstants() {
        val changes = reminderChanges(base, base.copy(dueAtMs = 5_000L))
        assertEquals(Instant.ofEpochMilli(5_000L), changes[ReminderFields.DUE_AT])
    }

    @Test
    fun completing_setsCompletedAndTimestamp_andUncompletingClearsItToNull() {
        val done = base.copy(completed = true, completedAtMs = 7_000L)
        val completing = reminderChanges(base, done)
        assertEquals(true, completing[ReminderFields.COMPLETED])
        assertEquals(Instant.ofEpochMilli(7_000L), completing[ReminderFields.COMPLETED_AT])

        val undoing = reminderChanges(done, base)
        assertEquals(false, undoing[ReminderFields.COMPLETED])
        assertTrue(undoing.containsKey(ReminderFields.COMPLETED_AT))
        assertEquals(null, undoing[ReminderFields.COMPLETED_AT])
    }

    @Test
    fun immutableAndServerManagedFields_areNeverIncluded() {
        val changes = reminderChanges(
            base,
            base.copy(scope = "personal", ownerUid = "bob", createdBy = "bob", createdAtMs = 1L, updatedAtMs = 2L, id = "r1"),
        )
        assertFalse(changes.keys.any { it in setOf("scope", "ownerUid", "createdBy", "createdAt", "updatedAt") })
        assertTrue(changes.isEmpty())
    }
}
