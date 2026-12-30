package com.twofold.app.data.expenses

import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.mirrorCollection
import com.twofold.app.data.local.ExpenseDao
import com.twofold.app.data.local.TripBudgetDao
import com.twofold.app.data.local.TwoFoldDatabase
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the local `expenses` table in step with Firestore (one shared collection; see `mirrorCollection`). */
@Singleton
class FirestoreExpenseSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: ExpenseDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.expenses(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toExpenseEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

/** Keeps the local `trip_budgets` table in step with Firestore. A budget's document id is its trip's id. */
@Singleton
class FirestoreBudgetSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: TripBudgetDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.tripBudgets(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toBudgetEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}
