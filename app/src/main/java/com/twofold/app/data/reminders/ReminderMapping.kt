package com.twofold.app.data.reminders

import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.twofold.app.data.local.ReminderEntity
import com.twofold.app.domain.model.Recurrence
import com.twofold.app.domain.model.RecurrenceUnit
import com.twofold.app.domain.model.Reminder
import com.twofold.app.domain.model.ReminderScope
import java.time.Instant

/** Firestore field names for `couples/{id}/reminders/{id}`. Keep in sync with `firestore.rules`. */
internal object ReminderFields {
    const val TITLE = "title"
    const val DESCRIPTION = "description"
    const val DUE_AT = "dueAt"
    const val ANCHOR_AT = "anchorAt"
    const val RECURRENCE_UNIT = "recurrenceUnit"
    const val RECURRENCE_INTERVAL = "recurrenceInterval"
    const val REMIND_BEFORE = "remindBeforeMinutes"
    const val COMPLETED = "completed"
    const val COMPLETED_AT = "completedAt"
    const val SCOPE = "scope"
    const val OWNER_UID = "ownerUid"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

internal fun ReminderEntity.toDomain(): Reminder = Reminder(
    id = id,
    scope = ReminderScope.fromKey(scope) ?: ReminderScope.PERSONAL,
    ownerUid = ownerUid,
    title = title,
    description = description,
    dueAt = Instant.ofEpochMilli(dueAtMs),
    anchorAt = Instant.ofEpochMilli(anchorAtMs),
    recurrence = Recurrence(
        unit = RecurrenceUnit.entries.firstOrNull { it.name == recurrenceUnit } ?: RecurrenceUnit.NONE,
        interval = recurrenceInterval,
    ),
    remindBeforeMinutes = remindBeforeMinutes,
    completed = completed,
    completedAt = completedAtMs?.let(Instant::ofEpochMilli),
    createdBy = createdBy,
    createdAt = Instant.ofEpochMilli(createdAtMs),
    updatedAt = Instant.ofEpochMilli(updatedAtMs),
    pendingSync = pendingSync,
)

/**
 * The fields that differ between [old] and [new], as plain values (Instants for times).
 * Only these are sent on update, which is what makes concurrent edits to *different* fields merge
 * instead of one overwriting the other. Immutable and server-managed fields are never included.
 */
internal fun reminderChanges(old: ReminderEntity, new: ReminderEntity): Map<String, Any?> = buildMap {
    if (old.title != new.title) put(ReminderFields.TITLE, new.title)
    if (old.description != new.description) put(ReminderFields.DESCRIPTION, new.description)
    if (old.dueAtMs != new.dueAtMs) put(ReminderFields.DUE_AT, Instant.ofEpochMilli(new.dueAtMs))
    if (old.anchorAtMs != new.anchorAtMs) put(ReminderFields.ANCHOR_AT, Instant.ofEpochMilli(new.anchorAtMs))
    if (old.recurrenceUnit != new.recurrenceUnit) put(ReminderFields.RECURRENCE_UNIT, new.recurrenceUnit)
    if (old.recurrenceInterval != new.recurrenceInterval) put(ReminderFields.RECURRENCE_INTERVAL, new.recurrenceInterval)
    if (old.remindBeforeMinutes != new.remindBeforeMinutes) put(ReminderFields.REMIND_BEFORE, new.remindBeforeMinutes)
    if (old.completed != new.completed) put(ReminderFields.COMPLETED, new.completed)
    if (old.completedAtMs != new.completedAtMs) {
        put(ReminderFields.COMPLETED_AT, new.completedAtMs?.let(Instant::ofEpochMilli))
    }
}

/** Converts plain values (Instant) to Firestore types and adds the server-assigned update time. */
internal fun Map<String, Any?>.toFirestoreUpdate(): Map<String, Any?> =
    mapValues { (_, v) -> if (v is Instant) v.toTimestamp() else v } + (ReminderFields.UPDATED_AT to FieldValue.serverTimestamp())

internal fun ReminderEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    ReminderFields.TITLE to title,
    ReminderFields.DESCRIPTION to description,
    ReminderFields.DUE_AT to Instant.ofEpochMilli(dueAtMs).toTimestamp(),
    ReminderFields.ANCHOR_AT to Instant.ofEpochMilli(anchorAtMs).toTimestamp(),
    ReminderFields.RECURRENCE_UNIT to recurrenceUnit,
    ReminderFields.RECURRENCE_INTERVAL to recurrenceInterval,
    ReminderFields.REMIND_BEFORE to remindBeforeMinutes,
    ReminderFields.COMPLETED to completed,
    ReminderFields.COMPLETED_AT to completedAtMs?.let { Instant.ofEpochMilli(it).toTimestamp() },
    ReminderFields.SCOPE to scope,
    ReminderFields.OWNER_UID to ownerUid,
    ReminderFields.CREATED_BY to createdBy,
    ReminderFields.CREATED_AT to FieldValue.serverTimestamp(),
    ReminderFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

/**
 * Parses a server document. Returns null if a required field is missing or malformed so the caller can
 * count and report the record instead of silently dropping it.
 */
internal fun DocumentSnapshot.toReminderEntity(coupleId: String, pending: Boolean): ReminderEntity? {
    val estimate = ServerTimestampBehavior.ESTIMATE
    fun millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

    val title = getString(ReminderFields.TITLE) ?: return null
    val scope = ReminderScope.fromKey(getString(ReminderFields.SCOPE)) ?: return null
    val owner = getString(ReminderFields.OWNER_UID) ?: return null
    val unit = getString(ReminderFields.RECURRENCE_UNIT)?.takeIf { name -> RecurrenceUnit.entries.any { it.name == name } }
        ?: return null
    val due = millis(ReminderFields.DUE_AT) ?: return null
    val now = System.currentTimeMillis()
    return ReminderEntity(
        id = id,
        coupleId = coupleId,
        scope = scope.key,
        ownerUid = owner,
        title = title,
        description = getString(ReminderFields.DESCRIPTION).orEmpty(),
        dueAtMs = due,
        anchorAtMs = millis(ReminderFields.ANCHOR_AT) ?: due,
        recurrenceUnit = unit,
        recurrenceInterval = getLong(ReminderFields.RECURRENCE_INTERVAL)?.toInt() ?: 1,
        remindBeforeMinutes = getLong(ReminderFields.REMIND_BEFORE)?.toInt() ?: 0,
        completed = getBoolean(ReminderFields.COMPLETED) ?: false,
        completedAtMs = millis(ReminderFields.COMPLETED_AT),
        createdBy = getString(ReminderFields.CREATED_BY).orEmpty(),
        // Server timestamps are estimated until the server confirms them.
        createdAtMs = millis(ReminderFields.CREATED_AT) ?: now,
        updatedAtMs = millis(ReminderFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

private fun Instant.toTimestamp() = Timestamp(epochSecond, nano)
