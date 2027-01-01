package com.twofold.app.domain.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** Where a person works on a normal day. OFF means not working at all (weekend, regular day off). */
enum class WorkMode { OFFICE, HOME, OFF }

/**
 * One person's usual week. Every weekday has a mode, so a pattern is never half-filled. A person who has not saved a
 * pattern yet has none (null in the logic below) and their days show as [DayKind.UNSET] rather than made-up data.
 */
data class WeeklyPattern(
    val uid: String,
    val modes: Map<DayOfWeek, WorkMode>,
    val updatedAt: Instant,
    val pendingSync: Boolean,
) {
    fun modeOn(day: DayOfWeek): WorkMode = modes[day] ?: WorkMode.OFF
}

/** A one-off change to a single day that beats the weekly pattern ("office on a Wednesday I usually work from home"). */
data class DayException(
    val uid: String,
    val date: LocalDate,
    val mode: WorkMode,
    val note: String,
    val updatedAt: Instant,
    val pendingSync: Boolean,
)

/**
 * A public or company holiday. It belongs to the person who added it ([createdBy]): the two of you work at different
 * offices, so your holidays are not your partner's. The partner can see it but not change it.
 */
data class Holiday(
    val id: String,
    val date: LocalDate,
    val name: String,
    val createdBy: String,
    val updatedAt: Instant,
    val pendingSync: Boolean,
)

/**
 * The kind of leave. [OTHER] is the custom kind: the person gives it a name of their own ("Maternity", "Study leave"),
 * kept in [Leave.typeName]. The stored key is the lower-case name; never rename a constant.
 */
enum class LeaveKind { ANNUAL, SICK, CASUAL, OTHER }

/** A block of leave for one person, from [startDate] to [endDate] inclusive. */
data class Leave(
    val id: String,
    val uid: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val kind: LeaveKind,
    val note: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    val pendingSync: Boolean,
    /** The person's own name for the leave when [kind] is [LeaveKind.OTHER]; empty otherwise (and for older leave). */
    val typeName: String = "",
)

/** What a person is doing on a given day, after combining everything we know. */
enum class DayKind { OFFICE, HOME, OFF, LEAVE, HOLIDAY, UNSET }

/** Where the answer for a day came from, so the screen can explain it ("Holiday: Diwali"). */
enum class DaySource { EXCEPTION, HOLIDAY, LEAVE, PATTERN, NONE }

data class DayStatus(
    val date: LocalDate,
    val kind: DayKind,
    val source: DaySource,
    /** Holiday name, leave note or exception note when there is one; otherwise empty. */
    val label: String = "",
    val leaveKind: LeaveKind? = null,
    /** The custom name of the leave when [leaveKind] is [LeaveKind.OTHER] and it has one. */
    val leaveName: String = "",
) {
    /** True when this person is not working that day: weekend/day off, leave or a holiday. Working from home is working. */
    val isFree: Boolean get() = kind == DayKind.OFF || kind == DayKind.LEAVE || kind == DayKind.HOLIDAY
}

// ---- validation -----------------------------------------------------------------------------------------------

enum class HolidayValidationError { NameEmpty, NameTooLong }

enum class LeaveValidationError { EndBeforeStart, TooLong, NoteTooLong, TypeNameTooLong }

enum class ExceptionValidationError { NoteTooLong }

object OfficeValidation {
    const val MAX_HOLIDAY_NAME = 60
    const val MAX_NOTE = 200
    const val MAX_LEAVE_TYPE_NAME = 30

    /** Longest single block of leave, in days. App-only limit (the rules cannot cheaply compare two dates). */
    const val MAX_LEAVE_DAYS = 366

    fun validateHoliday(name: String): HolidayValidationError? = when {
        name.trim().isEmpty() -> HolidayValidationError.NameEmpty
        name.trim().length > MAX_HOLIDAY_NAME -> HolidayValidationError.NameTooLong
        else -> null
    }

    fun validateLeave(start: LocalDate, end: LocalDate, note: String, typeName: String = ""): LeaveValidationError? = when {
        end.isBefore(start) -> LeaveValidationError.EndBeforeStart
        java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1 > MAX_LEAVE_DAYS -> LeaveValidationError.TooLong
        note.trim().length > MAX_NOTE -> LeaveValidationError.NoteTooLong
        typeName.trim().length > MAX_LEAVE_TYPE_NAME -> LeaveValidationError.TypeNameTooLong
        else -> null
    }

    /** The name to store: the trimmed custom name for [LeaveKind.OTHER], and nothing for the built-in kinds. */
    fun leaveTypeName(kind: LeaveKind, typeName: String): String = if (kind == LeaveKind.OTHER) typeName.trim() else ""

    fun validateException(note: String): ExceptionValidationError? =
        if (note.trim().length > MAX_NOTE) ExceptionValidationError.NoteTooLong else null
}

/** The user-editable part of a leave block. */
data class LeaveEdit(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val kind: LeaveKind,
    val note: String = "",
    /** The person's own name for the leave; only used when [kind] is [LeaveKind.OTHER]. */
    val typeName: String = "",
)

sealed class OfficeException(message: String) : Exception(message) {
    class NoActiveSpace : OfficeException("No active couple space")
    class NotFound : OfficeException("Not found")

    /** Leave and exceptions belong to one person; the other partner can see them but not change them. */
    class NotYours : OfficeException("This belongs to your partner")

    /** The new leave block overlaps another one of the same person. */
    class LeaveOverlaps : OfficeException("Overlaps existing leave")

    class InvalidHoliday(val error: HolidayValidationError) : OfficeException("Invalid holiday: $error")
    class InvalidLeave(val error: LeaveValidationError) : OfficeException("Invalid leave: $error")
    class InvalidException(val error: ExceptionValidationError) : OfficeException("Invalid exception: $error")
}

// ---- logic ----------------------------------------------------------------------------------------------------

/** A run of consecutive days that both partners are free. */
data class FreeStretch(val start: LocalDate, val end: LocalDate) {
    val days: Int get() = java.time.temporal.ChronoUnit.DAYS.between(start, end).toInt() + 1
}

object OfficeLogic {
    fun defaultPattern(uid: String): WeeklyPattern = WeeklyPattern(
        uid = uid,
        modes = DayOfWeek.entries.associateWith { if (it == DayOfWeek.SATURDAY || it == DayOfWeek.SUNDAY) WorkMode.OFF else WorkMode.OFFICE },
        updatedAt = Instant.EPOCH,
        pendingSync = false,
    )

    private fun WorkMode.toKind() = when (this) {
        WorkMode.OFFICE -> DayKind.OFFICE
        WorkMode.HOME -> DayKind.HOME
        WorkMode.OFF -> DayKind.OFF
    }

    /**
     * What one person is doing on [date]. Order of precedence, strongest first:
     * 1. a one-off exception the person set for that exact day (they said so explicitly),
     * 2. a holiday (not counted as leave, so leave balances are not eaten by public holidays),
     * 3. leave,
     * 4. their weekly pattern,
     * 5. nothing known ([DayKind.UNSET]) when they have no pattern.
     * [leaves] and [exceptions] must already be filtered to this person.
     */
    fun statusOn(
        date: LocalDate,
        pattern: WeeklyPattern?,
        exceptions: Collection<DayException>,
        holidays: Collection<Holiday>,
        leaves: Collection<Leave>,
    ): DayStatus {
        exceptions.firstOrNull { it.date == date }?.let {
            return DayStatus(date, it.mode.toKind(), DaySource.EXCEPTION, it.note)
        }
        holidays.firstOrNull { it.date == date }?.let {
            return DayStatus(date, DayKind.HOLIDAY, DaySource.HOLIDAY, it.name)
        }
        leaves.firstOrNull { !date.isBefore(it.startDate) && !date.isAfter(it.endDate) }?.let {
            return DayStatus(date, DayKind.LEAVE, DaySource.LEAVE, it.note, it.kind, it.typeName)
        }
        if (pattern != null) {
            return DayStatus(date, pattern.modeOn(date.dayOfWeek).toKind(), DaySource.PATTERN)
        }
        return DayStatus(date, DayKind.UNSET, DaySource.NONE)
    }

    fun datesBetween(from: LocalDate, toInclusive: LocalDate): List<LocalDate> {
        if (toInclusive.isBefore(from)) return emptyList()
        val count = java.time.temporal.ChronoUnit.DAYS.between(from, toInclusive).toInt() + 1
        return List(count) { from.plusDays(it.toLong()) }
    }

    /**
     * Days in [from]..[toInclusive] when both partners are free at once. A day where either person's status is not
     * known ([DayKind.UNSET]) is never reported as free: better to miss a day than to promise one that is not real.
     */
    fun sharedFreeDays(
        from: LocalDate,
        toInclusive: LocalDate,
        mine: (LocalDate) -> DayStatus,
        partners: (LocalDate) -> DayStatus,
    ): List<LocalDate> = datesBetween(from, toInclusive).filter { mine(it).isFree && partners(it).isFree }

    /** Groups sorted, distinct [dates] into runs of consecutive days. */
    fun stretches(dates: List<LocalDate>): List<FreeStretch> {
        val sorted = dates.distinct().sorted()
        if (sorted.isEmpty()) return emptyList()
        val result = ArrayList<FreeStretch>()
        var start = sorted.first()
        var prev = start
        for (d in sorted.drop(1)) {
            if (d == prev.plusDays(1)) {
                prev = d
            } else {
                result += FreeStretch(start, prev)
                start = d
                prev = d
            }
        }
        result += FreeStretch(start, prev)
        return result
    }

    /**
     * How many leave days [leaves] use inside [year]: only days that were actually working days (a weekend or a
     * holiday inside a leave block does not use up leave), counted per [LeaveKind].
     */
    fun leaveDaysUsed(
        year: Int,
        pattern: WeeklyPattern?,
        holidays: Collection<Holiday>,
        leaves: Collection<Leave>,
    ): Map<LeaveKind, Int> {
        val holidayDates = holidays.mapTo(HashSet()) { it.date }
        val yearStart = LocalDate.of(year, 1, 1)
        val yearEnd = LocalDate.of(year, 12, 31)
        val result = LeaveKind.entries.associateWith { 0 }.toMutableMap()
        for (leave in leaves) {
            val from = maxOf(leave.startDate, yearStart)
            val to = minOf(leave.endDate, yearEnd)
            for (d in datesBetween(from, to)) {
                if (d in holidayDates) continue
                if (pattern != null && pattern.modeOn(d.dayOfWeek) == WorkMode.OFF) continue
                result[leave.kind] = (result[leave.kind] ?: 0) + 1
            }
        }
        return result
    }

    /** True when [other] leave (same person) overlaps [candidate]; used to warn before double-booking leave. */
    fun overlaps(candidateStart: LocalDate, candidateEnd: LocalDate, other: Leave): Boolean =
        !candidateStart.isAfter(other.endDate) && !candidateEnd.isBefore(other.startDate)
}
