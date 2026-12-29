package com.twofold.app.data.bucket

import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.data.local.BucketItemEntity
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Remote side of bucket-item writes. An interface so repository logic can be tested without Firebase. */
interface BucketRemote {
    fun create(space: ActiveSpace, entity: BucketItemEntity): RemoteWrite

    /** [changes] holds only the fields that changed (see [bucketChanges]). */
    fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite

    fun delete(space: ActiveSpace, id: String): RemoteWrite
}

/**
 * Writes are issued without waiting for the server: the SDK applies them locally at once, queues them durably
 * and retries until the server answers. Edits use `update` with only the changed fields, so an edit to an item the
 * partner already deleted fails instead of silently re-creating it ("delete wins").
 */
@Singleton
class FirestoreBucketRemote @Inject constructor(
    private val paths: FirestorePaths,
) : BucketRemote {

    override fun create(space: ActiveSpace, entity: BucketItemEntity): RemoteWrite {
        val task = paths.bucketItem(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.bucketItem(space.coupleId, id).update(changes.toBucketFirestoreUpdate())
        return RemoteWrite { task.await() }
    }

    override fun delete(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.bucketItem(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }
}
