package com.twofold.app.data.office

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.data.local.HolidayEntity
import com.twofold.app.data.local.LeaveEntity
import com.twofold.app.data.local.OfficeExceptionEntity
import com.twofold.app.data.local.OfficePatternEntity
import com.twofold.app.domain.model.DayException
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.WeeklyPattern
import com.twofold.app.domain.model.WorkMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Firestore field names for `officePatterns/{uid}`. Keep in sync with `firestore.rules`. */
internal object PatternFields {
    /** Index = [DayOfWeek.ordinal] (Monday first), and the field name of that day. */
    val DAYS = listOf("mon", "tue", "wed", "thu", "fri", "sat", "sun")
    const val UPDATED_AT = "updatedAt"
}

/** Firestore field names for `officeExceptions/{uid}_{date}`. */
internal object ExceptionFields {
    const val UID = "uid"
    const val DATE = "date"
    const val MODE = "mode"
    const val NOTE = "note"
    const val UPDATED_AT = "updatedAt"
}

/** Firestore field names for `holidays/{id}`. */
internal object HolidayFields {
    const val DATE = "date"
    const val NAME = "name"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

/** Firestore field names for `leaves/{id}`. */
internal object LeaveFields {
    const val UID = "uid"
    const val START_DATE = "startDate"
    const val END_DATE = "endDate"
    const val KIND = "kind"
    const val TYPE_NAME = "typeName"
    const val NOTE = "note"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

internal fun WorkMode.key(): String = name.lowercase()

internal fun workModeOf(key: String): WorkMode? = WorkMode.entries.firstOrNull { it.key() == key }

internal fun LeaveKind.key(): String = name.lowercase()

internal fun leaveKindOf(key: String): LeaveKind? = LeaveKind.entries.firstOrNull { it.key() == key }

/** The id of the one exception a person can have on a day. Matches the `exceptionId == uid_date` rule. */
internal fun exceptionId(uid: String, date: LocalDate): String = "${uid}_$date"

/** The seven day values of a pattern in Monday-first order. */
internal fun OfficePatternEntity.dayValues(): List<String> = listOf(mon, tue, wed, thu, fri, sat, sun)

internal fun patternEntity(
    uid: String,
    coupleId: String,
    modes: Map<DayOfWeek, WorkMode>,
    nowMs: Long,
    pending: Boolean,
): OfficePatternEntity {
    fun k(day: DayOfWeek) = (modes[day] ?: WorkMode.OFF).key()
    return OfficePatternEntity(
        uid = uid, coupleId = coupleId,
        mon = k(DayOfWeek.MONDAY), tue = k(DayOfWeek.TUESDAY), wed = k(DayOfWeek.WEDNESDAY),
        thu = k(DayOfWeek.THURSDAY), fri = k(DayOfWeek.FRIDAY), sat = k(DayOfWeek.SATURDAY),
        sun = k(DayOfWeek.SUNDAY),
        updatedAtMs = nowMs, pendingSync = pending,
    )
}

// ---- entity -> domain (null when stored data is unreadable; callers skip the row instead of crashing) ------------

internal fun OfficePatternEntity.toDomain(): WeeklyPattern? {
    val modes = HashMap<DayOfWeek, WorkMode>()
    dayValues().forEachIndexed { index, value ->
        modes[DayOfWeek.entries[index]] = workModeOf(value) ?: return null
    }
    return WeeklyPattern(uid, modes, Instant.ofEpochMilli(updatedAtMs), pendingSync)
}

internal fun OfficeExceptionEntity.toDomain(): DayException? = DayException(
    uid = uid,
    date = parseDate(date) ?: return null,
    mode = workModeOf(mode) ?: return null,
    note = note,
    updatedAt = Instant.ofEpochMilli(updatedAtMs),
    pendingSync = pendingSync,
)

internal fun HolidayEntity.toDomain(): Holiday? = Holiday(
    id = id,
    date = parseDate(date) ?: return null,
    name = name,
    createdBy = createdBy,
    updatedAt = Instant.ofEpochMilli(updatedAtMs),
    pendingSync = pendingSync,
)

internal fun LeaveEntity.toDomain(): Leave? = Leave(
    id = id,
    uid = uid,
    startDate = parseDate(startDate) ?: return null,
    endDate = parseDate(endDate) ?: return null,
    kind = leaveKindOf(kind) ?: return null,
    note = note,
    createdAt = Instant.ofEpochMilli(createdAtMs),
    updatedAt = Instant.ofEpochMilli(updatedAtMs),
    pendingSync = pendingSync,
    typeName = typeName,
)

// ---- field diffs (only these are sent on update, so edits to different fields merge) ------------------------------

internal fun patternChanges(old: OfficePatternEntity, new: OfficePatternEntity): Map<String, Any?> = buildMap {
    val before = old.dayValues()
    new.dayValues().forEachIndexed { i, value -> if (before[i] != value) put(PatternFields.DAYS[i], value) }
}

internal fun exceptionChanges(old: OfficeExceptionEntity, new: OfficeExceptionEntity): Map<String, Any?> = buildMap {
    if (old.mode != new.mode) put(ExceptionFields.MODE, new.mode)
    if (old.note != new.note) put(ExceptionFields.NOTE, new.note)
}

internal fun holidayChanges(old: HolidayEntity, new: HolidayEntity): Map<String, Any?> = buildMap {
    if (old.date != new.date) put(HolidayFields.DATE, new.date)
    if (old.name != new.name) put(HolidayFields.NAME, new.name)
}

internal fun leaveChanges(old: LeaveEntity, new: LeaveEntity): Map<String, Any?> = buildMap {
    if (old.startDate != new.startDate) put(LeaveFields.START_DATE, new.startDate)
    if (old.endDate != new.endDate) put(LeaveFields.END_DATE, new.endDate)
    if (old.kind != new.kind) put(LeaveFields.KIND, new.kind)
    if (old.typeName != new.typeName) put(LeaveFields.TYPE_NAME, new.typeName)
    if (old.note != new.note) put(LeaveFields.NOTE, new.note)
}

/** Adds the server-assigned update time (every collection here uses the field name `updatedAt`). */
internal fun Map<String, Any?>.withServerUpdateTime(): Map<String, Any?> =
    this + ("updatedAt" to FieldValue.serverTimestamp())

// ---- entity -> Firestore create ---------------------------------------------------------------------------------

internal fun OfficePatternEntity.toFirestoreCreate(): Map<String, Any?> = buildMap {
    dayValues().forEachIndexed { i, value -> put(PatternFields.DAYS[i], value) }
    put(PatternFields.UPDATED_AT, FieldValue.serverTimestamp())
}

internal fun OfficeExceptionEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    ExceptionFields.UID to uid,
    ExceptionFields.DATE to date,
    ExceptionFields.MODE to mode,
    ExceptionFields.NOTE to note,
    ExceptionFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

internal fun HolidayEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    HolidayFields.DATE to date,
    HolidayFields.NAME to name,
    HolidayFields.CREATED_BY to createdBy,
    HolidayFields.CREATED_AT to FieldValue.serverTimestamp(),
    HolidayFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

internal fun LeaveEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    LeaveFields.UID to uid,
    LeaveFields.START_DATE to startDate,
    LeaveFields.END_DATE to endDate,
    LeaveFields.KIND to kind,
    LeaveFields.TYPE_NAME to typeName,
    LeaveFields.NOTE to note,
    LeaveFields.CREATED_AT to FieldValue.serverTimestamp(),
    LeaveFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

// ---- Firestore -> entity (null when a required field is missing or malformed) --------------------------------------

private val estimate = ServerTimestampBehavior.ESTIMATE

private fun DocumentSnapshot.millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

/** The document id is the owner's uid. */
internal fun DocumentSnapshot.toPatternEntity(coupleId: String, pending: Boolean): OfficePatternEntity? {
    val values = PatternFields.DAYS.map { getString(it)?.takeIf { v -> workModeOf(v) != null } ?: return null }
    return OfficePatternEntity(
        uid = id, coupleId = coupleId,
        mon = values[0], tue = values[1], wed = values[2], thu = values[3], fri = values[4], sat = values[5],
        sun = values[6],
        updatedAtMs = millis(PatternFields.UPDATED_AT) ?: System.currentTimeMillis(),
        pendingSync = pending,
    )
}

internal fun DocumentSnapshot.toExceptionEntity(coupleId: String, pending: Boolean): OfficeExceptionEntity? {
    val uid = getString(ExceptionFields.UID)?.takeIf { it.isNotBlank() } ?: return null
    val date = getString(ExceptionFields.DATE)?.takeIf { parseDate(it) != null } ?: return null
    val mode = getString(ExceptionFields.MODE)?.takeIf { workModeOf(it) != null } ?: return null
    return OfficeExceptionEntity(
        id = id, coupleId = coupleId, uid = uid, date = date, mode = mode,
        note = getString(ExceptionFields.NOTE).orEmpty(),
        updatedAtMs = millis(ExceptionFields.UPDATED_AT) ?: System.currentTimeMillis(),
        pendingSync = pending,
    )
}

internal fun DocumentSnapshot.toHolidayEntity(coupleId: String, pending: Boolean): HolidayEntity? {
    val date = getString(HolidayFields.DATE)?.takeIf { parseDate(it) != null } ?: return null
    val name = getString(HolidayFields.NAME)?.takeIf { it.isNotBlank() } ?: return null
    val now = System.currentTimeMillis()
    return HolidayEntity(
        id = id, coupleId = coupleId, date = date, name = name,
        createdBy = getString(HolidayFields.CREATED_BY).orEmpty(),
        createdAtMs = millis(HolidayFields.CREATED_AT) ?: now,
        updatedAtMs = millis(HolidayFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

internal fun DocumentSnapshot.toLeaveEntity(coupleId: String, pending: Boolean): LeaveEntity? {
    val uid = getString(LeaveFields.UID)?.takeIf { it.isNotBlank() } ?: return null
    val start = getString(LeaveFields.START_DATE)?.takeIf { parseDate(it) != null } ?: return null
    val end = getString(LeaveFields.END_DATE)?.takeIf { parseDate(it) != null } ?: return null
    val kind = getString(LeaveFields.KIND)?.takeIf { leaveKindOf(it) != null } ?: return null
    val now = System.currentTimeMillis()
    return LeaveEntity(
        id = id, coupleId = coupleId, uid = uid, startDate = start, endDate = end, kind = kind,
        // Leave saved before custom names existed has no typeName.
        typeName = getString(LeaveFields.TYPE_NAME).orEmpty(),
        note = getString(LeaveFields.NOTE).orEmpty(),
        createdAtMs = millis(LeaveFields.CREATED_AT) ?: now,
        updatedAtMs = millis(LeaveFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

private fun parseDate(text: String): LocalDate? = try {
    LocalDate.parse(text)
} catch (e: DateTimeParseException) {
    null
}
