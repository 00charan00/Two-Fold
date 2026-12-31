package com.twofold.app.security

/**
 * Decides whether the app should lock again when it returns to the foreground.
 *
 * Leaving the app for a moment (a file picker, the share sheet, a quick app switch) must not force a re-unlock and
 * lose the user's place, but the app must still lock when it was away for a while or the screen was turned off.
 *
 * Ported from Floralis. Nothing is locked yet: what to lock is decided in the last step of the cycle integration.
 */
class LockPolicy(private val graceMs: Long = DEFAULT_GRACE_MS, private val externalFlowMs: Long = EXTERNAL_FLOW_MS) {
    companion object {
        const val DEFAULT_GRACE_MS = 30_000L
        const val EXTERNAL_FLOW_MS = 180_000L
    }

    private var backgroundedAt: Long? = null
    private var graceUntil = 0L

    fun onBackgrounded(now: Long) { backgroundedAt = now }

    /** Call just before launching a system picker / share sheet that we know will return to the app. */
    fun beginExternalFlow(now: Long) { graceUntil = now + externalFlowMs }

    /** True if the app should be locked now that it is visible again. */
    fun shouldLockOnReturn(now: Long): Boolean {
        val left = backgroundedAt ?: return false
        backgroundedAt = null
        if (now <= graceUntil) return false
        return now - left > graceMs
    }
}
