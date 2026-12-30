package com.twofold.app.domain.repository

import com.twofold.app.domain.model.Trip
import com.twofold.app.domain.model.TripEdit
import kotlinx.coroutines.flow.Flow

/**
 * The couple's trips for the active space. Reads come from the local database and update live; writes are saved
 * locally at once (`pendingSync`) and synchronised in the background. Failures carry a
 * [com.twofold.app.domain.model.TripException].
 */
interface TripRepository {
    fun observeAll(): Flow<List<Trip>>

    /** Emits null when the trip does not exist (or was deleted by your partner). */
    fun observe(id: String): Flow<Trip?>

    suspend fun get(id: String): Trip?

    /** Returns the new trip's ID. */
    suspend fun create(edit: TripEdit): Result<String>

    /** Writes only the fields that changed; a no-op edit performs no write. */
    suspend fun update(id: String, edit: TripEdit): Result<Unit>

    suspend fun delete(id: String): Result<Unit>
}
