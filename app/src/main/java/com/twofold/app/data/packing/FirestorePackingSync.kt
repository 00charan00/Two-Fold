package com.twofold.app.data.packing

import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.mirrorCollection
import com.twofold.app.data.local.PackingItemDao
import com.twofold.app.data.local.PackingTemplateDao
import com.twofold.app.data.local.TwoFoldDatabase
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the local `packing_items` table in step with Firestore (one shared collection; see `mirrorCollection`). */
@Singleton
class FirestorePackingSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: PackingItemDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.packingItems(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toPackingEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

/** Keeps the local `packing_templates` table in step with Firestore. */
@Singleton
class FirestorePackingTemplateSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: PackingTemplateDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.packingTemplates(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toTemplateEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}
