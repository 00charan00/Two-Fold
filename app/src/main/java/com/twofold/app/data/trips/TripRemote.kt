package com.twofold.app.data.trips

import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.data.local.TripEntity
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Remote side of trip writes. An interface so repository logic can be tested without Firebase. */
interface TripRemote {
    fun create(space: ActiveSpace, entity: TripEntity): RemoteWrite

    /** [changes] holds only the fields that changed (see [tripChanges]). */
    fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite

    fun delete(space: ActiveSpace, id: String): RemoteWrite
}

/**
 * Writes are issued without waiting for the server: the SDK applies them locally at once, queues them durably
 * and retries until the server answers. Edits use `update` with only the changed fields, so an edit to a trip the
 * partner already deleted fails instead of silently re-creating it ("delete wins").
 */
@Singleton
class FirestoreTripRemote @Inject constructor(
    private val paths: FirestorePaths,
) : TripRemote {

    override fun create(space: ActiveSpace, entity: TripEntity): RemoteWrite {
        val task = paths.trip(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.trip(space.coupleId, id).update(changes.toTripFirestoreUpdate())
        return RemoteWrite { task.await() }
    }

    override fun delete(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.trip(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }
}
