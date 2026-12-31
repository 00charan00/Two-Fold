package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * `couples/{id}/vaultEntries/{id}`: one saved login. Only [cipher] holds anything private and it is encrypted on the phone
 * (see `VaultCrypto`); [keyId] says which vault key locked it.
 */
@Entity(tableName = "vault_entries", indices = [Index("coupleId"), Index("ownerUid")])
data class VaultEntryEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val ownerUid: String,
    val keyId: String,
    val cipher: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

/** `couples/{id}/vaultMeta/main`: the vault key, locked with the couple's vault passphrase. There is one per couple. */
@Entity(tableName = "vault_meta")
data class VaultMetaEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val keyId: String,
    val wrappedKey: String,
    val salt: String,
    val iv: String,
    val iterations: Int,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

@Dao
interface VaultEntryDao {
    @Query("SELECT * FROM vault_entries ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<VaultEntryEntity>>

    @Query("SELECT * FROM vault_entries WHERE id = :id")
    suspend fun get(id: String): VaultEntryEntity?

    @Upsert
    suspend fun upsert(entity: VaultEntryEntity)

    @Upsert
    suspend fun upsertAll(entities: List<VaultEntryEntity>)

    @Query("DELETE FROM vault_entries WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM vault_entries WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM vault_entries WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM vault_entries WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface VaultMetaDao {
    @Query("SELECT * FROM vault_meta LIMIT 1")
    fun observe(): Flow<VaultMetaEntity?>

    @Query("SELECT * FROM vault_meta LIMIT 1")
    suspend fun get(): VaultMetaEntity?

    @Upsert
    suspend fun upsert(entity: VaultMetaEntity)

    @Upsert
    suspend fun upsertAll(entities: List<VaultMetaEntity>)

    @Query("DELETE FROM vault_meta WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM vault_meta WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM vault_meta WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
