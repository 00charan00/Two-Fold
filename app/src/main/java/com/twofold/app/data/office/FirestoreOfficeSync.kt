package com.twofold.app.data.office

import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.mirrorCollection
import com.twofold.app.data.local.HolidayDao
import com.twofold.app.data.local.LeaveAllowanceDao
import com.twofold.app.data.local.LeaveDao
import com.twofold.app.data.local.OfficeExceptionDao
import com.twofold.app.data.local.OfficePatternDao
import com.twofold.app.data.local.OfficeScheduleDao
import com.twofold.app.data.local.TwoFoldDatabase
import javax.inject.Inject
import javax.inject.Singleton

/** Keeps the local `office_patterns` table in step with Firestore (both partners' patterns; see `mirrorCollection`). */
@Singleton
class FirestoreOfficePatternSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: OfficePatternDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.officePatterns(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toPatternEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

/** Keeps the local `office_schedules` table in step with Firestore (both partners' quarter schedules are readable). */
@Singleton
class FirestoreOfficeScheduleSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: OfficeScheduleDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.officeSchedules(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toScheduleEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

@Singleton
class FirestoreOfficeExceptionSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: OfficeExceptionDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.officeExceptions(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toExceptionEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

@Singleton
class FirestoreHolidaySync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: HolidayDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.holidays(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toHolidayEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

@Singleton
class FirestoreLeaveSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: LeaveDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.leaves(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toLeaveEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

/** Keeps the local `leave_allowances` table in step with Firestore (both partners' allowances are readable). */
@Singleton
class FirestoreLeaveAllowanceSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: LeaveAllowanceDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.leaveAllowances(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toLeaveAllowanceEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}
