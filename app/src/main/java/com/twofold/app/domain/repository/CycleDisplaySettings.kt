package com.twofold.app.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Settings that only affect how this phone shows the cycle. They are never synced: each person's own settings stay on
 * their own phone (and are kept per account, so another person signing in on the same phone starts with the defaults).
 */
interface CycleDisplaySettings {
    /** "Safe days" (an estimate, her only). Off until she switches it on herself. */
    fun safeDaysEnabled(uid: String): Flow<Boolean>

    suspend fun setSafeDaysEnabled(uid: String, enabled: Boolean)
}
