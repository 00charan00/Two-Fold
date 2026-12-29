package com.twofold.app.domain.repository

import com.twofold.app.domain.model.BucketDraft
import com.twofold.app.domain.model.BucketEdit
import com.twofold.app.domain.model.BucketItem
import kotlinx.coroutines.flow.Flow

/**
 * Bucket list and wishlist for the active couple space. Reads come from the local database and update live;
 * writes are saved locally at once (`pendingSync`) and synchronised in the background. Failures carry a
 * [com.twofold.app.domain.model.BucketException].
 */
interface BucketRepository {
    /** Shared items plus the user's own personal items. */
    fun observeAll(): Flow<List<BucketItem>>

    suspend fun get(id: String): BucketItem?

    /** Returns the new item's ID. */
    suspend fun create(draft: BucketDraft): Result<String>

    /** Writes only the fields that changed; a no-op edit performs no write. */
    suspend fun update(id: String, edit: BucketEdit): Result<Unit>

    suspend fun setCompleted(id: String, completed: Boolean): Result<Unit>

    suspend fun delete(id: String): Result<Unit>
}
