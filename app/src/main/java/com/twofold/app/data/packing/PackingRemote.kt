package com.twofold.app.data.packing

import com.google.android.gms.tasks.Tasks
import com.google.firebase.firestore.FirebaseFirestore
import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.data.local.PackingItemEntity
import com.twofold.app.data.local.PackingTemplateEntity
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Remote side of packing-item writes. An interface so repository logic can be tested without Firebase. */
interface PackingRemote {
    fun create(space: ActiveSpace, entity: PackingItemEntity): RemoteWrite

    /** Creates many items in batches (used when a template is added to a trip). */
    fun createAll(space: ActiveSpace, entities: List<PackingItemEntity>): RemoteWrite

    /** [changes] holds only the fields that changed (see [packingChanges]). */
    fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite

    /** Applies [changes] (item id to changed fields) to many items in batches (used by "uncheck everything"). */
    fun updateAll(space: ActiveSpace, changes: Map<String, Map<String, Any?>>): RemoteWrite

    fun delete(space: ActiveSpace, id: String): RemoteWrite

    /** Deletes many items (used when their trip is deleted), in batches. */
    fun deleteAll(space: ActiveSpace, ids: List<String>): RemoteWrite
}

/** Remote side of template writes. */
interface PackingTemplateRemote {
    fun create(space: ActiveSpace, entity: PackingTemplateEntity): RemoteWrite

    /** [changes] holds only the fields that changed (see [templateChanges]). */
    fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite

    fun delete(space: ActiveSpace, id: String): RemoteWrite
}

/**
 * Writes are issued without waiting for the server: the SDK applies them locally at once, queues them durably and
 * retries until the server answers. Edits use `update` with only the changed fields, so an edit to an item the
 * partner already deleted fails instead of silently re-creating it ("delete wins").
 */
@Singleton
class FirestorePackingRemote @Inject constructor(
    private val paths: FirestorePaths,
    private val db: FirebaseFirestore,
) : PackingRemote {

    override fun create(space: ActiveSpace, entity: PackingItemEntity): RemoteWrite {
        val task = paths.packingItem(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun createAll(space: ActiveSpace, entities: List<PackingItemEntity>): RemoteWrite {
        val tasks = entities.chunked(BATCH_SIZE).map { chunk ->
            db.batch().also { batch ->
                chunk.forEach { batch.set(paths.packingItem(space.coupleId, it.id), it.toFirestoreCreate()) }
            }.commit()
        }
        return RemoteWrite { Tasks.whenAll(tasks).await() }
    }

    override fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.packingItem(space.coupleId, id).update(changes.toPackingFirestoreUpdate())
        return RemoteWrite { task.await() }
    }

    override fun updateAll(space: ActiveSpace, changes: Map<String, Map<String, Any?>>): RemoteWrite {
        val tasks = changes.entries.chunked(BATCH_SIZE).map { chunk ->
            db.batch().also { batch ->
                chunk.forEach { (id, fields) ->
                    batch.update(paths.packingItem(space.coupleId, id), fields.toPackingFirestoreUpdate())
                }
            }.commit()
        }
        return RemoteWrite { Tasks.whenAll(tasks).await() }
    }

    override fun delete(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.packingItem(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }

    override fun deleteAll(space: ActiveSpace, ids: List<String>): RemoteWrite {
        val tasks = ids.chunked(BATCH_SIZE).map { chunk ->
            db.batch().also { batch -> chunk.forEach { batch.delete(paths.packingItem(space.coupleId, it)) } }.commit()
        }
        return RemoteWrite { Tasks.whenAll(tasks).await() }
    }

    private companion object {
        /** A Firestore batch holds at most 500 writes; stay well below it. */
        const val BATCH_SIZE = 400
    }
}

@Singleton
class FirestorePackingTemplateRemote @Inject constructor(
    private val paths: FirestorePaths,
) : PackingTemplateRemote {

    override fun create(space: ActiveSpace, entity: PackingTemplateEntity): RemoteWrite {
        val task = paths.packingTemplate(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.packingTemplate(space.coupleId, id).update(changes.toTemplateFirestoreUpdate())
        return RemoteWrite { task.await() }
    }

    override fun delete(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.packingTemplate(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }
}
