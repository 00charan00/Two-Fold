package com.twofold.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import kotlinx.coroutines.flow.Flow
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert

/**
 * Local copy of `couples/{coupleId}/importantDates/{id}`. [date] is a date-only value stored as ISO text
 * (`2024-02-14`), never a timestamp. [kind] holds the enum key. [pendingSync] is true from a local write until the
 * server confirms it.
 */
@Entity(
    tableName = "important_dates",
    indices = [Index("coupleId")],
)
data class ImportantDateEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val kind: String,
    val title: String,
    val date: String,
    val yearly: Boolean,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

@Dao
interface ImportantDateDao {
    @Query("SELECT * FROM important_dates WHERE coupleId = :coupleId")
    fun observeAll(coupleId: String): Flow<List<ImportantDateEntity>>

    /** Every record of every space on this phone (the local table only ever holds the active space), for the alarm planner. */
    @Query("SELECT * FROM important_dates")
    suspend fun getEverything(): List<ImportantDateEntity>

    @Query("SELECT * FROM important_dates")
    fun observeEverything(): Flow<List<ImportantDateEntity>>

    @Query("SELECT * FROM important_dates WHERE id = :id")
    suspend fun get(id: String): ImportantDateEntity?

    @Upsert
    suspend fun upsert(entity: ImportantDateEntity)

    @Upsert
    suspend fun upsertAll(entities: List<ImportantDateEntity>)

    @Query("DELETE FROM important_dates WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM important_dates WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    /** IDs of every record that the server has confirmed (nothing pending), used to drop records deleted elsewhere. */
    @Query("SELECT id FROM important_dates WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIdsAll(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM important_dates WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
