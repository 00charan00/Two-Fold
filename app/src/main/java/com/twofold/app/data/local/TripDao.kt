package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface TripDao {
    @Query("SELECT * FROM trips WHERE coupleId = :coupleId")
    fun observeAll(coupleId: String): Flow<List<TripEntity>>

    @Query("SELECT * FROM trips WHERE id = :id")
    fun observe(id: String): Flow<TripEntity?>

    @Query("SELECT * FROM trips WHERE id = :id")
    suspend fun get(id: String): TripEntity?

    @Upsert
    suspend fun upsert(entity: TripEntity)

    @Upsert
    suspend fun upsertAll(entities: List<TripEntity>)

    @Query("DELETE FROM trips WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM trips WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    /** IDs of records that are confirmed by the server (nothing pending), used to drop deleted records. */
    @Query("SELECT id FROM trips WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM trips WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
