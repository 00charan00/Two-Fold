package com.twofold.app.data.reminders

import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.data.local.ReminderEntity
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** A write that has been handed to the SDK (and applied locally). [await] completes when the server confirms it. */
fun interface RemoteWrite {
    suspend fun await()
}

/** Remote side of reminder writes. An interface so repository logic can be tested without Firebase. */
interface ReminderRemote {
    fun create(space: ActiveSpace, entity: ReminderEntity): RemoteWrite

    /** [changes] holds only the fields that changed (see [reminderChanges]). */
    fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite

    fun delete(space: ActiveSpace, id: String): RemoteWrite
}

/**
 * Writes are issued without waiting for the server: the Firestore SDK applies them locally at once, queues
 * them durably (surviving app restarts) and retries until the server answers. `update` is used for edits so
 * only the changed fields are written and an edit to a record the partner already deleted fails instead of
 * silently re-creating it ("delete wins").
 */
@Singleton
class FirestoreReminderRemote @Inject constructor(
    private val paths: FirestorePaths,
) : ReminderRemote {

    override fun create(space: ActiveSpace, entity: ReminderEntity): RemoteWrite {
        val task = paths.reminder(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.reminder(space.coupleId, id).update(changes.toFirestoreUpdate())
        return RemoteWrite { task.await() }
    }

    override fun delete(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.reminder(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }
}
