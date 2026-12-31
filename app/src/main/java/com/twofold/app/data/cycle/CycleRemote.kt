package com.twofold.app.data.cycle

import com.google.firebase.firestore.CollectionReference
import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.RemoteWrite
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** The six period and health collections. */
enum class CycleCollection { PERIODS, CYCLE_SETTINGS, WEIGHTS, HEIGHTS, MEDICATIONS, MEDICATION_LOGS }

/** Remote side of period and health writes. An interface so repository logic can be tested without Firebase. */
interface CycleRemote {
    fun create(space: ActiveSpace, collection: CycleCollection, id: String, data: Map<String, Any?>): RemoteWrite

    /** [changes] holds only the fields that changed (see the `*Changes` functions in `CycleMapping`). */
    fun update(space: ActiveSpace, collection: CycleCollection, id: String, changes: Map<String, Any?>): RemoteWrite

    fun delete(space: ActiveSpace, collection: CycleCollection, id: String): RemoteWrite
}

/**
 * Writes are issued without waiting for the server: the SDK applies them locally at once, queues them durably and retries
 * until the server answers. Edits send only the changed fields, so an edit to a record that no longer exists fails
 * instead of silently re-creating it.
 */
@Singleton
class FirestoreCycleRemote @Inject constructor(
    private val paths: FirestorePaths,
) : CycleRemote {

    private fun CycleCollection.ref(coupleId: String): CollectionReference = when (this) {
        CycleCollection.PERIODS -> paths.periods(coupleId)
        CycleCollection.CYCLE_SETTINGS -> paths.cycleSettings(coupleId)
        CycleCollection.WEIGHTS -> paths.weights(coupleId)
        CycleCollection.HEIGHTS -> paths.heights(coupleId)
        CycleCollection.MEDICATIONS -> paths.medications(coupleId)
        CycleCollection.MEDICATION_LOGS -> paths.medicationLogs(coupleId)
    }

    override fun create(space: ActiveSpace, collection: CycleCollection, id: String, data: Map<String, Any?>): RemoteWrite {
        val task = collection.ref(space.coupleId).document(id).set(data)
        return RemoteWrite { task.await() }
    }

    override fun update(space: ActiveSpace, collection: CycleCollection, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = collection.ref(space.coupleId).document(id).update(changes.withUpdateTime())
        return RemoteWrite { task.await() }
    }

    override fun delete(space: ActiveSpace, collection: CycleCollection, id: String): RemoteWrite {
        val task = collection.ref(space.coupleId).document(id).delete()
        return RemoteWrite { task.await() }
    }
}
