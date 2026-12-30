package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaceDao {
    @Query("SELECT * FROM places WHERE coupleId = :coupleId")
    fun observeAll(coupleId: String): Flow<List<PlaceEntity>>

    @Query("SELECT * FROM places WHERE id = :id")
    suspend fun get(id: String): PlaceEntity?

    @Upsert
    suspend fun upsert(entity: PlaceEntity)

    @Upsert
    suspend fun upsertAll(entities: List<PlaceEntity>)

    @Query("DELETE FROM places WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM places WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    /** IDs of records of one [scope] that are confirmed by the server (nothing pending), used to drop deleted records. */
    @Query("SELECT id FROM places WHERE coupleId = :coupleId AND scope = :scope AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String, scope: String): List<String>

    /** IDs of every record (shared and "just me", mine and my partner's) that the server has confirmed. */
    @Query("SELECT id FROM places WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIdsAll(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM places WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
