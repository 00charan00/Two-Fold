package com.twofold.app.data.expenses

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.data.local.ExpenseEntity
import com.twofold.app.data.local.TripBudgetEntity
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Remote side of expense writes. An interface so repository logic can be tested without Firebase. */
interface ExpenseRemote {
    fun create(space: ActiveSpace, entity: ExpenseEntity): RemoteWrite

    /** [changes] holds only the fields that changed (see [expenseChanges]). */
    fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite

    fun delete(space: ActiveSpace, id: String): RemoteWrite

    /** Deletes many expenses (used when their trip is deleted), in batches. */
    fun deleteAll(space: ActiveSpace, ids: List<String>): RemoteWrite
}

/** Remote side of budget writes. The document id is the trip id. */
interface BudgetRemote {
    fun create(space: ActiveSpace, entity: TripBudgetEntity): RemoteWrite

    /** [changes] holds only the fields that changed (see [budgetChanges]). */
    fun update(space: ActiveSpace, tripId: String, changes: Map<String, Any?>): RemoteWrite

    fun delete(space: ActiveSpace, tripId: String): RemoteWrite
}

/**
 * Writes are issued without waiting for the server: the SDK applies them locally at once, queues them durably and
 * retries until the server answers. Edits use `update` with only the changed fields, so an edit to an expense the
 * partner already deleted fails instead of silently re-creating it ("delete wins").
 */
@Singleton
class FirestoreExpenseRemote @Inject constructor(
    private val paths: FirestorePaths,
    private val db: FirebaseFirestore,
) : ExpenseRemote {

    override fun create(space: ActiveSpace, entity: ExpenseEntity): RemoteWrite {
        val task = paths.expense(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.expense(space.coupleId, id).update(changes.withServerUpdateTime())
        return RemoteWrite { task.await() }
    }

    override fun delete(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.expense(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }

    override fun deleteAll(space: ActiveSpace, ids: List<String>): RemoteWrite {
        val tasks = ids.chunked(BATCH_SIZE).map { chunk ->
            db.batch().also { batch -> chunk.forEach { batch.delete(paths.expense(space.coupleId, it)) } }.commit()
        }
        return RemoteWrite { Tasks.whenAll(tasks).await() }
    }

    private companion object {
        /** A Firestore batch holds at most 500 writes; stay well below it. */
        const val BATCH_SIZE = 400
    }
}

@Singleton
class FirestoreBudgetRemote @Inject constructor(
    private val paths: FirestorePaths,
) : BudgetRemote {

    override fun create(space: ActiveSpace, entity: TripBudgetEntity): RemoteWrite {
        val task = paths.tripBudget(space.coupleId, entity.tripId).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun update(space: ActiveSpace, tripId: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.tripBudget(space.coupleId, tripId).update(changes.withServerUpdateTime())
        return RemoteWrite { task.await() }
    }

    override fun delete(space: ActiveSpace, tripId: String): RemoteWrite {
        val task = paths.tripBudget(space.coupleId, tripId).delete()
        return RemoteWrite { task.await() }
    }
}
