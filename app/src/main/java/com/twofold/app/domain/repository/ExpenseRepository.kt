package com.twofold.app.domain.repository

import com.twofold.app.domain.model.BudgetEdit
import com.twofold.app.domain.model.Expense
import com.twofold.app.domain.model.ExpenseEdit
import com.twofold.app.domain.model.TripBudget
import kotlinx.coroutines.flow.Flow

/**
 * The couple's trip expenses. Reads come from the local database and update live; writes are saved locally at once
 * (`pendingSync`) and synchronised in the background. Failures carry a
 * [com.twofold.app.domain.model.ExpenseException]. A trip's expenses are deleted with the trip by
 * [com.twofold.app.data.trips.TripCascade].
 */
interface ExpenseRepository {
    fun observeForTrip(tripId: String): Flow<List<Expense>>

    suspend fun get(id: String): Expense?

    /** Returns the new expense's ID. */
    suspend fun add(tripId: String, edit: ExpenseEdit): Result<String>

    /** Writes only the fields that changed; a no-op edit performs no write. */
    suspend fun update(id: String, edit: ExpenseEdit): Result<Unit>

    suspend fun delete(id: String): Result<Unit>
}

/** A trip's currency and optional budget. Failures carry a [com.twofold.app.domain.model.BudgetException]. */
interface BudgetRepository {
    /** Emits null until the trip has a budget record (the app then suggests the phone's currency). */
    fun observe(tripId: String): Flow<TripBudget?>

    /**
     * Creates the trip's budget record or changes it. The currency can only be chosen while the trip has no expenses.
     * A no-op change writes nothing.
     */
    suspend fun save(tripId: String, edit: BudgetEdit): Result<Unit>
}
