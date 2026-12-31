package com.twofold.app.security

import org.junit.Assert.*
import org.junit.Test

class LockPolicyTest {
    private val grace = 30_000L
    private fun policy() = LockPolicy(graceMs = grace, externalFlowMs = 180_000L)

    @Test fun quickReturnDoesNotLock() {
        val p = policy(); p.onBackgrounded(1_000)
        assertFalse(p.shouldLockOnReturn(1_000 + grace - 1))
    }

    @Test fun returningAfterTheGracePeriodLocks() {
        val p = policy(); p.onBackgrounded(1_000)
        assertTrue(p.shouldLockOnReturn(1_000 + grace + 1))
    }

    @Test fun externalFlowSuppressesLockEvenWhenSlow() {
        val p = policy(); p.beginExternalFlow(1_000); p.onBackgrounded(1_500)
        assertFalse(p.shouldLockOnReturn(1_500 + 120_000)) // a slow file-picker session
    }

    @Test fun externalFlowGraceEventuallyExpires() {
        val p = policy(); p.beginExternalFlow(1_000); p.onBackgrounded(1_500)
        assertTrue(p.shouldLockOnReturn(1_000 + 180_000 + 10_000))
    }

    @Test fun neverBackgroundedNeverLocks() {
        assertFalse(policy().shouldLockOnReturn(999_999))
    }

    @Test fun eachBackgroundEventIsEvaluatedOnce() {
        val p = policy(); p.onBackgrounded(0)
        assertTrue(p.shouldLockOnReturn(100_000))
        assertFalse(p.shouldLockOnReturn(200_000)) // already handled; no second lock without another background
    }
}
