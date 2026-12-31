package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Local copy of `couples/{coupleId}/subscriptions/{id}`. [amountMinor] is whole minor units. Dates ([billingAnchor],
 * [nextBilling], [cancelledOn], [lastRenewedOn]) are date-only ISO text (`2027-03-15`), never timestamps. [frequency],
 * [customUnit], [category] and [status] hold the enum keys. [pendingSync] is true from a local write until the server
 * confirms it.
 */
@Entity(
    tableName = "subscriptions",
    indices = [Index("coupleId")],
)
data class SubscriptionEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val name: String,
    val amountMinor: Long,
    val currency: String,
    val frequency: String,
    val customEvery: Int,
    val customUnit: String,
    val billingAnchor: String,
    val nextBilling: String,
    val category: String,
    val paymentMethod: String,
    val paidBy: String,
    val notes: String,
    val status: String,
    val cancelledOn: String?,
    val lastRenewedOn: String?,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

@Dao
interface SubscriptionDao {
    @Query("SELECT * FROM subscriptions WHERE coupleId = :coupleId")
    fun observeAll(coupleId: String): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions WHERE id = :id")
    suspend fun get(id: String): SubscriptionEntity?

    @Upsert
    suspend fun upsert(entity: SubscriptionEntity)

    @Upsert
    suspend fun upsertAll(entities: List<SubscriptionEntity>)

    @Query("DELETE FROM subscriptions WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM subscriptions WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    /** IDs of records that are confirmed by the server (nothing pending), used to drop deleted records. */
    @Query("SELECT id FROM subscriptions WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM subscriptions WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>

    /** Everything held locally (one couple space at a time); used by the renewal-reminder scheduler. */
    @Query("SELECT * FROM subscriptions")
    fun observeEverything(): Flow<List<SubscriptionEntity>>

    @Query("SELECT * FROM subscriptions")
    suspend fun getEverything(): List<SubscriptionEntity>
}
