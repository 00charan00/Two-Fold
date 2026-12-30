package com.twofold.app.data.itinerary

import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.mirrorCollection
import com.twofold.app.data.local.ItineraryItemDao
import com.twofold.app.data.local.TwoFoldDatabase
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the local `itinerary_items` table in step with Firestore for one [ActiveSpace]. Itinerary items are always
 * shared, so there is one live query over the whole collection; see [mirrorCollection].
 */
@Singleton
class FirestoreItinerarySync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: ItineraryItemDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.itineraryItems(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toItineraryEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}
