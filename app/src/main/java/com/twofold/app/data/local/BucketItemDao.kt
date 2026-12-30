package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface BucketItemDao {
    @Query("SELECT * FROM bucket_items WHERE coupleId = :coupleId")
    fun observeAll(coupleId: String): Flow<List<BucketItemEntity>>

    @Query("SELECT * FROM bucket_items WHERE id = :id")
    suspend fun get(id: String): BucketItemEntity?

    @Upsert
    suspend fun upsert(entity: BucketItemEntity)

    @Upsert
    suspend fun upsertAll(entities: List<BucketItemEntity>)

    @Query("DELETE FROM bucket_items WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM bucket_items WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    /** IDs of records that are confirmed by the server (nothing pending), used to drop deleted records. */
    @Query("SELECT id FROM bucket_items WHERE coupleId = :coupleId AND scope = :scope AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String, scope: String): List<String>

    /** IDs of every record (shared and "just me", mine and my partner's) that the server has confirmed. */
    @Query("SELECT id FROM bucket_items WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIdsAll(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM bucket_items WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
