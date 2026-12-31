package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Local copy of `couples/{coupleId}/loveNotes/{authorUid}`. The document id is the writer's uid, so each partner has
 * at most one note. Instants are epoch milliseconds (UTC); [heartedAtMs] is null until the partner sends a heart.
 */
@Entity(
    tableName = "love_notes",
    indices = [Index("coupleId")],
)
data class LoveNoteEntity(
    @PrimaryKey val authorUid: String,
    val coupleId: String,
    val text: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val heartedAtMs: Long?,
    val pendingSync: Boolean,
)

@Dao
interface LoveNoteDao {
    @Query("SELECT * FROM love_notes WHERE coupleId = :coupleId")
    fun observeAll(coupleId: String): Flow<List<LoveNoteEntity>>

    @Query("SELECT * FROM love_notes WHERE authorUid = :authorUid")
    suspend fun get(authorUid: String): LoveNoteEntity?

    @Upsert
    suspend fun upsert(entity: LoveNoteEntity)

    @Upsert
    suspend fun upsertAll(entities: List<LoveNoteEntity>)

    @Query("DELETE FROM love_notes WHERE authorUid = :authorUid")
    suspend fun delete(authorUid: String)

    @Query("DELETE FROM love_notes WHERE authorUid IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    /** Ids of every note the server has confirmed (nothing pending), used to drop notes removed elsewhere. */
    @Query("SELECT authorUid FROM love_notes WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIdsAll(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM love_notes WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
