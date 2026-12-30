package com.twofold.app.data.watch

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.data.local.WatchItemEntity
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.WatchItem
import com.twofold.app.domain.model.WatchStatus
import com.twofold.app.domain.model.WatchType
import com.twofold.app.domain.model.WatchValidation
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Firestore field names for `couples/{id}/watchItems/{id}`. Keep in sync with `firestore.rules`. */
internal object WatchFields {
    const val SCOPE = "scope"
    const val OWNER_UID = "ownerUid"
    const val TITLE = "title"
    const val TYPE = "type"
    const val GENRE = "genre"
    const val LANGUAGE = "language"
    const val PLATFORM = "platform"
    const val RELEASE_YEAR = "releaseYear"
    const val DESCRIPTION = "description"
    const val NOTES = "notes"
    const val STATUS = "status"
    const val RATING = "rating"
    const val WATCHED_ON = "watchedOn"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

/** Returns null if the stored values are unreadable, so one bad row never crashes the list. */
internal fun WatchItemEntity.toDomain(): WatchItem? {
    val type = WatchType.fromKey(type) ?: return null
    val status = WatchStatus.fromKey(status) ?: return null
    val scope = ItemScope.fromKey(scope) ?: return null
    val watched = watchedOn?.let { parseDate(it) ?: return null }
    return WatchItem(
        id = id,
        scope = scope,
        ownerUid = ownerUid,
        title = title,
        type = type,
        genre = genre,
        language = language,
        platform = platform,
        releaseYear = releaseYear,
        description = description,
        notes = notes,
        status = status,
        rating = rating,
        watchedOn = watched,
        createdBy = createdBy,
        createdAt = Instant.ofEpochMilli(createdAtMs),
        updatedAt = Instant.ofEpochMilli(updatedAtMs),
        pendingSync = pendingSync,
    )
}

/**
 * The fields that differ between [old] and [new]. Only these are sent on update, so concurrent edits to different
 * fields merge. Identity fields (scope, owner, creator) and server-managed fields are never included.
 */
internal fun watchChanges(old: WatchItemEntity, new: WatchItemEntity): Map<String, Any?> = buildMap {
    if (old.title != new.title) put(WatchFields.TITLE, new.title)
    if (old.type != new.type) put(WatchFields.TYPE, new.type)
    if (old.genre != new.genre) put(WatchFields.GENRE, new.genre)
    if (old.language != new.language) put(WatchFields.LANGUAGE, new.language)
    if (old.platform != new.platform) put(WatchFields.PLATFORM, new.platform)
    if (old.releaseYear != new.releaseYear) put(WatchFields.RELEASE_YEAR, new.releaseYear)
    if (old.description != new.description) put(WatchFields.DESCRIPTION, new.description)
    if (old.notes != new.notes) put(WatchFields.NOTES, new.notes)
    if (old.status != new.status) put(WatchFields.STATUS, new.status)
    if (old.rating != new.rating) put(WatchFields.RATING, new.rating)
    if (old.watchedOn != new.watchedOn) put(WatchFields.WATCHED_ON, new.watchedOn)
}

/** Adds the server-assigned update time. */
internal fun Map<String, Any?>.toWatchFirestoreUpdate(): Map<String, Any?> =
    this + (WatchFields.UPDATED_AT to FieldValue.serverTimestamp())

internal fun WatchItemEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    WatchFields.SCOPE to scope,
    WatchFields.OWNER_UID to ownerUid,
    WatchFields.TITLE to title,
    WatchFields.TYPE to type,
    WatchFields.GENRE to genre,
    WatchFields.LANGUAGE to language,
    WatchFields.PLATFORM to platform,
    WatchFields.RELEASE_YEAR to releaseYear,
    WatchFields.DESCRIPTION to description,
    WatchFields.NOTES to notes,
    WatchFields.STATUS to status,
    WatchFields.RATING to rating,
    WatchFields.WATCHED_ON to watchedOn,
    WatchFields.CREATED_BY to createdBy,
    WatchFields.CREATED_AT to FieldValue.serverTimestamp(),
    WatchFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

/**
 * Parses a server document. Returns null if a required field is missing or malformed so the caller can count and
 * report the record instead of silently dropping it.
 */
internal fun DocumentSnapshot.toWatchEntity(coupleId: String, pending: Boolean): WatchItemEntity? {
    val estimate = ServerTimestampBehavior.ESTIMATE
    fun millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

    val scope = getString(WatchFields.SCOPE)?.takeIf { ItemScope.fromKey(it) != null } ?: return null
    val owner = getString(WatchFields.OWNER_UID) ?: return null
    val title = getString(WatchFields.TITLE)?.takeIf { it.isNotBlank() } ?: return null
    val type = getString(WatchFields.TYPE)?.takeIf { WatchType.fromKey(it) != null } ?: return null
    val status = getString(WatchFields.STATUS)?.takeIf { WatchStatus.fromKey(it) != null } ?: return null
    val watchedOn = getString(WatchFields.WATCHED_ON)
    if (watchedOn != null && parseDate(watchedOn) == null) return null
    val rating = getLong(WatchFields.RATING)?.toInt()?.takeIf { it in 0..WatchValidation.MAX_RATING } ?: return null
    val year = getLong(WatchFields.RELEASE_YEAR)?.toInt()
    if (year != null && year !in WatchValidation.MIN_YEAR..WatchValidation.MAX_YEAR) return null
    val now = System.currentTimeMillis()
    return WatchItemEntity(
        id = id,
        coupleId = coupleId,
        scope = scope,
        ownerUid = owner,
        title = title,
        type = type,
        genre = getString(WatchFields.GENRE).orEmpty(),
        language = getString(WatchFields.LANGUAGE).orEmpty(),
        platform = getString(WatchFields.PLATFORM).orEmpty(),
        releaseYear = year,
        description = getString(WatchFields.DESCRIPTION).orEmpty(),
        notes = getString(WatchFields.NOTES).orEmpty(),
        status = status,
        rating = rating,
        watchedOn = watchedOn,
        createdBy = getString(WatchFields.CREATED_BY).orEmpty(),
        // Server timestamps are estimated until the server confirms them.
        createdAtMs = millis(WatchFields.CREATED_AT) ?: now,
        updatedAtMs = millis(WatchFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

private fun parseDate(text: String): LocalDate? = try {
    LocalDate.parse(text)
} catch (_: DateTimeParseException) {
    null
}
