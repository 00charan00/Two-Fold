package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Local copy of `couples/{coupleId}/appVisits/{id}`: one row per time someone opened the app. Never edited, only
 * created and (after its retention window) deleted. See `AppVisitLogic` for when an entry stops being shown.
 */
@Entity(
    tableName = "app_visits",
    indices = [Index("coupleId"), Index("ownerUid")],
)
data class AppVisitEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val ownerUid: String,
    val visitedAtMs: Long,
    val pendingSync: Boolean,
)

@Dao
interface AppVisitDao {
    @Query("SELECT * FROM app_visits WHERE coupleId = :coupleId")
    fun observeAll(coupleId: String): Flow<List<AppVisitEntity>>

    @Query("SELECT * FROM app_visits WHERE coupleId = :coupleId AND ownerUid = :ownerUid")
    suspend fun getForOwner(coupleId: String, ownerUid: String): List<AppVisitEntity>

    @Upsert
    suspend fun upsert(entity: AppVisitEntity)

    @Upsert
    suspend fun upsertAll(entities: List<AppVisitEntity>)

    @Query("DELETE FROM app_visits WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM app_visits WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    /** Ids the server has confirmed (nothing pending), used to drop visits removed elsewhere (the daily purge). */
    @Query("SELECT id FROM app_visits WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM app_visits WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
