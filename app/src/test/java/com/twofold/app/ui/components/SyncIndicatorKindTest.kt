package com.twofold.app.ui.components

import com.twofold.app.domain.model.SyncFailure
import com.twofold.app.domain.model.SyncStatus
import com.twofold.app.domain.model.SyncSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncIndicatorKindTest {
    private fun status(summary: SyncSummary, pending: Int = 0, failure: SyncFailure? = null) = SyncStatus(summary, pending, failure)

    @Test
    fun eachSyncStateHasItsOwnLook() {
        assertEquals(SyncIndicatorKind.SYNCED_DOT, syncIndicatorKind(status(SyncSummary.SYNCED)))
        assertEquals(SyncIndicatorKind.SYNCING_DOT, syncIndicatorKind(status(SyncSummary.SYNCING, pending = 2)))
        assertEquals(SyncIndicatorKind.ERROR_HEXAGON, syncIndicatorKind(status(SyncSummary.FAILED, failure = SyncFailure.WriteRejected)))
        assertEquals(SyncIndicatorKind.OFFLINE_ICON, syncIndicatorKind(status(SyncSummary.OFFLINE, pending = 3)))
    }

    @Test
    fun onlySyncingAndErrorBlink() {
        assertTrue(SyncIndicatorKind.SYNCING_DOT.blinks)
        assertTrue(SyncIndicatorKind.ERROR_HEXAGON.blinks)
        assertFalse(SyncIndicatorKind.SYNCED_DOT.blinks)
        assertFalse(SyncIndicatorKind.OFFLINE_ICON.blinks)
    }

    @Test
    fun everySummaryIsCovered() {
        SyncSummary.entries.forEach { summary ->
            syncIndicatorKind(status(summary, failure = if (summary == SyncSummary.FAILED) SyncFailure.Other else null))
        }
    }
}
