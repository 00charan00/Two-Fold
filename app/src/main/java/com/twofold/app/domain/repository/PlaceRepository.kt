package com.twofold.app.domain.repository

import com.twofold.app.domain.model.Place
import com.twofold.app.domain.model.PlaceDraft
import com.twofold.app.domain.model.PlaceEdit
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * The couple's places for the active space. Reads come from the local database and update live; writes are saved
 * locally at once (`pendingSync`) and synchronised in the background. Failures carry a
 * [com.twofold.app.domain.model.PlaceException].
 */
interface PlaceRepository {
    fun observeAll(): Flow<List<Place>>

    suspend fun get(id: String): Place?

    /** Returns the new place's ID. */
    suspend fun create(draft: PlaceDraft): Result<String>

    /** Writes only the fields that changed; a no-op edit performs no write. */
    suspend fun update(id: String, edit: PlaceEdit): Result<Unit>

    /** Quick toggle from the list. */
    suspend fun setFavourite(id: String, favourite: Boolean): Result<Unit>

    /** Marks the place as visited on [date]; its planned date, if any, is cleared (it has happened). */
    suspend fun markVisited(id: String, date: LocalDate): Result<Unit>

    /**
     * Puts a visited place back to "want to go" (used by Undo): clears the visit date and rating, and restores the
     * [plannedOn] date it had before.
     */
    suspend fun markWanted(id: String, plannedOn: LocalDate? = null): Result<Unit>

    suspend fun delete(id: String): Result<Unit>
}
