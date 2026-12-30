package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ReminderDao {
    @Query("SELECT * FROM reminders WHERE coupleId = :coupleId ORDER BY dueAtMs ASC, id ASC")
    fun observeAll(coupleId: String): Flow<List<ReminderEntity>>

    /** Everything held locally (one couple space at a time); used by the notification scheduler. */
    @Query("SELECT * FROM reminders")
    fun observeEverything(): Flow<List<ReminderEntity>>

    @Query("SELECT * FROM reminders")
    suspend fun getEverything(): List<ReminderEntity>

    @Query("SELECT * FROM reminders WHERE id = :id")
    fun observe(id: String): Flow<ReminderEntity?>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun get(id: String): ReminderEntity?

    @Upsert
    suspend fun upsert(entity: ReminderEntity)

    @Upsert
    suspend fun upsertAll(entities: List<ReminderEntity>)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM reminders WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    /** IDs of records that are confirmed by the server (nothing pending), used to drop deleted records. */
    @Query("SELECT id FROM reminders WHERE coupleId = :coupleId AND scope = :scope AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String, scope: String): List<String>

    /** IDs of every record (shared and "just me", mine and my partner's) that the server has confirmed. */
    @Query("SELECT id FROM reminders WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIdsAll(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM reminders WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
