package com.twofold.app.data.cycle

import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.mirrorCollection
import com.twofold.app.data.local.CycleSettingsDao
import com.twofold.app.data.local.HeightDao
import com.twofold.app.data.local.MedicationDao
import com.twofold.app.data.local.MedicationLogDao
import com.twofold.app.data.local.PeriodDao
import com.twofold.app.data.local.TwoFoldDatabase
import com.twofold.app.data.local.WeightDao
import javax.inject.Inject
import javax.inject.Singleton

/*
 * Keep the local period and health tables in step with Firestore. Both partners' records are mirrored (each can read the
 * other's); see `mirrorCollection` for how pending writes, unreadable documents and server-side deletes are handled.
 */

@Singleton
class FirestorePeriodSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: PeriodDao,
    private val status: SyncReporter,
) : SyncModule {
    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.periods(space.coupleId), db = db, status = status,
        parse = { doc, pending -> doc.toPeriodEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll, deleteAll = dao::deleteAll, confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

@Singleton
class FirestoreCycleSettingsSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: CycleSettingsDao,
    private val status: SyncReporter,
) : SyncModule {
    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.cycleSettings(space.coupleId), db = db, status = status,
        parse = { doc, pending -> doc.toCycleSettingsEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll, deleteAll = dao::deleteAll, confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

@Singleton
class FirestoreWeightSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: WeightDao,
    private val status: SyncReporter,
) : SyncModule {
    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.weights(space.coupleId), db = db, status = status,
        parse = { doc, pending -> doc.toWeightEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll, deleteAll = dao::deleteAll, confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

@Singleton
class FirestoreHeightSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: HeightDao,
    private val status: SyncReporter,
) : SyncModule {
    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.heights(space.coupleId), db = db, status = status,
        parse = { doc, pending -> doc.toHeightEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll, deleteAll = dao::deleteAll, confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

@Singleton
class FirestoreMedicationSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: MedicationDao,
    private val status: SyncReporter,
) : SyncModule {
    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.medications(space.coupleId), db = db, status = status,
        parse = { doc, pending -> doc.toMedicationEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll, deleteAll = dao::deleteAll, confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

@Singleton
class FirestoreMedicationLogSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: MedicationLogDao,
    private val status: SyncReporter,
) : SyncModule {
    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.medicationLogs(space.coupleId), db = db, status = status,
        parse = { doc, pending -> doc.toMedicationLogEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll, deleteAll = dao::deleteAll, confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}
