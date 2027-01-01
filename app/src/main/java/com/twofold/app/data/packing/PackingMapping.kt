package com.twofold.app.data.packing

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.data.local.PackingItemEntity
import com.twofold.app.data.local.PackingTemplateEntity
import com.twofold.app.domain.model.PackingCategory
import com.twofold.app.domain.text.CustomCategory
import com.twofold.app.domain.model.PackingItem
import com.twofold.app.domain.model.PackingTemplate
import com.twofold.app.domain.model.TemplateValidation
import java.time.Instant

/** Firestore field names for `couples/{id}/packingItems/{id}`. Keep in sync with `firestore.rules`. */
internal object PackingFields {
    const val TRIP_ID = "tripId"
    const val NAME = "name"
    const val PACKED = "packed"
    const val CATEGORY = "category"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

/** Firestore field names for `couples/{id}/packingTemplates/{id}`. Keep in sync with `firestore.rules`. */
internal object TemplateFields {
    const val NAME = "name"
    const val ITEMS_TEXT = "itemsText"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

internal fun PackingItemEntity.toDomain(): PackingItem = PackingItem(
    id = id,
    tripId = tripId,
    name = name,
    packed = packed,
    category = PackingCategory.fromKey(CustomCategory.baseKey(category)) ?: PackingCategory.OTHER,
    createdBy = createdBy,
    createdAt = Instant.ofEpochMilli(createdAtMs),
    updatedAt = Instant.ofEpochMilli(updatedAtMs),
    pendingSync = pendingSync,
    customCategory = CustomCategory.customText(category).takeIf { CustomCategory.baseKey(category) == PackingCategory.OTHER.key },
)

internal fun PackingTemplateEntity.toDomain(): PackingTemplate = PackingTemplate(
    id = id,
    name = name,
    items = TemplateValidation.fromStorageText(itemsText),
    createdBy = createdBy,
    createdAt = Instant.ofEpochMilli(createdAtMs),
    updatedAt = Instant.ofEpochMilli(updatedAtMs),
    pendingSync = pendingSync,
)

/**
 * The fields that differ between [old] and [new]. Only these are sent on update, so concurrent edits to different
 * fields merge (one partner ticking an item while the other renames it). Identity fields are never included.
 */
internal fun packingChanges(old: PackingItemEntity, new: PackingItemEntity): Map<String, Any?> = buildMap {
    if (old.name != new.name) put(PackingFields.NAME, new.name)
    if (old.packed != new.packed) put(PackingFields.PACKED, new.packed)
    if (old.category != new.category) put(PackingFields.CATEGORY, new.category)
}

/** The fields of a template that differ between [old] and [new]; only these are sent on update. */
internal fun templateChanges(old: PackingTemplateEntity, new: PackingTemplateEntity): Map<String, Any?> = buildMap {
    if (old.name != new.name) put(TemplateFields.NAME, new.name)
    if (old.itemsText != new.itemsText) put(TemplateFields.ITEMS_TEXT, new.itemsText)
}

/** Adds the server-assigned update time to a template update. */
internal fun Map<String, Any?>.toTemplateFirestoreUpdate(): Map<String, Any?> =
    this + (TemplateFields.UPDATED_AT to FieldValue.serverTimestamp())

/** Adds the server-assigned update time. */
internal fun Map<String, Any?>.toPackingFirestoreUpdate(): Map<String, Any?> =
    this + (PackingFields.UPDATED_AT to FieldValue.serverTimestamp())

internal fun PackingItemEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    PackingFields.TRIP_ID to tripId,
    PackingFields.NAME to name,
    PackingFields.PACKED to packed,
    PackingFields.CATEGORY to category,
    PackingFields.CREATED_BY to createdBy,
    PackingFields.CREATED_AT to FieldValue.serverTimestamp(),
    PackingFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

internal fun PackingTemplateEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    TemplateFields.NAME to name,
    TemplateFields.ITEMS_TEXT to itemsText,
    TemplateFields.CREATED_BY to createdBy,
    TemplateFields.CREATED_AT to FieldValue.serverTimestamp(),
    TemplateFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

/**
 * Parses a server document. Returns null if a required field is missing or malformed so the caller can count and
 * report the record instead of silently dropping it.
 */
internal fun DocumentSnapshot.toPackingEntity(coupleId: String, pending: Boolean): PackingItemEntity? {
    val estimate = ServerTimestampBehavior.ESTIMATE
    fun millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

    val tripId = getString(PackingFields.TRIP_ID)?.takeIf { it.isNotBlank() } ?: return null
    val name = getString(PackingFields.NAME)?.takeIf { it.isNotBlank() } ?: return null
    val packed = getBoolean(PackingFields.PACKED) ?: return null
    val now = System.currentTimeMillis()
    return PackingItemEntity(
        id = id,
        coupleId = coupleId,
        tripId = tripId,
        name = name,
        packed = packed,
        // Items saved before categories existed have none; they count as "other".
        category = getString(PackingFields.CATEGORY)?.takeIf { PackingCategory.fromKey(CustomCategory.baseKey(it)) != null } ?: PackingCategory.OTHER.key,
        createdBy = getString(PackingFields.CREATED_BY).orEmpty(),
        // Server timestamps are estimated until the server confirms them.
        createdAtMs = millis(PackingFields.CREATED_AT) ?: now,
        updatedAtMs = millis(PackingFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

internal fun DocumentSnapshot.toTemplateEntity(coupleId: String, pending: Boolean): PackingTemplateEntity? {
    val estimate = ServerTimestampBehavior.ESTIMATE
    fun millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

    val name = getString(TemplateFields.NAME)?.takeIf { it.isNotBlank() } ?: return null
    val itemsText = getString(TemplateFields.ITEMS_TEXT) ?: return null
    val now = System.currentTimeMillis()
    return PackingTemplateEntity(
        id = id,
        coupleId = coupleId,
        name = name,
        itemsText = itemsText,
        createdBy = getString(TemplateFields.CREATED_BY).orEmpty(),
        createdAtMs = millis(TemplateFields.CREATED_AT) ?: now,
        updatedAtMs = millis(TemplateFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}
