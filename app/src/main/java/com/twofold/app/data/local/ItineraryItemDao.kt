package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ItineraryItemDao {
    @Query("SELECT * FROM itinerary_items WHERE tripId = :tripId")
    fun observeForTrip(tripId: String): Flow<List<ItineraryItemEntity>>

    @Query("SELECT * FROM itinerary_items WHERE id = :id")
    suspend fun get(id: String): ItineraryItemEntity?

    /** Every item of one day of a trip, used to place a new item last and to move an item up or down. */
    @Query("SELECT * FROM itinerary_items WHERE tripId = :tripId AND date = :date")
    suspend fun listForDay(tripId: String, date: String): List<ItineraryItemEntity>

    /** IDs of every item of a trip, used to delete them together with the trip. */
    @Query("SELECT id FROM itinerary_items WHERE tripId = :tripId")
    suspend fun idsForTrip(tripId: String): List<String>

    @Upsert
    suspend fun upsert(entity: ItineraryItemEntity)

    @Upsert
    suspend fun upsertAll(entities: List<ItineraryItemEntity>)

    @Query("DELETE FROM itinerary_items WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM itinerary_items WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    /** IDs of records that are confirmed by the server (nothing pending), used to drop deleted records. */
    @Query("SELECT id FROM itinerary_items WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM itinerary_items WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
