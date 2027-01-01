package com.twofold.app.data.expenses

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.data.local.ExpenseEntity
import com.twofold.app.data.local.TripBudgetEntity
import com.twofold.app.domain.model.Expense
import com.twofold.app.domain.model.ExpenseCategory
import com.twofold.app.domain.text.CustomCategory
import com.twofold.app.domain.model.ExpenseSplit
import com.twofold.app.domain.model.Money
import com.twofold.app.domain.model.TripBudget
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Firestore field names for `couples/{id}/expenses/{id}`. Keep in sync with `firestore.rules`. */
internal object ExpenseFields {
    const val TRIP_ID = "tripId"
    const val TITLE = "title"
    const val AMOUNT_MINOR = "amountMinor"
    const val PAID_BY = "paidBy"
    const val SPLIT = "split"
    const val CATEGORY = "category"
    const val DATE = "date"
    const val NOTES = "notes"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

/** Firestore field names for `couples/{id}/tripBudgets/{tripId}`. Keep in sync with `firestore.rules`. */
internal object BudgetFields {
    const val CURRENCY = "currency"
    const val BUDGET_MINOR = "budgetMinor"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

/** Returns null if the stored date, split or category is unreadable; callers skip the row instead of crashing. */
internal fun ExpenseEntity.toDomain(): Expense? {
    val parsedDate = parseDate(date) ?: return null
    return Expense(
        id = id,
        tripId = tripId,
        title = title,
        amountMinor = amountMinor,
        paidBy = paidBy,
        split = ExpenseSplit.fromKey(split) ?: return null,
        category = ExpenseCategory.fromKey(CustomCategory.baseKey(category)) ?: return null,
        customCategory = CustomCategory.customText(category).takeIf { CustomCategory.baseKey(category) == ExpenseCategory.OTHER.key },
        date = parsedDate,
        notes = notes,
        createdBy = createdBy,
        createdAt = Instant.ofEpochMilli(createdAtMs),
        updatedAt = Instant.ofEpochMilli(updatedAtMs),
        pendingSync = pendingSync,
    )
}

internal fun TripBudgetEntity.toDomain(): TripBudget = TripBudget(
    tripId = tripId,
    currency = currency,
    budgetMinor = budgetMinor,
    createdBy = createdBy,
    createdAt = Instant.ofEpochMilli(createdAtMs),
    updatedAt = Instant.ofEpochMilli(updatedAtMs),
    pendingSync = pendingSync,
)

/**
 * The fields that differ between [old] and [new]. Only these are sent on update, so concurrent edits to different
 * fields merge. Identity and server-managed fields are never included.
 */
internal fun expenseChanges(old: ExpenseEntity, new: ExpenseEntity): Map<String, Any?> = buildMap {
    if (old.title != new.title) put(ExpenseFields.TITLE, new.title)
    if (old.amountMinor != new.amountMinor) put(ExpenseFields.AMOUNT_MINOR, new.amountMinor)
    if (old.paidBy != new.paidBy) put(ExpenseFields.PAID_BY, new.paidBy)
    if (old.split != new.split) put(ExpenseFields.SPLIT, new.split)
    if (old.category != new.category) put(ExpenseFields.CATEGORY, new.category)
    if (old.date != new.date) put(ExpenseFields.DATE, new.date)
    if (old.notes != new.notes) put(ExpenseFields.NOTES, new.notes)
}

/** A removed budget is sent as an explicit null, not skipped. */
internal fun budgetChanges(old: TripBudgetEntity, new: TripBudgetEntity): Map<String, Any?> = buildMap {
    if (old.currency != new.currency) put(BudgetFields.CURRENCY, new.currency)
    if (old.budgetMinor != new.budgetMinor) put(BudgetFields.BUDGET_MINOR, new.budgetMinor)
}

/** Adds the server-assigned update time. */
internal fun Map<String, Any?>.withServerUpdateTime(): Map<String, Any?> =
    this + (ExpenseFields.UPDATED_AT to FieldValue.serverTimestamp())

internal fun ExpenseEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    ExpenseFields.TRIP_ID to tripId,
    ExpenseFields.TITLE to title,
    ExpenseFields.AMOUNT_MINOR to amountMinor,
    ExpenseFields.PAID_BY to paidBy,
    ExpenseFields.SPLIT to split,
    ExpenseFields.CATEGORY to category,
    ExpenseFields.DATE to date,
    ExpenseFields.NOTES to notes,
    ExpenseFields.CREATED_BY to createdBy,
    ExpenseFields.CREATED_AT to FieldValue.serverTimestamp(),
    ExpenseFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

internal fun TripBudgetEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    BudgetFields.CURRENCY to currency,
    BudgetFields.BUDGET_MINOR to budgetMinor,
    BudgetFields.CREATED_BY to createdBy,
    BudgetFields.CREATED_AT to FieldValue.serverTimestamp(),
    BudgetFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

/**
 * Parses a server document. Returns null if a required field is missing or malformed so the caller can count and
 * report the record instead of silently dropping it.
 */
internal fun DocumentSnapshot.toExpenseEntity(coupleId: String, pending: Boolean): ExpenseEntity? {
    val estimate = ServerTimestampBehavior.ESTIMATE
    fun millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

    val tripId = getString(ExpenseFields.TRIP_ID)?.takeIf { it.isNotBlank() } ?: return null
    val title = getString(ExpenseFields.TITLE)?.takeIf { it.isNotBlank() } ?: return null
    val amount = longOrNull(ExpenseFields.AMOUNT_MINOR)?.takeIf { it in 1..Money.MAX_MINOR } ?: return null
    val paidBy = getString(ExpenseFields.PAID_BY)?.takeIf { it.isNotBlank() } ?: return null
    val split = getString(ExpenseFields.SPLIT)?.takeIf { ExpenseSplit.fromKey(it) != null } ?: return null
    val category = getString(ExpenseFields.CATEGORY)?.takeIf { ExpenseCategory.fromKey(CustomCategory.baseKey(it)) != null } ?: return null
    val date = getString(ExpenseFields.DATE)?.takeIf { parseDate(it) != null } ?: return null
    val now = System.currentTimeMillis()
    return ExpenseEntity(
        id = id,
        coupleId = coupleId,
        tripId = tripId,
        title = title,
        amountMinor = amount,
        paidBy = paidBy,
        split = split,
        category = category,
        date = date,
        // Expenses saved before notes existed have none.
        notes = getString(ExpenseFields.NOTES).orEmpty(),
        createdBy = getString(ExpenseFields.CREATED_BY).orEmpty(),
        // Server timestamps are estimated until the server confirms them.
        createdAtMs = millis(ExpenseFields.CREATED_AT) ?: now,
        updatedAtMs = millis(ExpenseFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

/** The document id is the trip id. */
internal fun DocumentSnapshot.toBudgetEntity(coupleId: String, pending: Boolean): TripBudgetEntity? {
    val estimate = ServerTimestampBehavior.ESTIMATE
    fun millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

    val currency = getString(BudgetFields.CURRENCY)?.takeIf { Money.isKnownCurrency(it) } ?: return null
    val now = System.currentTimeMillis()
    return TripBudgetEntity(
        tripId = id,
        coupleId = coupleId,
        currency = currency,
        budgetMinor = longOrNull(BudgetFields.BUDGET_MINOR)?.takeIf { it in 1..Money.MAX_MINOR },
        createdBy = getString(BudgetFields.CREATED_BY).orEmpty(),
        createdAtMs = millis(BudgetFields.CREATED_AT) ?: now,
        updatedAtMs = millis(BudgetFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

/** A number field read safely: null when it is missing or not a number, instead of throwing. */
private fun DocumentSnapshot.longOrNull(field: String): Long? = try {
    getLong(field)
} catch (e: RuntimeException) {
    null
}

private fun parseDate(text: String): LocalDate? = try {
    LocalDate.parse(text)
} catch (e: DateTimeParseException) {
    null
}
