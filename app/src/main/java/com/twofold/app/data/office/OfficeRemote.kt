package com.twofold.app.data.office

import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.data.local.HolidayEntity
import com.twofold.app.data.local.LeaveAllowanceEntity
import com.twofold.app.data.local.LeaveEntity
import com.twofold.app.data.local.OfficeExceptionEntity
import com.twofold.app.data.local.OfficePatternEntity
import com.twofold.app.data.local.OfficeScheduleEntity
import kotlinx.coroutines.tasks.await
import javax.inject.Inject
import javax.inject.Singleton

/** Remote side of office-schedule writes. An interface so repository logic can be tested without Firebase. */
interface OfficeRemote {
    fun createPattern(space: ActiveSpace, entity: OfficePatternEntity): RemoteWrite

    /** [changes] holds only the days that changed (see [patternChanges]). */
    fun updatePattern(space: ActiveSpace, uid: String, changes: Map<String, Any?>): RemoteWrite

    fun createException(space: ActiveSpace, entity: OfficeExceptionEntity): RemoteWrite
    fun updateException(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite
    fun deleteException(space: ActiveSpace, id: String): RemoteWrite

    fun createHoliday(space: ActiveSpace, entity: HolidayEntity): RemoteWrite
    fun updateHoliday(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite
    fun deleteHoliday(space: ActiveSpace, id: String): RemoteWrite

    fun createLeave(space: ActiveSpace, entity: LeaveEntity): RemoteWrite
    fun updateLeave(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite
    fun deleteLeave(space: ActiveSpace, id: String): RemoteWrite

    fun createSchedule(space: ActiveSpace, entity: OfficeScheduleEntity): RemoteWrite

    /** [changes] holds only the fields that changed (see [scheduleChanges]). */
    fun updateSchedule(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite
    fun deleteSchedule(space: ActiveSpace, id: String): RemoteWrite

    fun createAllowance(space: ActiveSpace, entity: LeaveAllowanceEntity): RemoteWrite

    /** [changes] holds only the fields that changed (see [allowanceChanges]). */
    fun updateAllowance(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite
}

/**
 * Writes are issued without waiting for the server: the SDK applies them locally at once, queues them durably and
 * retries until the server answers. Edits use `update` with only the changed fields, so an edit to a record the
 * partner already deleted fails instead of silently re-creating it ("delete wins").
 */
@Singleton
class FirestoreOfficeRemote @Inject constructor(
    private val paths: FirestorePaths,
) : OfficeRemote {

    override fun createPattern(space: ActiveSpace, entity: OfficePatternEntity): RemoteWrite {
        val task = paths.officePattern(space.coupleId, entity.uid).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun updatePattern(space: ActiveSpace, uid: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.officePattern(space.coupleId, uid).update(changes.withServerUpdateTime())
        return RemoteWrite { task.await() }
    }

    override fun createException(space: ActiveSpace, entity: OfficeExceptionEntity): RemoteWrite {
        val task = paths.officeException(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun updateException(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.officeException(space.coupleId, id).update(changes.withServerUpdateTime())
        return RemoteWrite { task.await() }
    }

    override fun deleteException(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.officeException(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }

    override fun createHoliday(space: ActiveSpace, entity: HolidayEntity): RemoteWrite {
        val task = paths.holiday(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun updateHoliday(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.holiday(space.coupleId, id).update(changes.withServerUpdateTime())
        return RemoteWrite { task.await() }
    }

    override fun deleteHoliday(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.holiday(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }

    override fun createLeave(space: ActiveSpace, entity: LeaveEntity): RemoteWrite {
        val task = paths.leave(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun updateLeave(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.leave(space.coupleId, id).update(changes.withServerUpdateTime())
        return RemoteWrite { task.await() }
    }

    override fun deleteLeave(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.leave(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }

    override fun createSchedule(space: ActiveSpace, entity: OfficeScheduleEntity): RemoteWrite {
        val task = paths.officeSchedule(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun updateSchedule(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.officeSchedule(space.coupleId, id).update(changes.withServerUpdateTime())
        return RemoteWrite { task.await() }
    }

    override fun deleteSchedule(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.officeSchedule(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }

    override fun createAllowance(space: ActiveSpace, entity: LeaveAllowanceEntity): RemoteWrite {
        val task = paths.leaveAllowance(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun updateAllowance(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.leaveAllowance(space.coupleId, id).update(changes.withServerUpdateTime())
        return RemoteWrite { task.await() }
    }
}
