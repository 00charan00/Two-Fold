package com.twofold.app.data.bucket

import com.twofold.app.data.local.BucketItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class BucketChangesTest {
    private val base = BucketItemEntity(
        id = "b1", coupleId = "c1", scope = "shared", ownerUid = "alice", kind = "bucket",
        title = "Northern lights", description = "", notes = "", category = "travel", priority = "medium",
        targetDate = null, completed = false, completedAtMs = null, createdBy = "alice", createdAtMs = 10L,
        updatedAtMs = 10L, pendingSync = false,
    )

    @Test
    fun identicalEntities_produceNoChanges_soNoWriteIsSent() {
        assertTrue(bucketChanges(base, base.copy(pendingSync = true, updatedAtMs = 99L)).isEmpty())
    }

    @Test
    fun onlyChangedFieldsAreIncluded() {
        val changes = bucketChanges(base, base.copy(title = "Aurora", priority = "high", category = "Date nights"))
        assertEquals(setOf(BucketFields.TITLE, BucketFields.PRIORITY, BucketFields.CATEGORY), changes.keys)
        assertEquals("Date nights", changes[BucketFields.CATEGORY])
    }

    @Test
    fun targetDate_isSentAsPlainText_neverAsATimestamp() {
        val set = bucketChanges(base, base.copy(targetDate = "2027-03-15"))
        assertEquals("2027-03-15", set[BucketFields.TARGET_DATE])

        val cleared = bucketChanges(base.copy(targetDate = "2027-03-15"), base)
        assertTrue("clearing must send an explicit null", cleared.containsKey(BucketFields.TARGET_DATE))
        assertNull(cleared[BucketFields.TARGET_DATE])
    }

    @Test
    fun completing_setsFlagAndTimestamp_andReopeningClearsTheTimestamp() {
        val done = base.copy(completed = true, completedAtMs = 7_000L)
        val completing = bucketChanges(base, done)
        assertEquals(true, completing[BucketFields.COMPLETED])
        assertEquals(Instant.ofEpochMilli(7_000L), completing[BucketFields.COMPLETED_AT])

        val reopening = bucketChanges(done, base)
        assertEquals(false, reopening[BucketFields.COMPLETED])
        assertTrue(reopening.containsKey(BucketFields.COMPLETED_AT))
        assertNull(reopening[BucketFields.COMPLETED_AT])
    }

    @Test
    fun identityAndServerManagedFields_areNeverIncluded() {
        val changes = bucketChanges(
            base,
            base.copy(scope = "personal", ownerUid = "bob", createdBy = "bob", createdAtMs = 1L, updatedAtMs = 2L),
        )
        assertTrue(changes.isEmpty())
        assertFalse(changes.keys.any { it in setOf("scope", "ownerUid", "createdBy", "createdAt", "updatedAt") })
    }

    @Test
    fun isoDateCheck_acceptsRealDatesOnly() {
        assertTrue(isIsoDate("2027-03-15"))
        assertTrue(isIsoDate("2028-02-29"))
        assertFalse(isIsoDate("2027-02-29"))
        assertFalse(isIsoDate("15/03/2027"))
        assertFalse(isIsoDate(""))
    }
}
