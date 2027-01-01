package com.twofold.app.data.subscriptions

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.data.local.SubscriptionEntity
import com.twofold.app.domain.model.BillingFrequency
import com.twofold.app.domain.model.IntervalUnit
import com.twofold.app.domain.model.Money
import com.twofold.app.domain.model.Subscription
import com.twofold.app.domain.model.SubscriptionCategory
import com.twofold.app.domain.text.CustomCategory
import com.twofold.app.domain.model.SubscriptionStatus
import com.twofold.app.domain.model.SubscriptionValidation
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Firestore field names for `couples/{id}/subscriptions/{id}`. Keep in sync with `firestore.rules`. */
internal object SubscriptionFields {
    const val NAME = "name"
    const val AMOUNT_MINOR = "amountMinor"
    const val CURRENCY = "currency"
    const val FREQUENCY = "frequency"
    const val CUSTOM_EVERY = "customEvery"
    const val CUSTOM_UNIT = "customUnit"
    const val BILLING_ANCHOR = "billingAnchor"
    const val NEXT_BILLING = "nextBilling"
    const val CATEGORY = "category"
    const val PAYMENT_METHOD = "paymentMethod"
    const val PAID_BY = "paidBy"
    const val NOTES = "notes"
    const val STATUS = "status"
    const val CANCELLED_ON = "cancelledOn"
    const val LAST_RENEWED_ON = "lastRenewedOn"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

/** Returns null if the stored values are unreadable, so one bad row never crashes the list. */
internal fun SubscriptionEntity.toDomain(): Subscription? = Subscription(
    id = id,
    name = name,
    amountMinor = amountMinor,
    currency = currency,
    frequency = BillingFrequency.fromKey(frequency) ?: return null,
    customEvery = customEvery,
    customUnit = IntervalUnit.fromKey(customUnit) ?: return null,
    billingAnchor = parseDate(billingAnchor) ?: return null,
    nextBilling = parseDate(nextBilling) ?: return null,
    category = SubscriptionCategory.fromKey(CustomCategory.baseKey(category)) ?: return null,
    paymentMethod = paymentMethod,
    paidBy = paidBy,
    notes = notes,
    status = SubscriptionStatus.fromKey(status) ?: return null,
    cancelledOn = cancelledOn?.let { parseDate(it) ?: return null },
    lastRenewedOn = lastRenewedOn?.let { parseDate(it) ?: return null },
    createdBy = createdBy,
    createdAt = Instant.ofEpochMilli(createdAtMs),
    updatedAt = Instant.ofEpochMilli(updatedAtMs),
    pendingSync = pendingSync,
    customCategory = CustomCategory.customText(category).takeIf { CustomCategory.baseKey(category) == SubscriptionCategory.OTHER.key },
)

/**
 * The fields that differ between [old] and [new]. Only these are sent on update, so concurrent edits to different
 * fields merge. Identity and server-managed fields are never included; a cleared date is sent as an explicit null.
 */
internal fun subscriptionChanges(old: SubscriptionEntity, new: SubscriptionEntity): Map<String, Any?> = buildMap {
    if (old.name != new.name) put(SubscriptionFields.NAME, new.name)
    if (old.amountMinor != new.amountMinor) put(SubscriptionFields.AMOUNT_MINOR, new.amountMinor)
    if (old.currency != new.currency) put(SubscriptionFields.CURRENCY, new.currency)
    if (old.frequency != new.frequency) put(SubscriptionFields.FREQUENCY, new.frequency)
    if (old.customEvery != new.customEvery) put(SubscriptionFields.CUSTOM_EVERY, new.customEvery)
    if (old.customUnit != new.customUnit) put(SubscriptionFields.CUSTOM_UNIT, new.customUnit)
    if (old.billingAnchor != new.billingAnchor) put(SubscriptionFields.BILLING_ANCHOR, new.billingAnchor)
    if (old.nextBilling != new.nextBilling) put(SubscriptionFields.NEXT_BILLING, new.nextBilling)
    if (old.category != new.category) put(SubscriptionFields.CATEGORY, new.category)
    if (old.paymentMethod != new.paymentMethod) put(SubscriptionFields.PAYMENT_METHOD, new.paymentMethod)
    if (old.paidBy != new.paidBy) put(SubscriptionFields.PAID_BY, new.paidBy)
    if (old.notes != new.notes) put(SubscriptionFields.NOTES, new.notes)
    if (old.status != new.status) put(SubscriptionFields.STATUS, new.status)
    if (old.cancelledOn != new.cancelledOn) put(SubscriptionFields.CANCELLED_ON, new.cancelledOn)
    if (old.lastRenewedOn != new.lastRenewedOn) put(SubscriptionFields.LAST_RENEWED_ON, new.lastRenewedOn)
}

/** Adds the server-assigned update time. */
internal fun Map<String, Any?>.withSubscriptionUpdateTime(): Map<String, Any?> =
    this + (SubscriptionFields.UPDATED_AT to FieldValue.serverTimestamp())

internal fun SubscriptionEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    SubscriptionFields.NAME to name,
    SubscriptionFields.AMOUNT_MINOR to amountMinor,
    SubscriptionFields.CURRENCY to currency,
    SubscriptionFields.FREQUENCY to frequency,
    SubscriptionFields.CUSTOM_EVERY to customEvery,
    SubscriptionFields.CUSTOM_UNIT to customUnit,
    SubscriptionFields.BILLING_ANCHOR to billingAnchor,
    SubscriptionFields.NEXT_BILLING to nextBilling,
    SubscriptionFields.CATEGORY to category,
    SubscriptionFields.PAYMENT_METHOD to paymentMethod,
    SubscriptionFields.PAID_BY to paidBy,
    SubscriptionFields.NOTES to notes,
    SubscriptionFields.STATUS to status,
    SubscriptionFields.CANCELLED_ON to cancelledOn,
    SubscriptionFields.LAST_RENEWED_ON to lastRenewedOn,
    SubscriptionFields.CREATED_BY to createdBy,
    SubscriptionFields.CREATED_AT to FieldValue.serverTimestamp(),
    SubscriptionFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

/**
 * Parses a server document. Returns null if a required field is missing or malformed so the caller can count and
 * report the record instead of silently dropping it.
 */
internal fun DocumentSnapshot.toSubscriptionEntity(coupleId: String, pending: Boolean): SubscriptionEntity? {
    val estimate = ServerTimestampBehavior.ESTIMATE
    fun millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time
    fun dateOrNull(field: String): String? = getString(field)?.takeIf { parseDate(it) != null }

    val name = getString(SubscriptionFields.NAME)?.takeIf { it.isNotBlank() } ?: return null
    val amount = longOrNull(SubscriptionFields.AMOUNT_MINOR)?.takeIf { it in 1..Money.MAX_MINOR } ?: return null
    val currency = getString(SubscriptionFields.CURRENCY)?.takeIf { Money.isKnownCurrency(it) } ?: return null
    val frequency = getString(SubscriptionFields.FREQUENCY)?.takeIf { BillingFrequency.fromKey(it) != null } ?: return null
    val every = longOrNull(SubscriptionFields.CUSTOM_EVERY)?.toInt()
        ?.takeIf { it in 1..SubscriptionValidation.MAX_CUSTOM_EVERY } ?: return null
    val unit = getString(SubscriptionFields.CUSTOM_UNIT)?.takeIf { IntervalUnit.fromKey(it) != null } ?: return null
    val anchor = dateOrNull(SubscriptionFields.BILLING_ANCHOR) ?: return null
    val next = dateOrNull(SubscriptionFields.NEXT_BILLING) ?: return null
    val category = getString(SubscriptionFields.CATEGORY)?.takeIf { SubscriptionCategory.fromKey(CustomCategory.baseKey(it)) != null } ?: return null
    val paidBy = getString(SubscriptionFields.PAID_BY)?.takeIf { it.isNotBlank() } ?: return null
    val status = getString(SubscriptionFields.STATUS)?.takeIf { SubscriptionStatus.fromKey(it) != null } ?: return null
    val cancelledRaw = getString(SubscriptionFields.CANCELLED_ON)
    if (cancelledRaw != null && parseDate(cancelledRaw) == null) return null
    val renewedRaw = getString(SubscriptionFields.LAST_RENEWED_ON)
    if (renewedRaw != null && parseDate(renewedRaw) == null) return null
    val now = System.currentTimeMillis()
    return SubscriptionEntity(
        id = id,
        coupleId = coupleId,
        name = name,
        amountMinor = amount,
        currency = currency,
        frequency = frequency,
        customEvery = every,
        customUnit = unit,
        billingAnchor = anchor,
        nextBilling = next,
        category = category,
        paymentMethod = getString(SubscriptionFields.PAYMENT_METHOD).orEmpty(),
        paidBy = paidBy,
        notes = getString(SubscriptionFields.NOTES).orEmpty(),
        status = status,
        cancelledOn = cancelledRaw,
        lastRenewedOn = renewedRaw,
        createdBy = getString(SubscriptionFields.CREATED_BY).orEmpty(),
        // Server timestamps are estimated until the server confirms them.
        createdAtMs = millis(SubscriptionFields.CREATED_AT) ?: now,
        updatedAtMs = millis(SubscriptionFields.UPDATED_AT) ?: now,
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
