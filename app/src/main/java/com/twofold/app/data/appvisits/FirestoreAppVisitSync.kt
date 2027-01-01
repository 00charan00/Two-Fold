package com.twofold.app.data.appvisits

import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.mirrorCollection
import com.twofold.app.data.local.AppVisitDao
import com.twofold.app.data.local.TwoFoldDatabase
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the local `app_visits` table in step with Firestore for one [ActiveSpace]: one live query over the whole
 * collection (both partners' entries), since both always see each other's visits.
 */
@Singleton
class FirestoreAppVisitSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: AppVisitDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.appVisits(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toAppVisitEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}
