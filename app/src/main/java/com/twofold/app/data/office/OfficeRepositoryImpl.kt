package com.twofold.app.data.office

import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.HolidayDao
import com.twofold.app.data.local.HolidayEntity
import com.twofold.app.data.local.LeaveAllowanceDao
import com.twofold.app.data.local.LeaveDao
import com.twofold.app.data.local.LeaveEntity
import com.twofold.app.data.local.OfficeExceptionDao
import com.twofold.app.data.local.OfficeExceptionEntity
import com.twofold.app.data.local.OfficeScheduleDao
import com.twofold.app.domain.model.DayException
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveAllowance
import com.twofold.app.domain.model.LeaveAllowanceEdit
import com.twofold.app.domain.model.LeaveEdit
import com.twofold.app.domain.model.OfficeException
import com.twofold.app.domain.model.OfficeLogic
import com.twofold.app.domain.model.OfficeRetention
import com.twofold.app.domain.model.OfficeValidation
import com.twofold.app.domain.model.PatternPeriod
import com.twofold.app.domain.model.PatternPeriodEdit
import com.twofold.app.domain.model.WorkMode
import com.twofold.app.domain.repository.OfficeRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first office schedules, same contract as the other modules: every write updates Room at once with
 * `pendingSync = true` and hands the same change to Firestore (queued durably, retried); only the sync listeners
 * clear `pendingSync`, once the server confirms. Edits send only changed fields; a no-op edit writes nothing.
 * Schedules, exceptions, leave and holidays are always written as the signed-in person: you work at different offices, so
 * each holiday belongs to whoever added it and only they can change or delete it (no partner approval is involved).
 */
@Singleton
class OfficeRepositoryImpl @Inject constructor(
    private val exceptionDao: OfficeExceptionDao,
    private val holidayDao: HolidayDao,
    private val leaveDao: LeaveDao,
    private val allowanceDao: LeaveAllowanceDao,
    private val scheduleDao: OfficeScheduleDao,
    private val remote: OfficeRemote,
    private val holder: ActiveSpaceHolder,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : OfficeRepository {

    override fun observeSchedules(): Flow<List<PatternPeriod>> =
        scheduleDao.observeAll().map { rows -> rows.mapNotNull { it.toDomain() } }

    override fun observeExceptions(): Flow<List<DayException>> =
        exceptionDao.observeAll().map { rows -> rows.mapNotNull { it.toDomain() } }

    override fun observeHolidays(): Flow<List<Holiday>> =
        holidayDao.observeAll().map { rows -> rows.mapNotNull { it.toDomain() } }

    override fun observeLeaves(): Flow<List<Leave>> =
        leaveDao.observeAll().map { rows -> rows.mapNotNull { it.toDomain() } }

    override fun observeAllowances(): Flow<List<LeaveAllowance>> =
        allowanceDao.observeAll().map { rows -> rows.map { it.toDomain() } }

    // ---- schedules (own only) ---------------------------------------------------------------------------------

    override suspend fun saveSchedule(edit: PatternPeriodEdit, replacing: LocalDate?): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(OfficeException.NoActiveSpace())
        OfficeValidation.validatePeriod(edit)?.let { return Result.failure(OfficeException.InvalidPeriod(it)) }
        val fresh = scheduleEntity(space.uid, space.coupleId, edit, clock.millis(), pending = true)
        val existing = scheduleDao.get(fresh.id)
        // Adding on, or moving to, a date another of my schedules already starts on would silently replace that one.
        if (existing != null && edit.startDate != replacing) return Result.failure(OfficeException.ScheduleStartTaken())
        // Two of my schedules may not share a day (the one being edited does not count against itself).
        val clash = scheduleDao.ofUid(space.uid).mapNotNull { it.toDomain() }
            .filter { it.startDate != replacing && it.startDate != edit.startDate }
            .firstOrNull { it.overlaps(edit.startDate, edit.endDate) }
        if (clash != null) return Result.failure(OfficeException.ScheduleOverlaps(clash))
        if (existing == null) {
            scheduleDao.upsert(fresh)
            tracker.track(remote.createSchedule(space, fresh))
        } else {
            val changes = scheduleChanges(existing, fresh)
            if (changes.isNotEmpty()) {
                scheduleDao.upsert(fresh)
                tracker.track(remote.updateSchedule(space, fresh.id, changes))
            }
        }
        // A schedule whose start date was changed is a new document; the old one goes.
        if (replacing != null && replacing != edit.startDate) {
            val oldId = PatternPeriod.id(space.uid, replacing)
            if (scheduleDao.get(oldId) != null) {
                scheduleDao.delete(oldId)
                tracker.track(remote.deleteSchedule(space, oldId))
            }
        }
        return Result.success(Unit)
    }

    override suspend fun deleteSchedule(startDate: LocalDate): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(OfficeException.NoActiveSpace())
        val id = PatternPeriod.id(space.uid, startDate)
        scheduleDao.get(id) ?: return Result.failure(OfficeException.NotFound())
        scheduleDao.delete(id)
        tracker.track(remote.deleteSchedule(space, id))
        return Result.success(Unit)
    }

    // ---- one-day exceptions -------------------------------------------------------------------------------------

    override suspend fun setException(date: LocalDate, mode: WorkMode, note: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(OfficeException.NoActiveSpace())
        val cleanNote = note.trim()
        OfficeValidation.validateException(cleanNote)?.let {
            return Result.failure(OfficeException.InvalidException(it))
        }
        val id = exceptionId(space.uid, date)
        val fresh = OfficeExceptionEntity(
            id = id, coupleId = space.coupleId, uid = space.uid, date = date.toString(), mode = mode.key(),
            note = cleanNote, updatedAtMs = clock.millis(), pendingSync = true,
        )
        val existing = exceptionDao.get(id)
        if (existing == null) {
            exceptionDao.upsert(fresh)
            tracker.track(remote.createException(space, fresh))
            return Result.success(Unit)
        }
        val changes = exceptionChanges(existing, fresh)
        if (changes.isEmpty()) return Result.success(Unit)
        exceptionDao.upsert(fresh)
        tracker.track(remote.updateException(space, id, changes))
        return Result.success(Unit)
    }

    override suspend fun clearException(date: LocalDate): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(OfficeException.NoActiveSpace())
        val id = exceptionId(space.uid, date)
        exceptionDao.get(id) ?: return Result.success(Unit)
        exceptionDao.delete(id)
        tracker.track(remote.deleteException(space, id))
        return Result.success(Unit)
    }

    // ---- holidays (own only) --------------------------------------------------------------------------------------

    override suspend fun addHoliday(date: LocalDate, name: String): Result<String> {
        val space = holder.space.value ?: return Result.failure(OfficeException.NoActiveSpace())
        OfficeValidation.validateHoliday(name)?.let { return Result.failure(OfficeException.InvalidHoliday(it)) }
        val now = clock.millis()
        val entity = HolidayEntity(
            id = UUID.randomUUID().toString(), coupleId = space.coupleId, date = date.toString(), name = name.trim(),
            createdBy = space.uid, createdAtMs = now, updatedAtMs = now, pendingSync = true,
        )
        holidayDao.upsert(entity)
        tracker.track(remote.createHoliday(space, entity))
        return Result.success(entity.id)
    }

    override suspend fun updateHoliday(id: String, date: LocalDate, name: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(OfficeException.NoActiveSpace())
        OfficeValidation.validateHoliday(name)?.let { return Result.failure(OfficeException.InvalidHoliday(it)) }
        val existing = holidayDao.get(id) ?: return Result.failure(OfficeException.NotFound())
        if (existing.createdBy != space.uid) return Result.failure(OfficeException.NotYours())
        val updated = existing.copy(date = date.toString(), name = name.trim(), updatedAtMs = clock.millis())
        val changes = holidayChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        holidayDao.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.updateHoliday(space, id, changes))
        return Result.success(Unit)
    }

    override suspend fun deleteHoliday(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(OfficeException.NoActiveSpace())
        val target = holidayDao.get(id) ?: return Result.failure(OfficeException.NotFound())
        if (target.createdBy != space.uid) return Result.failure(OfficeException.NotYours())
        holidayDao.delete(id)
        tracker.track(remote.deleteHoliday(space, id))
        return Result.success(Unit)
    }

    // ---- leave (own only) -------------------------------------------------------------------------------------------

    override suspend fun addLeave(edit: LeaveEdit): Result<String> {
        val space = holder.space.value ?: return Result.failure(OfficeException.NoActiveSpace())
        checkLeave(space.uid, null, edit)?.let { return Result.failure(it) }
        val now = clock.millis()
        val entity = LeaveEntity(
            id = UUID.randomUUID().toString(), coupleId = space.coupleId, uid = space.uid,
            startDate = edit.startDate.toString(), endDate = edit.endDate.toString(), kind = edit.kind.key(),
            typeName = OfficeValidation.leaveTypeName(edit.kind, edit.typeName), part = edit.part.key,
            note = edit.note.trim(), createdAtMs = now, updatedAtMs = now, pendingSync = true,
        )
        leaveDao.upsert(entity)
        tracker.track(remote.createLeave(space, entity))
        return Result.success(entity.id)
    }

    override suspend fun updateLeave(id: String, edit: LeaveEdit): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(OfficeException.NoActiveSpace())
        val existing = leaveDao.get(id) ?: return Result.failure(OfficeException.NotFound())
        if (existing.uid != space.uid) return Result.failure(OfficeException.NotYours())
        checkLeave(space.uid, id, edit)?.let { return Result.failure(it) }
        val updated = existing.copy(
            startDate = edit.startDate.toString(), endDate = edit.endDate.toString(), kind = edit.kind.key(),
            typeName = OfficeValidation.leaveTypeName(edit.kind, edit.typeName), part = edit.part.key,
            note = edit.note.trim(), updatedAtMs = clock.millis(),
        )
        val changes = leaveChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        leaveDao.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.updateLeave(space, id, changes))
        return Result.success(Unit)
    }

    override suspend fun deleteLeave(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(OfficeException.NoActiveSpace())
        val existing = leaveDao.get(id) ?: return Result.failure(OfficeException.NotFound())
        if (existing.uid != space.uid) return Result.failure(OfficeException.NotYours())
        leaveDao.delete(id)
        tracker.track(remote.deleteLeave(space, id))
        return Result.success(Unit)
    }

    // ---- yearly leave allowance (own only) ----------------------------------------------------------------------------

    override suspend fun saveAllowance(year: Int, edit: LeaveAllowanceEdit): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(OfficeException.NoActiveSpace())
        OfficeValidation.validateAllowance(edit)?.let { return Result.failure(OfficeException.InvalidAllowance(it)) }
        val fresh = allowanceEntity(space.uid, space.coupleId, year, edit, clock.millis(), pending = true)
        val existing = allowanceDao.get(fresh.id)
        if (existing == null) {
            allowanceDao.upsert(fresh)
            tracker.track(remote.createAllowance(space, fresh))
            return Result.success(Unit)
        }
        val changes = allowanceChanges(existing, fresh)
        if (changes.isEmpty()) return Result.success(Unit)
        allowanceDao.upsert(fresh)
        tracker.track(remote.updateAllowance(space, fresh.id, changes))
        return Result.success(Unit)
    }

    /** Validation plus the overlap check against this person's other leave ([ignoreId] is the one being edited). */
    private suspend fun checkLeave(uid: String, ignoreId: String?, edit: LeaveEdit): OfficeException? {
        OfficeValidation.validateLeave(edit.startDate, edit.endDate, edit.note, edit.typeName, edit.part)?.let {
            return OfficeException.InvalidLeave(it)
        }
        val others = leaveDao.observeAll().first()
            .filter { it.uid == uid && it.id != ignoreId }
            .mapNotNull { it.toDomain() }
        return if (others.any { OfficeLogic.overlaps(edit.startDate, edit.endDate, it, edit.part) }) {
            OfficeException.LeaveOverlaps()
        } else {
            null
        }
    }

    // ---- tidying old records (own only) ----------------------------------------------------------------------------

    override suspend fun purgeExpired(today: LocalDate): Int {
        val space = holder.space.value ?: return 0
        val me = space.uid
        var removed = 0

        for (row in scheduleDao.ofUid(me)) {
            val end = row.toDomain()?.endDate ?: continue
            if (!OfficeRetention.scheduleExpired(end, today)) continue
            scheduleDao.delete(row.id)
            tracker.track(remote.deleteSchedule(space, row.id))
            removed++
        }
        for (row in exceptionDao.observeAll().first().filter { it.uid == me }) {
            val date = row.toDomain()?.date ?: continue
            if (!OfficeRetention.exceptionExpired(date, today)) continue
            exceptionDao.delete(row.id)
            tracker.track(remote.deleteException(space, row.id))
            removed++
        }
        // A holiday belongs to whoever added it; only mine are mine to remove.
        for (row in holidayDao.observeAll().first().filter { it.createdBy == me }) {
            val date = row.toDomain()?.date ?: continue
            if (!OfficeRetention.holidayExpired(date, today)) continue
            holidayDao.delete(row.id)
            tracker.track(remote.deleteHoliday(space, row.id))
            removed++
        }
        for (row in leaveDao.observeAll().first().filter { it.uid == me }) {
            val end = row.toDomain()?.endDate ?: continue
            if (!OfficeRetention.leaveExpired(end, today)) continue
            leaveDao.delete(row.id)
            tracker.track(remote.deleteLeave(space, row.id))
            removed++
        }
        for (row in allowanceDao.observeAll().first().filter { it.uid == me }) {
            if (!OfficeRetention.allowanceExpired(row.year, today)) continue
            allowanceDao.delete(row.id)
            tracker.track(remote.deleteAllowance(space, row.id))
            removed++
        }
        return removed
    }
}
