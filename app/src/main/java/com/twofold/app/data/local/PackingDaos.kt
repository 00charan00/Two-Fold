package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PackingItemDao {
    @Query("SELECT * FROM packing_items WHERE tripId = :tripId")
    fun observeForTrip(tripId: String): Flow<List<PackingItemEntity>>

    @Query("SELECT * FROM packing_items WHERE tripId = :tripId")
    suspend fun listForTrip(tripId: String): List<PackingItemEntity>

    @Query("SELECT * FROM packing_items WHERE id = :id")
    suspend fun get(id: String): PackingItemEntity?

    /** IDs of every item of a trip, used to delete them together with the trip. */
    @Query("SELECT id FROM packing_items WHERE tripId = :tripId")
    suspend fun idsForTrip(tripId: String): List<String>

    @Upsert
    suspend fun upsert(entity: PackingItemEntity)

    @Upsert
    suspend fun upsertAll(entities: List<PackingItemEntity>)

    @Query("DELETE FROM packing_items WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM packing_items WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    /** IDs of records that are confirmed by the server (nothing pending), used to drop deleted records. */
    @Query("SELECT id FROM packing_items WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM packing_items WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface PackingTemplateDao {
    @Query("SELECT * FROM packing_templates WHERE coupleId = :coupleId")
    fun observeAll(coupleId: String): Flow<List<PackingTemplateEntity>>

    @Query("SELECT * FROM packing_templates WHERE id = :id")
    suspend fun get(id: String): PackingTemplateEntity?

    @Upsert
    suspend fun upsert(entity: PackingTemplateEntity)

    @Upsert
    suspend fun upsertAll(entities: List<PackingTemplateEntity>)

    @Query("DELETE FROM packing_templates WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM packing_templates WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM packing_templates WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM packing_templates WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
