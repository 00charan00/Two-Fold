package com.twofold.app.data.trips

import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.mirrorCollection
import com.twofold.app.data.local.TripDao
import com.twofold.app.data.local.TwoFoldDatabase
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the local `trips` table in step with Firestore for one [ActiveSpace]. Trips are always shared, so there is
 * one live query over the whole collection; see [mirrorCollection] for how pending and deleted rows are handled.
 */
@Singleton
class FirestoreTripSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: TripDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.trips(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toTripEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}
