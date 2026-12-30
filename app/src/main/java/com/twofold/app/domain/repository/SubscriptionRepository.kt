package com.twofold.app.domain.repository

import com.twofold.app.domain.model.Subscription
import com.twofold.app.domain.model.SubscriptionEdit
import kotlinx.coroutines.flow.Flow

/**
 * The couple's subscriptions for the active space (always shared). Reads come from the local database and update live;
 * writes are saved locally at once (`pendingSync`) and synchronised in the background. Failures carry a
 * [com.twofold.app.domain.model.SubscriptionException].
 */
interface SubscriptionRepository {
    fun observeAll(): Flow<List<Subscription>>

    suspend fun get(id: String): Subscription?

    /** Returns the new subscription's ID. */
    suspend fun create(edit: SubscriptionEdit): Result<String>

    /** Writes only the fields that changed; a no-op edit performs no write. */
    suspend fun update(id: String, edit: SubscriptionEdit): Result<Unit>

    /** The due payment was made: the next billing date moves to the following cycle. Active subscriptions only. */
    suspend fun markRenewed(id: String): Result<Unit>

    /** Puts an earlier state back (Undo of [markRenewed]); keeps dates, so it is a plain edit of those fields. */
    suspend fun restoreRenewal(id: String, previous: Subscription): Result<Unit>

    suspend fun delete(id: String): Result<Unit>
}
