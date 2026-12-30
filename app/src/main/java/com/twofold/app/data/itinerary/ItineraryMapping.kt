package com.twofold.app.data.itinerary

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.data.local.ItineraryItemEntity
import com.twofold.app.domain.model.ItineraryItem
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

/** Firestore field names for `couples/{id}/itineraryItems/{id}`. Keep in sync with `firestore.rules`. */
internal object ItineraryFields {
    const val TRIP_ID = "tripId"
    const val DATE = "date"
    const val TIME = "time"
    const val END_TIME = "endTime"
    const val POSITION = "position"
    const val TITLE = "title"
    const val PLACE = "place"
    const val NOTES = "notes"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

/** Wall-clock time of day as stored in Room and Firestore: `HH:mm`, never with seconds or a zone. */
private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

internal fun LocalTime.toStorageText(): String = timeFormatter.format(this)

/** Returns null if the stored date or time is unreadable; callers skip the row so one bad row never crashes the list. */
internal fun ItineraryItemEntity.toDomain(): ItineraryItem? {
    val parsedDate = parseDate(date) ?: return null
    val parsedTime = if (time == null) null else parseTime(time) ?: return null
    val parsedEnd = if (endTime == null) null else parseTime(endTime) ?: return null
    return ItineraryItem(
        id = id,
        tripId = tripId,
        date = parsedDate,
        time = parsedTime,
        title = title,
        place = place,
        notes = notes,
        endTime = parsedEnd,
        position = position,
        createdBy = createdBy,
        createdAt = Instant.ofEpochMilli(createdAtMs),
        updatedAt = Instant.ofEpochMilli(updatedAtMs),
        pendingSync = pendingSync,
    )
}

/**
 * The fields that differ between [old] and [new]. Only these are sent on update, so concurrent edits to different
 * fields merge. A cleared time is sent as an explicit null. Identity (`tripId`, `createdBy`, `createdAt`) and
 * server-managed fields are never included.
 */
internal fun itineraryChanges(old: ItineraryItemEntity, new: ItineraryItemEntity): Map<String, Any?> = buildMap {
    if (old.date != new.date) put(ItineraryFields.DATE, new.date)
    if (old.time != new.time) put(ItineraryFields.TIME, new.time)
    if (old.endTime != new.endTime) put(ItineraryFields.END_TIME, new.endTime)
    if (old.position != new.position) put(ItineraryFields.POSITION, new.position)
    if (old.title != new.title) put(ItineraryFields.TITLE, new.title)
    if (old.place != new.place) put(ItineraryFields.PLACE, new.place)
    if (old.notes != new.notes) put(ItineraryFields.NOTES, new.notes)
}

/** Adds the server-assigned update time. */
internal fun Map<String, Any?>.toItineraryFirestoreUpdate(): Map<String, Any?> =
    this + (ItineraryFields.UPDATED_AT to FieldValue.serverTimestamp())

internal fun ItineraryItemEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    ItineraryFields.TRIP_ID to tripId,
    ItineraryFields.DATE to date,
    ItineraryFields.TIME to time,
    ItineraryFields.END_TIME to endTime,
    ItineraryFields.POSITION to position,
    ItineraryFields.TITLE to title,
    ItineraryFields.PLACE to place,
    ItineraryFields.NOTES to notes,
    ItineraryFields.CREATED_BY to createdBy,
    ItineraryFields.CREATED_AT to FieldValue.serverTimestamp(),
    ItineraryFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

/**
 * Parses a server document. Returns null if a required field is missing or malformed so the caller can count and
 * report the record instead of silently dropping it.
 */
internal fun DocumentSnapshot.toItineraryEntity(coupleId: String, pending: Boolean): ItineraryItemEntity? {
    val estimate = ServerTimestampBehavior.ESTIMATE
    fun millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

    val tripId = getString(ItineraryFields.TRIP_ID)?.takeIf { it.isNotBlank() } ?: return null
    val title = getString(ItineraryFields.TITLE)?.takeIf { it.isNotBlank() } ?: return null
    val date = getString(ItineraryFields.DATE)?.takeIf { parseDate(it) != null } ?: return null
    val time = getString(ItineraryFields.TIME)
    if (time != null && parseTime(time) == null) return null
    // Items saved before end times and positions existed have neither field.
    val endTime = getString(ItineraryFields.END_TIME)
    if (endTime != null && parseTime(endTime) == null) return null
    val position = getLong(ItineraryFields.POSITION)?.toInt() ?: 0
    val now = System.currentTimeMillis()
    return ItineraryItemEntity(
        id = id,
        coupleId = coupleId,
        tripId = tripId,
        date = date,
        time = time,
        title = title,
        place = getString(ItineraryFields.PLACE).orEmpty(),
        notes = getString(ItineraryFields.NOTES).orEmpty(),
        endTime = endTime,
        position = position,
        createdBy = getString(ItineraryFields.CREATED_BY).orEmpty(),
        // Server timestamps are estimated until the server confirms them.
        createdAtMs = millis(ItineraryFields.CREATED_AT) ?: now,
        updatedAtMs = millis(ItineraryFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

private fun parseDate(text: String): LocalDate? = try {
    LocalDate.parse(text)
} catch (e: DateTimeParseException) {
    null
}

private fun parseTime(text: String): LocalTime? = try {
    LocalTime.parse(text, timeFormatter)
} catch (e: DateTimeParseException) {
    null
}
