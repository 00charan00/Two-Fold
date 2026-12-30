package com.twofold.app.data.trips

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.data.local.TripEntity
import com.twofold.app.domain.model.Trip
import com.twofold.app.domain.model.TripStatus
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Firestore field names for `couples/{id}/trips/{id}`. Keep in sync with `firestore.rules`. */
internal object TripFields {
    const val NAME = "name"
    const val DESTINATION = "destination"
    const val START_DATE = "startDate"
    const val END_DATE = "endDate"
    const val NOTES = "notes"
    const val STATUS = "status"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

/** Returns null if the stored dates are unreadable; callers fall back so one bad row never crashes the list. */
internal fun TripEntity.toDomain(): Trip? {
    val start = parseDate(startDate) ?: return null
    val end = parseDate(endDate) ?: return null
    return Trip(
        id = id,
        name = name,
        destination = destination,
        startDate = start,
        endDate = end,
        notes = notes,
        status = TripStatus.fromKey(status) ?: TripStatus.UPCOMING,
        createdBy = createdBy,
        createdAt = Instant.ofEpochMilli(createdAtMs),
        updatedAt = Instant.ofEpochMilli(updatedAtMs),
        pendingSync = pendingSync,
    )
}

/**
 * The fields that differ between [old] and [new] (dates as date-only text). Only these are sent on update, so
 * concurrent edits to different fields merge. Identity and server-managed fields are never included.
 */
internal fun tripChanges(old: TripEntity, new: TripEntity): Map<String, Any?> = buildMap {
    if (old.name != new.name) put(TripFields.NAME, new.name)
    if (old.destination != new.destination) put(TripFields.DESTINATION, new.destination)
    if (old.startDate != new.startDate) put(TripFields.START_DATE, new.startDate)
    if (old.endDate != new.endDate) put(TripFields.END_DATE, new.endDate)
    if (old.notes != new.notes) put(TripFields.NOTES, new.notes)
    if (old.status != new.status) put(TripFields.STATUS, new.status)
}

/** Adds the server-assigned update time. */
internal fun Map<String, Any?>.toTripFirestoreUpdate(): Map<String, Any?> =
    this + (TripFields.UPDATED_AT to FieldValue.serverTimestamp())

internal fun TripEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    TripFields.NAME to name,
    TripFields.DESTINATION to destination,
    TripFields.START_DATE to startDate,
    TripFields.END_DATE to endDate,
    TripFields.NOTES to notes,
    TripFields.STATUS to status,
    TripFields.CREATED_BY to createdBy,
    TripFields.CREATED_AT to FieldValue.serverTimestamp(),
    TripFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

/**
 * Parses a server document. Returns null if a required field is missing or malformed so the caller can count and
 * report the record instead of silently dropping it.
 */
internal fun DocumentSnapshot.toTripEntity(coupleId: String, pending: Boolean): TripEntity? {
    val estimate = ServerTimestampBehavior.ESTIMATE
    fun millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

    val name = getString(TripFields.NAME)?.takeIf { it.isNotBlank() } ?: return null
    val destination = getString(TripFields.DESTINATION)?.takeIf { it.isNotBlank() } ?: return null
    val start = getString(TripFields.START_DATE)?.takeIf { parseDate(it) != null } ?: return null
    val end = getString(TripFields.END_DATE)?.takeIf { parseDate(it) != null } ?: return null
    val now = System.currentTimeMillis()
    return TripEntity(
        id = id,
        coupleId = coupleId,
        name = name,
        destination = destination,
        startDate = start,
        endDate = end,
        notes = getString(TripFields.NOTES).orEmpty(),
        // Trips saved before statuses existed have none; they count as upcoming (what they showed as).
        status = getString(TripFields.STATUS)?.takeIf { TripStatus.fromKey(it) != null } ?: TripStatus.UPCOMING.key,
        createdBy = getString(TripFields.CREATED_BY).orEmpty(),
        // Server timestamps are estimated until the server confirms them.
        createdAtMs = millis(TripFields.CREATED_AT) ?: now,
        updatedAtMs = millis(TripFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

private fun parseDate(text: String): LocalDate? = try {
    LocalDate.parse(text)
} catch (e: DateTimeParseException) {
    null
}
