package com.twofold.app.domain.repository

import com.twofold.app.domain.model.WatchDraft
import com.twofold.app.domain.model.WatchEdit
import com.twofold.app.domain.model.WatchItem
import com.twofold.app.domain.model.WatchStatus
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * The couple's watchlist for the active space. Reads come from the local database and update live; writes are saved
 * locally at once (`pendingSync`) and synchronised in the background. Failures carry a
 * [com.twofold.app.domain.model.WatchException].
 */
interface WatchRepository {
    fun observeAll(): Flow<List<WatchItem>>

    suspend fun get(id: String): WatchItem?

    /** Returns the new entry's ID. */
    suspend fun create(draft: WatchDraft): Result<String>

    /** Writes only the fields that changed; a no-op edit performs no write. */
    suspend fun update(id: String, edit: WatchEdit): Result<Unit>

    /**
     * Quick status change from the list (and its Undo). [watchedOn] and [rating] are kept only where they apply to
     * [status] (see [com.twofold.app.domain.model.WatchValidation.progress]).
     */
    suspend fun changeStatus(id: String, status: WatchStatus, watchedOn: LocalDate?, rating: Int): Result<Unit>

    suspend fun delete(id: String): Result<Unit>
}
