package com.twofold.app.data.office

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.data.local.HolidayEntity
import com.twofold.app.data.local.LeaveAllowanceEntity
import com.twofold.app.data.local.LeaveEntity
import com.twofold.app.data.local.OfficeExceptionEntity
import com.twofold.app.data.local.OfficePatternEntity
import com.twofold.app.data.local.OfficeScheduleEntity
import com.twofold.app.domain.model.DayException
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveAllowance
import com.twofold.app.domain.model.LeaveAllowanceEdit
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.LeavePart
import com.twofold.app.domain.model.PatternPeriod
import com.twofold.app.domain.model.PatternPeriodEdit
import com.twofold.app.domain.model.WeekLetters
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
    const val PART = "part"
    const val NOTE = "note"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

/** Firestore field names for `officeSchedules/{uid}_{startDate}`. Keep in sync with `firestore.rules`. */
internal object ScheduleFields {
    const val UID = "uid"
    const val START_DATE = "startDate"
    const val REPEAT = "repeat"
    const val ANCHOR = "anchor"

    /** The four weeks of the repeat (`w1` to `w4`), each seven letters, Monday first. Weeks past `repeat` are ignored. */
    val WEEKS = listOf("w1", "w2", "w3", "w4")
    const val UPDATED_AT = "updatedAt"
}

/** Firestore field names for `leaveAllowances/{uid}_{year}`. Keep in sync with `firestore.rules`. */
internal object AllowanceFields {
    const val UID = "uid"
    const val YEAR = "year"
    const val ON_ANNUAL = "onAnnual"
    const val ON_CASUAL = "onCasual"
    const val ON_SICK = "onSick"
    const val ON_BEREAVEMENT = "onBereavement"
    const val ON_EARNED = "onEarned"
    const val ANNUAL = "annual"
    const val CASUAL = "casual"
    const val SICK = "sick"
    const val BEREAVEMENT = "bereavement"
    const val UPDATED_AT = "updatedAt"

    /** `earned01` (January) to `earned12` (December). */
    val EARNED_MONTHS = (1..12).map { "earned" + it.toString().padStart(2, '0') }
}

internal fun WorkMode.key(): String = name.lowercase()

internal fun workModeOf(key: String): WorkMode? = WorkMode.entries.firstOrNull { it.key() == key }

internal fun LeaveKind.key(): String = name.lowercase()

internal fun leaveKindOf(key: String): LeaveKind? = LeaveKind.entries.firstOrNull { it.key() == key }

/** The stored value of a leave's part (`full`, `first` or `second`), tolerant of missing or unknown values. */
internal fun leavePartOf(key: String?): LeavePart = key?.let { LeavePart.fromKey(it) } ?: LeavePart.FULL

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
    part = leavePartOf(part),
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
    if (old.part != new.part) put(LeaveFields.PART, new.part)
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
    LeaveFields.PART to part,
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
        // Leave saved before half days existed has no part: it is a full-day leave.
        part = leavePartOf(getString(LeaveFields.PART)).key,
        note = getString(LeaveFields.NOTE).orEmpty(),
        createdAtMs = millis(LeaveFields.CREATED_AT) ?: now,
        updatedAtMs = millis(LeaveFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

// ---- quarter schedules (a usual week that starts on a date and can alternate over several weeks) ----------------------

/** A week as seven letters (see [WeekLetters]); weeks past the repeat are stored as [WeekLetters.OFF_WEEK]. */
internal fun encodeWeek(modes: Map<DayOfWeek, WorkMode>): String = WeekLetters.encode(modes)

internal fun decodeWeek(text: String): Map<DayOfWeek, WorkMode>? = WeekLetters.decode(text)

internal fun OfficeScheduleEntity.weekTexts(): List<String> = listOf(w1, w2, w3, w4)

internal fun scheduleEntity(
    uid: String,
    coupleId: String,
    edit: PatternPeriodEdit,
    nowMs: Long,
    pending: Boolean,
): OfficeScheduleEntity {
    fun week(i: Int) = edit.weeks.getOrNull(i)?.let(::encodeWeek) ?: WeekLetters.OFF_WEEK
    return OfficeScheduleEntity(
        id = PatternPeriod.id(uid, edit.startDate), coupleId = coupleId, uid = uid, startDate = edit.startDate.toString(),
        repeatWeeks = edit.weeks.size, anchorWeek = edit.anchorWeek,
        w1 = week(0), w2 = week(1), w3 = week(2), w4 = week(3), updatedAtMs = nowMs, pendingSync = pending,
    )
}

/** Null when the stored data is unreadable, so one bad schedule is skipped instead of crashing the screen. */
internal fun OfficeScheduleEntity.toDomain(): PatternPeriod? {
    if (repeatWeeks !in 1..PatternPeriod.MAX_WEEKS || anchorWeek !in 0 until repeatWeeks) return null
    val weeks = weekTexts().take(repeatWeeks).map { decodeWeek(it) ?: return null }
    return PatternPeriod(
        uid = uid,
        startDate = parseDate(startDate) ?: return null,
        weeks = weeks,
        anchorWeek = anchorWeek,
        updatedAt = Instant.ofEpochMilli(updatedAtMs),
        pendingSync = pendingSync,
    )
}

internal fun scheduleChanges(old: OfficeScheduleEntity, new: OfficeScheduleEntity): Map<String, Any?> = buildMap {
    if (old.repeatWeeks != new.repeatWeeks) put(ScheduleFields.REPEAT, new.repeatWeeks)
    if (old.anchorWeek != new.anchorWeek) put(ScheduleFields.ANCHOR, new.anchorWeek)
    val before = old.weekTexts()
    new.weekTexts().forEachIndexed { i, value -> if (before[i] != value) put(ScheduleFields.WEEKS[i], value) }
}

internal fun OfficeScheduleEntity.toFirestoreCreate(): Map<String, Any?> = buildMap {
    put(ScheduleFields.UID, uid)
    put(ScheduleFields.START_DATE, startDate)
    put(ScheduleFields.REPEAT, repeatWeeks)
    put(ScheduleFields.ANCHOR, anchorWeek)
    weekTexts().forEachIndexed { i, value -> put(ScheduleFields.WEEKS[i], value) }
    put(ScheduleFields.UPDATED_AT, FieldValue.serverTimestamp())
}

internal fun DocumentSnapshot.toScheduleEntity(coupleId: String, pending: Boolean): OfficeScheduleEntity? {
    val uid = getString(ScheduleFields.UID)?.takeIf { it.isNotBlank() } ?: return null
    val start = getString(ScheduleFields.START_DATE)?.takeIf { parseDate(it) != null } ?: return null
    val repeat = getLong(ScheduleFields.REPEAT)?.toInt()?.takeIf { it in 1..PatternPeriod.MAX_WEEKS } ?: return null
    val anchor = getLong(ScheduleFields.ANCHOR)?.toInt()?.takeIf { it in 0 until repeat } ?: return null
    val weeks = ScheduleFields.WEEKS.map { getString(it)?.takeIf { text -> decodeWeek(text) != null } ?: return null }
    return OfficeScheduleEntity(
        id = id, coupleId = coupleId, uid = uid, startDate = start, repeatWeeks = repeat, anchorWeek = anchor,
        w1 = weeks[0], w2 = weeks[1], w3 = weeks[2], w4 = weeks[3],
        updatedAtMs = millis(ScheduleFields.UPDATED_AT) ?: System.currentTimeMillis(),
        pendingSync = pending,
    )
}

// ---- leave allowance (one document per person per year) -----------------------------------------------------------

/** The twelve Earned months as stored in Room: comma-separated amounts, January first. */
internal fun earnedText(months: List<Int>): String = months.joinToString(",")

/** Reads [earnedText]; anything unreadable or the wrong length becomes twelve zeros rather than a crash. */
internal fun earnedMonthsOf(text: String): List<Int> {
    val parts = text.split(',').map { it.trim().toIntOrNull() }
    return if (parts.size == 12 && parts.none { it == null }) parts.map { it!! } else List(12) { 0 }
}

internal fun LeaveAllowanceEntity.toDomain(): LeaveAllowance {
    val enabled = buildSet {
        if (onAnnual) add(LeaveKind.ANNUAL)
        if (onCasual) add(LeaveKind.CASUAL)
        if (onSick) add(LeaveKind.SICK)
        if (onBereavement) add(LeaveKind.BEREAVEMENT)
        if (onEarned) add(LeaveKind.EARNED)
    }
    return LeaveAllowance(
        uid = uid,
        year = year,
        enabled = enabled,
        allowed = mapOf(
            LeaveKind.ANNUAL to annual, LeaveKind.CASUAL to casual, LeaveKind.SICK to sick, LeaveKind.BEREAVEMENT to bereavement,
        ),
        earnedByMonth = earnedMonthsOf(earned),
        updatedAt = Instant.ofEpochMilli(updatedAtMs),
        pendingSync = pendingSync,
    )
}

internal fun allowanceEntity(
    uid: String,
    coupleId: String,
    year: Int,
    edit: LeaveAllowanceEdit,
    nowMs: Long,
    pending: Boolean,
) = LeaveAllowanceEntity(
    id = LeaveAllowance.id(uid, year), coupleId = coupleId, uid = uid, year = year,
    onAnnual = LeaveKind.ANNUAL in edit.enabled, onCasual = LeaveKind.CASUAL in edit.enabled, onSick = LeaveKind.SICK in edit.enabled,
    onBereavement = LeaveKind.BEREAVEMENT in edit.enabled, onEarned = LeaveKind.EARNED in edit.enabled,
    annual = edit.allowed[LeaveKind.ANNUAL] ?: 0, casual = edit.allowed[LeaveKind.CASUAL] ?: 0,
    sick = edit.allowed[LeaveKind.SICK] ?: 0, bereavement = edit.allowed[LeaveKind.BEREAVEMENT] ?: 0,
    earned = earnedText(edit.earnedByMonth), updatedAtMs = nowMs, pendingSync = pending,
)

internal fun allowanceChanges(old: LeaveAllowanceEntity, new: LeaveAllowanceEntity): Map<String, Any?> = buildMap {
    if (old.onAnnual != new.onAnnual) put(AllowanceFields.ON_ANNUAL, new.onAnnual)
    if (old.onCasual != new.onCasual) put(AllowanceFields.ON_CASUAL, new.onCasual)
    if (old.onSick != new.onSick) put(AllowanceFields.ON_SICK, new.onSick)
    if (old.onBereavement != new.onBereavement) put(AllowanceFields.ON_BEREAVEMENT, new.onBereavement)
    if (old.onEarned != new.onEarned) put(AllowanceFields.ON_EARNED, new.onEarned)
    if (old.annual != new.annual) put(AllowanceFields.ANNUAL, new.annual)
    if (old.casual != new.casual) put(AllowanceFields.CASUAL, new.casual)
    if (old.sick != new.sick) put(AllowanceFields.SICK, new.sick)
    if (old.bereavement != new.bereavement) put(AllowanceFields.BEREAVEMENT, new.bereavement)
    val before = earnedMonthsOf(old.earned)
    earnedMonthsOf(new.earned).forEachIndexed { i, value -> if (before[i] != value) put(AllowanceFields.EARNED_MONTHS[i], value) }
}

internal fun LeaveAllowanceEntity.toFirestoreCreate(): Map<String, Any?> = buildMap {
    put(AllowanceFields.UID, uid)
    put(AllowanceFields.YEAR, year)
    put(AllowanceFields.ON_ANNUAL, onAnnual)
    put(AllowanceFields.ON_CASUAL, onCasual)
    put(AllowanceFields.ON_SICK, onSick)
    put(AllowanceFields.ON_BEREAVEMENT, onBereavement)
    put(AllowanceFields.ON_EARNED, onEarned)
    put(AllowanceFields.ANNUAL, annual)
    put(AllowanceFields.CASUAL, casual)
    put(AllowanceFields.SICK, sick)
    put(AllowanceFields.BEREAVEMENT, bereavement)
    earnedMonthsOf(earned).forEachIndexed { i, value -> put(AllowanceFields.EARNED_MONTHS[i], value) }
    put(AllowanceFields.UPDATED_AT, FieldValue.serverTimestamp())
}

internal fun DocumentSnapshot.toLeaveAllowanceEntity(coupleId: String, pending: Boolean): LeaveAllowanceEntity? {
    val uid = getString(AllowanceFields.UID)?.takeIf { it.isNotBlank() } ?: return null
    val year = getLong(AllowanceFields.YEAR)?.toInt() ?: return null
    fun flag(field: String) = getBoolean(field) ?: false
    fun units(field: String) = getLong(field)?.toInt() ?: 0
    return LeaveAllowanceEntity(
        id = id, coupleId = coupleId, uid = uid, year = year,
        onAnnual = flag(AllowanceFields.ON_ANNUAL), onCasual = flag(AllowanceFields.ON_CASUAL), onSick = flag(AllowanceFields.ON_SICK),
        onBereavement = flag(AllowanceFields.ON_BEREAVEMENT), onEarned = flag(AllowanceFields.ON_EARNED),
        annual = units(AllowanceFields.ANNUAL), casual = units(AllowanceFields.CASUAL), sick = units(AllowanceFields.SICK),
        bereavement = units(AllowanceFields.BEREAVEMENT),
        earned = earnedText(AllowanceFields.EARNED_MONTHS.map { units(it) }),
        updatedAtMs = millis(AllowanceFields.UPDATED_AT) ?: System.currentTimeMillis(),
        pendingSync = pending,
    )
}

private fun parseDate(text: String): LocalDate? = try {
    LocalDate.parse(text)
} catch (e: DateTimeParseException) {
    null
}
