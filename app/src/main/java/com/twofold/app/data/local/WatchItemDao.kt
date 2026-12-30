package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface WatchItemDao {
    @Query("SELECT * FROM watch_items WHERE coupleId = :coupleId")
    fun observeAll(coupleId: String): Flow<List<WatchItemEntity>>

    @Query("SELECT * FROM watch_items WHERE id = :id")
    suspend fun get(id: String): WatchItemEntity?

    @Upsert
    suspend fun upsert(entity: WatchItemEntity)

    @Upsert
    suspend fun upsertAll(entities: List<WatchItemEntity>)

    @Query("DELETE FROM watch_items WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM watch_items WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    /** IDs of records of one [scope] that are confirmed by the server (nothing pending), used to drop deleted records. */
    @Query("SELECT id FROM watch_items WHERE coupleId = :coupleId AND scope = :scope AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String, scope: String): List<String>

    /** IDs of every record (shared and "just me", mine and my partner's) that the server has confirmed. */
    @Query("SELECT id FROM watch_items WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIdsAll(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM watch_items WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
