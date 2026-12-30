package com.twofold.app.data.places

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.data.local.PlaceEntity
import com.twofold.app.domain.model.Place
import com.twofold.app.domain.model.PlaceCategory
import com.twofold.app.domain.model.PlaceStatus
import com.twofold.app.domain.model.PlaceValidation
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Firestore field names for `couples/{id}/places/{id}`. Keep in sync with `firestore.rules`. */
internal object PlaceFields {
    const val NAME = "name"
    const val CATEGORY = "category"
    const val AREA = "area"
    const val ADDRESS = "address"
    const val NOTES = "notes"
    const val STATUS = "status"
    const val VISITED_ON = "visitedOn"
    const val RATING = "rating"
    const val FAVOURITE = "favourite"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

/** Returns null if the stored values are unreadable, so one bad row never crashes the list. */
internal fun PlaceEntity.toDomain(): Place? {
    val category = PlaceCategory.fromKey(category) ?: return null
    val status = PlaceStatus.fromKey(status) ?: return null
    val visited = visitedOn?.let { parseDate(it) ?: return null }
    return Place(
        id = id,
        name = name,
        category = category,
        area = area,
        address = address,
        notes = notes,
        status = status,
        visitedOn = visited,
        rating = rating,
        favourite = favourite,
        createdBy = createdBy,
        createdAt = Instant.ofEpochMilli(createdAtMs),
        updatedAt = Instant.ofEpochMilli(updatedAtMs),
        pendingSync = pendingSync,
    )
}

/**
 * The fields that differ between [old] and [new]. Only these are sent on update, so concurrent edits to different
 * fields merge. Identity and server-managed fields are never included.
 */
internal fun placeChanges(old: PlaceEntity, new: PlaceEntity): Map<String, Any?> = buildMap {
    if (old.name != new.name) put(PlaceFields.NAME, new.name)
    if (old.category != new.category) put(PlaceFields.CATEGORY, new.category)
    if (old.area != new.area) put(PlaceFields.AREA, new.area)
    if (old.address != new.address) put(PlaceFields.ADDRESS, new.address)
    if (old.notes != new.notes) put(PlaceFields.NOTES, new.notes)
    if (old.status != new.status) put(PlaceFields.STATUS, new.status)
    if (old.visitedOn != new.visitedOn) put(PlaceFields.VISITED_ON, new.visitedOn)
    if (old.rating != new.rating) put(PlaceFields.RATING, new.rating)
    if (old.favourite != new.favourite) put(PlaceFields.FAVOURITE, new.favourite)
}

/** Adds the server-assigned update time. */
internal fun Map<String, Any?>.toPlaceFirestoreUpdate(): Map<String, Any?> =
    this + (PlaceFields.UPDATED_AT to FieldValue.serverTimestamp())

internal fun PlaceEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    PlaceFields.NAME to name,
    PlaceFields.CATEGORY to category,
    PlaceFields.AREA to area,
    PlaceFields.ADDRESS to address,
    PlaceFields.NOTES to notes,
    PlaceFields.STATUS to status,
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

    val name = getString(PlaceFields.NAME)?.takeIf { it.isNotBlank() } ?: return null
    val category = getString(PlaceFields.CATEGORY)?.takeIf { PlaceCategory.fromKey(it) != null } ?: return null
    val status = getString(PlaceFields.STATUS)?.takeIf { PlaceStatus.fromKey(it) != null } ?: return null
    val visitedOn = getString(PlaceFields.VISITED_ON)
    if (visitedOn != null && parseDate(visitedOn) == null) return null
    val rating = getLong(PlaceFields.RATING)?.toInt()?.takeIf { it in 0..PlaceValidation.MAX_RATING } ?: return null
    val now = System.currentTimeMillis()
    return PlaceEntity(
        id = id,
        coupleId = coupleId,
        name = name,
        category = category,
        area = getString(PlaceFields.AREA).orEmpty(),
        address = getString(PlaceFields.ADDRESS).orEmpty(),
        notes = getString(PlaceFields.NOTES).orEmpty(),
        status = status,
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
} catch (e: DateTimeParseException) {
    null
}
