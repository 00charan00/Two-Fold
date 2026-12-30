package com.twofold.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local copy of `couples/{coupleId}/expenses/{id}`. [amountMinor] is whole minor units (cents). [date] is a date-only
 * ISO text (`2027-03-15`), never a timestamp. There is deliberately no foreign key to `trips`: sync can deliver an
 * expense before its trip. [pendingSync] is true from a local write until the server confirms it.
 */
@Entity(
    tableName = "expenses",
    indices = [Index("coupleId"), Index("tripId")],
)
data class ExpenseEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val tripId: String,
    val title: String,
    val amountMinor: Long,
    val paidBy: String,
    val split: String,
    val category: String,
    val date: String,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

/**
 * Local copy of `couples/{coupleId}/tripBudgets/{tripId}`: a trip's currency and optional budget. The document id is the
 * trip's id, so [tripId] is the primary key.
 */
@Entity(
    tableName = "trip_budgets",
    indices = [Index("coupleId")],
)
data class TripBudgetEntity(
    @PrimaryKey val tripId: String,
    val coupleId: String,
    val currency: String,
    val budgetMinor: Long?,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)
