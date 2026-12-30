package com.twofold.app.data.itinerary

import com.google.android.gms.tasks.Tasks
import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.data.local.ItineraryItemEntity
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Remote side of itinerary writes. An interface so repository logic can be tested without Firebase. */
interface ItineraryRemote {
    fun create(space: ActiveSpace, entity: ItineraryItemEntity): RemoteWrite

    /** [changes] holds only the fields that changed (see [itineraryChanges]). */
    fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite

    fun delete(space: ActiveSpace, id: String): RemoteWrite

    /** Deletes many items (used when their trip is deleted), in batches. */
    fun deleteAll(space: ActiveSpace, ids: List<String>): RemoteWrite
}

/**
 * Writes are issued without waiting for the server: the SDK applies them locally at once, queues them durably
 * and retries until the server answers. Edits use `update` with only the changed fields, so an edit to an item the
 * partner already deleted fails instead of silently re-creating it ("delete wins").
 */
@Singleton
class FirestoreItineraryRemote @Inject constructor(
    private val paths: FirestorePaths,
    private val db: FirebaseFirestore,
) : ItineraryRemote {

    override fun create(space: ActiveSpace, entity: ItineraryItemEntity): RemoteWrite {
        val task = paths.itineraryItem(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.itineraryItem(space.coupleId, id).update(changes.toItineraryFirestoreUpdate())
        return RemoteWrite { task.await() }
    }

    override fun delete(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.itineraryItem(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }

    override fun deleteAll(space: ActiveSpace, ids: List<String>): RemoteWrite {
        // A Firestore batch holds at most 500 writes; stay well below it.
        val tasks = ids.chunked(BATCH_SIZE).map { chunk ->
            db.batch().also { batch -> chunk.forEach { batch.delete(paths.itineraryItem(space.coupleId, it)) } }.commit()
        }
        return RemoteWrite { Tasks.whenAll(tasks).await() }
    }

    private companion object {
        const val BATCH_SIZE = 400
    }
}
