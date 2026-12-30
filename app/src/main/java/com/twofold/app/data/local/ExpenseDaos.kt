package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE tripId = :tripId")
    fun observeForTrip(tripId: String): Flow<List<ExpenseEntity>>

    @Query("SELECT COUNT(*) FROM expenses WHERE tripId = :tripId")
    suspend fun countForTrip(tripId: String): Int

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun get(id: String): ExpenseEntity?

    /** IDs of every expense of a trip, used to delete them together with the trip. */
    @Query("SELECT id FROM expenses WHERE tripId = :tripId")
    suspend fun idsForTrip(tripId: String): List<String>

    @Upsert
    suspend fun upsert(entity: ExpenseEntity)

    @Upsert
    suspend fun upsertAll(entities: List<ExpenseEntity>)

    @Query("DELETE FROM expenses WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM expenses WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    /** IDs of records that are confirmed by the server (nothing pending), used to drop deleted records. */
    @Query("SELECT id FROM expenses WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM expenses WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface TripBudgetDao {
    @Query("SELECT * FROM trip_budgets WHERE tripId = :tripId")
    fun observe(tripId: String): Flow<TripBudgetEntity?>

    @Query("SELECT * FROM trip_budgets WHERE tripId = :tripId")
    suspend fun get(tripId: String): TripBudgetEntity?

    @Upsert
    suspend fun upsert(entity: TripBudgetEntity)

    @Upsert
    suspend fun upsertAll(entities: List<TripBudgetEntity>)

    @Query("DELETE FROM trip_budgets WHERE tripId = :tripId")
    suspend fun delete(tripId: String)

    /** The document id of a budget is its trip id, so "ids" here are trip ids. */
    @Query("DELETE FROM trip_budgets WHERE tripId IN (:tripIds)")
    suspend fun deleteAll(tripIds: List<String>)

    @Query("SELECT tripId FROM trip_budgets WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM trip_budgets WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
