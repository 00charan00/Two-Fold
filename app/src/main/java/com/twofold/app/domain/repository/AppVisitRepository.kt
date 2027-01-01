package com.twofold.app.domain.repository

import com.twofold.app.domain.model.AppVisit
import kotlinx.coroutines.flow.Flow

/**
 * Every app-open timestamp for the couple (both people), kept only for a short window (see
 * [com.twofold.app.domain.model.AppVisitLogic]). Both partners always see each other's visits; there is no setting
 * to turn this off.
 */
interface AppVisitRepository {
    fun observeAll(): Flow<List<AppVisit>>

    /** Records that the signed-in person opened the app right now. Does nothing if nobody is signed in yet. */
    suspend fun logVisit()

    /** Deletes this phone's own visits that are outside the retention window. Safe to call often. */
    suspend fun purgeMineIfExpired()
}
