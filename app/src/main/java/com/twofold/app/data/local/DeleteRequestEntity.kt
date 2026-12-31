package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Local copy of `couples/{coupleId}/deleteRequests/{kind}_{itemId}`: "someone asked to delete this shared item".
 * [kind] is the Firestore collection name of the item. Added in database version 15.
 */
@Entity(
    tableName = "delete_requests",
    indices = [Index("coupleId")],
)
data class DeleteRequestEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val kind: String,
    val itemId: String,
    val title: String,
    val requestedBy: String,
    val createdAtMs: Long,
    val pendingSync: Boolean,
)

@Dao
interface DeleteRequestDao {
    @Query("SELECT * FROM delete_requests WHERE coupleId = :coupleId ORDER BY createdAtMs DESC")
    fun observeAll(coupleId: String): Flow<List<DeleteRequestEntity>>

    @Query("SELECT * FROM delete_requests WHERE id = :id")
    suspend fun get(id: String): DeleteRequestEntity?

    @Upsert
    suspend fun upsert(entity: DeleteRequestEntity)

    @Upsert
    suspend fun upsertAll(entities: List<DeleteRequestEntity>)

    @Query("DELETE FROM delete_requests WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM delete_requests WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM delete_requests WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM delete_requests WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
