package com.twofold.app.data.appvisits

import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.data.local.AppVisitEntity
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Remote side of app-visit writes. An interface so repository logic can be tested without Firebase. Entries are never edited. */
interface AppVisitRemote {
    fun create(space: ActiveSpace, entity: AppVisitEntity): RemoteWrite
    fun delete(space: ActiveSpace, id: String): RemoteWrite
}

@Singleton
class FirestoreAppVisitRemote @Inject constructor(
    private val paths: FirestorePaths,
) : AppVisitRemote {

    override fun create(space: ActiveSpace, entity: AppVisitEntity): RemoteWrite {
        val task = paths.appVisit(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun delete(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.appVisit(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }
}
