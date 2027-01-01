package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface OfficePatternDao {
    @Query("SELECT * FROM office_patterns")
    fun observeAll(): Flow<List<OfficePatternEntity>>

    @Query("SELECT * FROM office_patterns WHERE uid = :uid")
    suspend fun get(uid: String): OfficePatternEntity?

    @Upsert
    suspend fun upsert(entity: OfficePatternEntity)

    @Upsert
    suspend fun upsertAll(entities: List<OfficePatternEntity>)

    @Query("DELETE FROM office_patterns WHERE uid = :uid")
    suspend fun delete(uid: String)

    /** The document id of a pattern is its owner's uid, so "ids" here are uids. */
    @Query("DELETE FROM office_patterns WHERE uid IN (:uids)")
    suspend fun deleteAll(uids: List<String>)

    @Query("SELECT uid FROM office_patterns WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM office_patterns WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface OfficeScheduleDao {
    @Query("SELECT * FROM office_schedules")
    fun observeAll(): Flow<List<OfficeScheduleEntity>>

    @Query("SELECT * FROM office_schedules WHERE id = :id")
    suspend fun get(id: String): OfficeScheduleEntity?

    @Upsert
    suspend fun upsert(entity: OfficeScheduleEntity)

    @Upsert
    suspend fun upsertAll(entities: List<OfficeScheduleEntity>)

    @Query("DELETE FROM office_schedules WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM office_schedules WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM office_schedules WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM office_schedules WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface OfficeExceptionDao {
    @Query("SELECT * FROM office_exceptions")
    fun observeAll(): Flow<List<OfficeExceptionEntity>>

    @Query("SELECT * FROM office_exceptions WHERE id = :id")
    suspend fun get(id: String): OfficeExceptionEntity?

    @Upsert
    suspend fun upsert(entity: OfficeExceptionEntity)

    @Upsert
    suspend fun upsertAll(entities: List<OfficeExceptionEntity>)

    @Query("DELETE FROM office_exceptions WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM office_exceptions WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM office_exceptions WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM office_exceptions WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface HolidayDao {
    @Query("SELECT * FROM holidays")
    fun observeAll(): Flow<List<HolidayEntity>>

    @Query("SELECT * FROM holidays WHERE id = :id")
    suspend fun get(id: String): HolidayEntity?

    @Upsert
    suspend fun upsert(entity: HolidayEntity)

    @Upsert
    suspend fun upsertAll(entities: List<HolidayEntity>)

    @Query("DELETE FROM holidays WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM holidays WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM holidays WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM holidays WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface LeaveAllowanceDao {
    @Query("SELECT * FROM leave_allowances")
    fun observeAll(): Flow<List<LeaveAllowanceEntity>>

    @Query("SELECT * FROM leave_allowances WHERE id = :id")
    suspend fun get(id: String): LeaveAllowanceEntity?

    @Upsert
    suspend fun upsert(entity: LeaveAllowanceEntity)

    @Upsert
    suspend fun upsertAll(entities: List<LeaveAllowanceEntity>)

    @Query("DELETE FROM leave_allowances WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM leave_allowances WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM leave_allowances WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM leave_allowances WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface LeaveDao {
    @Query("SELECT * FROM leaves")
    fun observeAll(): Flow<List<LeaveEntity>>

    @Query("SELECT * FROM leaves WHERE id = :id")
    suspend fun get(id: String): LeaveEntity?

    @Upsert
    suspend fun upsert(entity: LeaveEntity)

    @Upsert
    suspend fun upsertAll(entities: List<LeaveEntity>)

    @Query("DELETE FROM leaves WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM leaves WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM leaves WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM leaves WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
