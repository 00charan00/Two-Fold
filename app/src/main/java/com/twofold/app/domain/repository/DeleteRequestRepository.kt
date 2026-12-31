package com.twofold.app.domain.repository

import com.twofold.app.domain.model.DeleteRequest
import kotlinx.coroutines.flow.Flow

/** Requests to delete shared items, from either partner, newest first. See [com.twofold.app.data.approvals.DeleteApprovals]. */
interface DeleteRequestRepository {
    fun observeAll(): Flow<List<DeleteRequest>>

    /**
     * The partner's request: really deletes the item (and, for a trip, everything it owns), then removes the request.
     * If the item is already gone the request is simply removed.
     */
    suspend fun approve(request: DeleteRequest): Result<Unit>

    /** Declining the partner's request, or cancelling your own: the item stays. */
    suspend fun remove(request: DeleteRequest)
}
