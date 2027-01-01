package com.twofold.app.data.places

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.data.local.PlaceEntity
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.Place
import com.twofold.app.domain.model.PlaceCategory
import com.twofold.app.domain.model.PlaceStatus
import com.twofold.app.domain.model.PlaceValidation
import com.twofold.app.domain.text.CustomCategory
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Firestore field names for `couples/{id}/places/{id}`. Keep in sync with `firestore.rules`. */
internal object PlaceFields {
    const val SCOPE = "scope"
    const val OWNER_UID = "ownerUid"
    const val NAME = "name"
    const val CATEGORY = "category"
    const val AREA = "area"
    const val ADDRESS = "address"
    const val MAP_LINK = "mapLink"
    const val NOTES = "notes"
    const val STATUS = "status"
    const val PLANNED_ON = "plannedOn"
    const val VISITED_ON = "visitedOn"
    const val RATING = "rating"
    const val FAVOURITE = "favourite"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

/** Returns null if the stored values are unreadable, so one bad row never crashes the list. */
internal fun PlaceEntity.toDomain(): Place? {
    val categoryKey = category
    val category = PlaceCategory.fromKey(CustomCategory.baseKey(categoryKey)) ?: return null
    val status = PlaceStatus.fromKey(status) ?: return null
    val scope = ItemScope.fromKey(scope) ?: return null
    val planned = plannedOn?.let { parseDate(it) ?: return null }
    val visited = visitedOn?.let { parseDate(it) ?: return null }
    return Place(
        id = id,
        scope = scope,
        ownerUid = ownerUid,
        name = name,
        category = category,
        area = area,
        address = address,
        mapLink = mapLink,
        notes = notes,
        status = status,
        plannedOn = planned,
        visitedOn = visited,
        rating = rating,
        favourite = favourite,
        createdBy = createdBy,
        createdAt = Instant.ofEpochMilli(createdAtMs),
        updatedAt = Instant.ofEpochMilli(updatedAtMs),
        pendingSync = pendingSync,
        customCategory = CustomCategory.customText(categoryKey).takeIf { category == PlaceCategory.OTHER },
    )
}

/**
 * The fields that differ between [old] and [new]. Only these are sent on update, so concurrent edits to different
 * fields merge. Identity fields (scope, owner, creator) and server-managed fields are never included.
 */
internal fun placeChanges(old: PlaceEntity, new: PlaceEntity): Map<String, Any?> = buildMap {
    if (old.name != new.name) put(PlaceFields.NAME, new.name)
    if (old.category != new.category) put(PlaceFields.CATEGORY, new.category)
    if (old.area != new.area) put(PlaceFields.AREA, new.area)
    if (old.address != new.address) put(PlaceFields.ADDRESS, new.address)
    if (old.mapLink != new.mapLink) put(PlaceFields.MAP_LINK, new.mapLink)
    if (old.notes != new.notes) put(PlaceFields.NOTES, new.notes)
    if (old.status != new.status) put(PlaceFields.STATUS, new.status)
    if (old.plannedOn != new.plannedOn) put(PlaceFields.PLANNED_ON, new.plannedOn)
    if (old.visitedOn != new.visitedOn) put(PlaceFields.VISITED_ON, new.visitedOn)
    if (old.rating != new.rating) put(PlaceFields.RATING, new.rating)
    if (old.favourite != new.favourite) put(PlaceFields.FAVOURITE, new.favourite)
}

/** Adds the server-assigned update time. */
internal fun Map<String, Any?>.toPlaceFirestoreUpdate(): Map<String, Any?> =
    this + (PlaceFields.UPDATED_AT to FieldValue.serverTimestamp())

internal fun PlaceEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    PlaceFields.SCOPE to scope,
    PlaceFields.OWNER_UID to ownerUid,
    PlaceFields.NAME to name,
    PlaceFields.CATEGORY to category,
    PlaceFields.AREA to area,
    PlaceFields.ADDRESS to address,
    PlaceFields.MAP_LINK to mapLink,
    PlaceFields.NOTES to notes,
    PlaceFields.STATUS to status,
    PlaceFields.PLANNED_ON to plannedOn,
    PlaceFields.VISITED_ON to visitedOn,
    PlaceFields.RATING to rating,
    PlaceFields.FAVOURITE to favourite,
    PlaceFields.CREATED_BY to createdBy,
    PlaceFields.CREATED_AT to FieldValue.serverTimestamp(),
    PlaceFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

/**
 * Parses a server document. Returns null if a required field is missing or malformed so the caller can count and
 * report the record instead of silently dropping it.
 */
internal fun DocumentSnapshot.toPlaceEntity(coupleId: String, pending: Boolean): PlaceEntity? {
    val estimate = ServerTimestampBehavior.ESTIMATE
    fun millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

    val scope = getString(PlaceFields.SCOPE)?.takeIf { ItemScope.fromKey(it) != null } ?: return null
    val owner = getString(PlaceFields.OWNER_UID) ?: return null
    val name = getString(PlaceFields.NAME)?.takeIf { it.isNotBlank() } ?: return null
    val category = getString(PlaceFields.CATEGORY)?.takeIf { PlaceCategory.fromKey(CustomCategory.baseKey(it)) != null } ?: return null
    val status = getString(PlaceFields.STATUS)?.takeIf { PlaceStatus.fromKey(it) != null } ?: return null
    val plannedOn = getString(PlaceFields.PLANNED_ON)
    if (plannedOn != null && parseDate(plannedOn) == null) return null
    val visitedOn = getString(PlaceFields.VISITED_ON)
    if (visitedOn != null && parseDate(visitedOn) == null) return null
    val rating = getLong(PlaceFields.RATING)?.toInt()?.takeIf { it in 0..PlaceValidation.MAX_RATING } ?: return null
    val now = System.currentTimeMillis()
    return PlaceEntity(
        id = id,
        coupleId = coupleId,
        scope = scope,
        ownerUid = owner,
        name = name,
        category = category,
        area = getString(PlaceFields.AREA).orEmpty(),
        address = getString(PlaceFields.ADDRESS).orEmpty(),
        // Places saved before map links existed have none.
        mapLink = getString(PlaceFields.MAP_LINK).orEmpty(),
        notes = getString(PlaceFields.NOTES).orEmpty(),
        status = status,
        plannedOn = plannedOn,
        visitedOn = visitedOn,
        rating = rating,
        favourite = getBoolean(PlaceFields.FAVOURITE) ?: false,
        createdBy = getString(PlaceFields.CREATED_BY).orEmpty(),
        // Server timestamps are estimated until the server confirms them.
        createdAtMs = millis(PlaceFields.CREATED_AT) ?: now,
        updatedAtMs = millis(PlaceFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

private fun parseDate(text: String): LocalDate? = try {
    LocalDate.parse(text)
} catch (_: DateTimeParseException) {
    null
}
