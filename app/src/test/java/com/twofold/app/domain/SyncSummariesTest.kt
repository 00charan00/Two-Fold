package com.twofold.app.domain

import com.twofold.app.domain.model.SyncFailure
import com.twofold.app.domain.model.SyncSummaries
import com.twofold.app.domain.model.SyncSummary
import org.junit.Assert.assertEquals
import org.junit.Test

class SyncSummariesTest {
    @Test
    fun synced_onlyWhenOnlineAndNothingPending() {
        assertEquals(SyncSummary.SYNCED, SyncSummaries.of(online = true, pendingCount = 0, failure = null))
    }

    @Test
    fun pendingChanges_whileOnline_areSyncing_notSynced() {
        assertEquals(SyncSummary.SYNCING, SyncSummaries.of(online = true, pendingCount = 3, failure = null))
    }

    @Test
    fun offline_isReported_evenWithPendingChanges() {
        assertEquals(SyncSummary.OFFLINE, SyncSummaries.of(online = false, pendingCount = 0, failure = null))
        assertEquals(SyncSummary.OFFLINE, SyncSummaries.of(online = false, pendingCount = 5, failure = null))
    }

    @Test
    fun failure_alwaysWins_soItIsNeverHidden() {
        SyncFailure.entries.forEach { failure ->
            assertEquals(SyncSummary.FAILED, SyncSummaries.of(online = true, pendingCount = 0, failure = failure))
            assertEquals(SyncSummary.FAILED, SyncSummaries.of(online = false, pendingCount = 2, failure = failure))
        }
    }
}
