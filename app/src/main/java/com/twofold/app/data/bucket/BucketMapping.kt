package com.twofold.app.data.bucket

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.data.local.BucketItemEntity
import com.twofold.app.domain.model.BucketCategory
import com.twofold.app.domain.model.BucketItem
import com.twofold.app.domain.model.BucketKind
import com.twofold.app.domain.model.BucketPriority
import com.twofold.app.domain.model.ItemScope
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Firestore field names for `couples/{id}/bucketItems/{id}`. Keep in sync with `firestore.rules`. */
internal object BucketFields {
    const val KIND = "kind"
    const val TITLE = "title"
    const val DESCRIPTION = "description"
    const val NOTES = "notes"
    const val CATEGORY = "category"
    const val PRIORITY = "priority"
    const val TARGET_DATE = "targetDate"
    const val COMPLETED = "completed"
    const val COMPLETED_AT = "completedAt"
    const val SCOPE = "scope"
    const val OWNER_UID = "ownerUid"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

internal fun BucketItemEntity.toDomain(): BucketItem = BucketItem(
    id = id,
    scope = ItemScope.fromKey(scope) ?: ItemScope.PERSONAL,
    ownerUid = ownerUid,
    kind = BucketKind.fromKey(kind) ?: BucketKind.BUCKET,
    title = title,
    description = description,
    notes = notes,
    category = BucketCategory.parse(category),
    priority = BucketPriority.fromKey(priority) ?: BucketPriority.MEDIUM,
    targetDate = targetDate?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
    completed = completed,
    completedAt = completedAtMs?.let(Instant::ofEpochMilli),
    createdBy = createdBy,
    createdAt = Instant.ofEpochMilli(createdAtMs),
    updatedAt = Instant.ofEpochMilli(updatedAtMs),
    pendingSync = pendingSync,
)

/**
 * The fields that differ between [old] and [new] (Instants for times, text for the date-only target).
 * Only these are sent on update, so concurrent edits to different fields merge. Identity and
 * server-managed fields are never included.
 */
internal fun bucketChanges(old: BucketItemEntity, new: BucketItemEntity): Map<String, Any?> = buildMap {
    if (old.kind != new.kind) put(BucketFields.KIND, new.kind)
    if (old.title != new.title) put(BucketFields.TITLE, new.title)
    if (old.description != new.description) put(BucketFields.DESCRIPTION, new.description)
    if (old.notes != new.notes) put(BucketFields.NOTES, new.notes)
    if (old.category != new.category) put(BucketFields.CATEGORY, new.category)
    if (old.priority != new.priority) put(BucketFields.PRIORITY, new.priority)
    if (old.targetDate != new.targetDate) put(BucketFields.TARGET_DATE, new.targetDate)
    if (old.completed != new.completed) put(BucketFields.COMPLETED, new.completed)
    if (old.completedAtMs != new.completedAtMs) {
        put(BucketFields.COMPLETED_AT, new.completedAtMs?.let(Instant::ofEpochMilli))
    }
}

/** Converts plain values (Instant) to Firestore types and adds the server-assigned update time. */
internal fun Map<String, Any?>.toBucketFirestoreUpdate(): Map<String, Any?> =
    mapValues { (_, v) -> if (v is Instant) v.toTimestamp() else v } + (BucketFields.UPDATED_AT to FieldValue.serverTimestamp())

internal fun BucketItemEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    BucketFields.KIND to kind,
    BucketFields.TITLE to title,
    BucketFields.DESCRIPTION to description,
    BucketFields.NOTES to notes,
    BucketFields.CATEGORY to category,
    BucketFields.PRIORITY to priority,
    BucketFields.TARGET_DATE to targetDate,
    BucketFields.COMPLETED to completed,
    BucketFields.COMPLETED_AT to completedAtMs?.let { Instant.ofEpochMilli(it).toTimestamp() },
    BucketFields.SCOPE to scope,
    BucketFields.OWNER_UID to ownerUid,
    BucketFields.CREATED_BY to createdBy,
    BucketFields.CREATED_AT to FieldValue.serverTimestamp(),
    BucketFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

/**
 * Parses a server document. Returns null if a required field is missing or malformed so the caller can count and
 * report the record instead of silently dropping it.
 */
internal fun DocumentSnapshot.toBucketEntity(coupleId: String, pending: Boolean): BucketItemEntity? {
    val estimate = ServerTimestampBehavior.ESTIMATE
    fun millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

    val title = getString(BucketFields.TITLE) ?: return null
    val scope = ItemScope.fromKey(getString(BucketFields.SCOPE)) ?: return null
    val owner = getString(BucketFields.OWNER_UID) ?: return null
    val kind = BucketKind.fromKey(getString(BucketFields.KIND)) ?: return null
    val priority = BucketPriority.fromKey(getString(BucketFields.PRIORITY)) ?: return null
    val category = getString(BucketFields.CATEGORY)?.takeIf { it.isNotBlank() } ?: return null
    val targetDate = getString(BucketFields.TARGET_DATE)
    if (targetDate != null && !isIsoDate(targetDate)) return null
    val now = System.currentTimeMillis()
    return BucketItemEntity(
        id = id,
        coupleId = coupleId,
        scope = scope.key,
        ownerUid = owner,
        kind = kind.key,
        title = title,
        description = getString(BucketFields.DESCRIPTION).orEmpty(),
        notes = getString(BucketFields.NOTES).orEmpty(),
        category = category,
        priority = priority.key,
        targetDate = targetDate,
        completed = getBoolean(BucketFields.COMPLETED) ?: false,
        completedAtMs = millis(BucketFields.COMPLETED_AT),
        createdBy = getString(BucketFields.CREATED_BY).orEmpty(),
        // Server timestamps are estimated until the server confirms them.
        createdAtMs = millis(BucketFields.CREATED_AT) ?: now,
        updatedAtMs = millis(BucketFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

internal fun isIsoDate(text: String): Boolean = try {
    LocalDate.parse(text)
    true
} catch (e: DateTimeParseException) {
    false
}

private fun Instant.toTimestamp() = Timestamp(epochSecond, nano)
