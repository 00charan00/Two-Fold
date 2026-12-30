package com.twofold.app.data.packing

import com.twofold.app.data.local.PackingItemEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackingChangesTest {
    private val base = PackingItemEntity(
        id = "p1", coupleId = "c1", tripId = "t1", name = "Passport", packed = false,
        createdBy = "alice", createdAtMs = 10L, updatedAtMs = 10L, pendingSync = false,
    )

    @Test
    fun identicalEntities_produceNoChanges_soNoWriteIsSent() {
        assertTrue(packingChanges(base, base.copy(pendingSync = true, updatedAtMs = 99L)).isEmpty())
    }

    @Test
    fun ticking_sendsOnlyThePackedFlag() {
        val changes = packingChanges(base, base.copy(packed = true))
        assertEquals(setOf(PackingFields.PACKED), changes.keys)
        assertEquals(true, changes[PackingFields.PACKED])
    }

    @Test
    fun renaming_sendsOnlyTheName_soItMergesWithTheOtherPartnerTicking() {
        val changes = packingChanges(base, base.copy(name = "Passports"))
        assertEquals(setOf(PackingFields.NAME), changes.keys)
        assertEquals("Passports", changes[PackingFields.NAME])
    }

    @Test
    fun identityFields_areNeverSent() {
        val changes = packingChanges(
            base,
            base.copy(id = "x", coupleId = "y", tripId = "other", createdBy = "bob", createdAtMs = 1L, packed = true),
        )
        assertEquals(setOf(PackingFields.PACKED), changes.keys)
    }
}
