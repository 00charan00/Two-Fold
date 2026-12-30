package com.twofold.app.data.subscriptions

import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.mirrorCollection
import com.twofold.app.data.local.SubscriptionDao
import com.twofold.app.data.local.SubscriptionEntity
import com.twofold.app.data.local.TwoFoldDatabase
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Remote side of subscription writes. An interface so repository logic can be tested without Firebase. */
interface SubscriptionRemote {
    fun create(space: ActiveSpace, entity: SubscriptionEntity): RemoteWrite

    /** [changes] holds only the fields that changed (see [subscriptionChanges]). */
    fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite

    fun delete(space: ActiveSpace, id: String): RemoteWrite
}

/**
 * Writes are issued without waiting for the server: the SDK applies them locally at once, queues them durably and
 * retries until the server answers. Edits use `update` with only the changed fields, so an edit to a subscription the
 * partner already deleted fails instead of silently re-creating it ("delete wins").
 */
@Singleton
class FirestoreSubscriptionRemote @Inject constructor(
    private val paths: FirestorePaths,
) : SubscriptionRemote {

    override fun create(space: ActiveSpace, entity: SubscriptionEntity): RemoteWrite {
        val task = paths.subscription(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.subscription(space.coupleId, id).update(changes.withSubscriptionUpdateTime())
        return RemoteWrite { task.await() }
    }

    override fun delete(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.subscription(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }
}

/** Keeps the local `subscriptions` table in step with Firestore (one shared collection; see `mirrorCollection`). */
@Singleton
class FirestoreSubscriptionSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: SubscriptionDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.subscriptions(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toSubscriptionEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}
