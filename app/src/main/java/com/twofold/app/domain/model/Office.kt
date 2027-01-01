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
 * The kind of leave. [ANNUAL], [CASUAL], [SICK], [BEREAVEMENT] and [EARNED] are the kinds a person can apply for and keep a
 * yearly balance of (see [LeaveAllowance]). [OTHER] is the old custom kind, kept only so leave saved before the five fixed
 * kinds existed still shows: it has a name of the person's own in [Leave.typeName] and no balance, and it can no longer be
 * chosen for new leave. The stored key is the lower-case name; never rename a constant.
 */
enum class LeaveKind { ANNUAL, SICK, CASUAL, OTHER, BEREAVEMENT, EARNED }

/**
 * Which part of the day a leave covers. A half day ([FIRST_HALF] or [SECOND_HALF]) is always exactly one day and counts as
 * half a day of leave; a leave that is [FULL] can run over several days. The stored key never changes.
 */
enum class LeavePart(val key: String, val units: Int) {
    FULL("full", LeaveAmount.UNITS_PER_DAY),
    FIRST_HALF("first", LeaveAmount.UNITS_PER_DAY / 2),
    SECOND_HALF("second", LeaveAmount.UNITS_PER_DAY / 2);

    companion object {
        fun fromKey(key: String): LeavePart? = entries.firstOrNull { it.key == key }
    }
}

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
    /** A half day is one day ([startDate] == [endDate]) that counts as half a day of leave. Older leave is [LeavePart.FULL]. */
    val part: LeavePart = LeavePart.FULL,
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
    /**
     * Set when half of this (working) day is leave: the day is still an office or home day, so it is not "free", but the
     * screens say which half is leave. [leaveKind] then holds the kind of that half-day leave.
     */
    val halfLeave: LeavePart? = null,
) {
    /** True when this person is not working that day: weekend/day off, leave or a holiday. Working from home is working. */
    val isFree: Boolean get() = kind == DayKind.OFF || kind == DayKind.LEAVE || kind == DayKind.HOLIDAY
}

// ---- validation -----------------------------------------------------------------------------------------------

enum class HolidayValidationError { NameEmpty, NameTooLong }

enum class LeaveValidationError { EndBeforeStart, TooLong, NoteTooLong, TypeNameTooLong, HalfDayNeedsOneDay }

enum class AllowanceValidationError { NegativeOrTooBig, WrongMonthCount, UnknownKind }

enum class PeriodValidationError { BadRepeat, IncompleteWeek, BadAnchor }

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

    fun validateLeave(
        start: LocalDate,
        end: LocalDate,
        note: String,
        typeName: String = "",
        part: LeavePart = LeavePart.FULL,
    ): LeaveValidationError? = when {
        end.isBefore(start) -> LeaveValidationError.EndBeforeStart
        part != LeavePart.FULL && start != end -> LeaveValidationError.HalfDayNeedsOneDay
        java.time.temporal.ChronoUnit.DAYS.between(start, end) + 1 > MAX_LEAVE_DAYS -> LeaveValidationError.TooLong
        note.trim().length > MAX_NOTE -> LeaveValidationError.NoteTooLong
        typeName.trim().length > MAX_LEAVE_TYPE_NAME -> LeaveValidationError.TypeNameTooLong
        else -> null
    }

    /** The name to store: the trimmed custom name for [LeaveKind.OTHER], and nothing for the built-in kinds. */
    fun leaveTypeName(kind: LeaveKind, typeName: String): String = if (kind == LeaveKind.OTHER) typeName.trim() else ""

    fun validateException(note: String): ExceptionValidationError? =
        if (note.trim().length > MAX_NOTE) ExceptionValidationError.NoteTooLong else null

    /** A quarter schedule repeats over 1 to [PatternPeriod.MAX_WEEKS] weeks, each week fills all seven days, and the start falls in one of them. */
    fun validatePeriod(edit: PatternPeriodEdit): PeriodValidationError? = when {
        edit.weeks.size !in 1..PatternPeriod.MAX_WEEKS -> PeriodValidationError.BadRepeat
        edit.weeks.any { week -> DayOfWeek.entries.any { it !in week.keys } } -> PeriodValidationError.IncompleteWeek
        edit.anchorWeek !in edit.weeks.indices -> PeriodValidationError.BadAnchor
        else -> null
    }

    /** A yearly allowance: every amount 0 to [LeaveAmount.MAX_UNITS], twelve Earned months, and only the five balance kinds. */
    fun validateAllowance(edit: LeaveAllowanceEdit): AllowanceValidationError? = when {
        edit.earnedByMonth.size != 12 -> AllowanceValidationError.WrongMonthCount
        edit.enabled.any { it !in LeaveAllowance.BALANCE_KINDS } || edit.allowed.keys.any { it !in LeaveAllowance.BALANCE_KINDS } ->
            AllowanceValidationError.UnknownKind
        (edit.allowed.values + edit.earnedByMonth).any { it < 0 || it > LeaveAmount.MAX_UNITS } ->
            AllowanceValidationError.NegativeOrTooBig
        else -> null
    }
}

/** The user-editable part of a leave block. */
data class LeaveEdit(
    val startDate: LocalDate,
    val endDate: LocalDate,
    val kind: LeaveKind,
    val note: String = "",
    /** The person's own name for the leave; only used when [kind] is [LeaveKind.OTHER]. */
    val typeName: String = "",
    /** [LeavePart.FIRST_HALF] or [LeavePart.SECOND_HALF] makes this a half day (one day, counting 0.5). */
    val part: LeavePart = LeavePart.FULL,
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
    class InvalidAllowance(val error: AllowanceValidationError) : OfficeException("Invalid allowance: $error")
    class InvalidPeriod(val error: PeriodValidationError) : OfficeException("Invalid schedule: $error")

    /** Another of the person's quarter schedules already starts on that date. */
    class ScheduleStartTaken : OfficeException("A schedule already starts on that date")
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
     * 3. leave (a full day; a half day is added on top of the day's own status, see below),
     * 4. their weekly pattern,
     * 5. nothing known ([DayKind.UNSET]) when they have no pattern.
     * A half-day leave never turns a working day into a day off: the day stays an office or home day and only carries
     * [DayStatus.halfLeave], so it is not counted as "free" for the two of you.
     * [leaves] and [exceptions] must already be filtered to this person.
     */
    fun statusOn(
        date: LocalDate,
        pattern: WeeklyPattern?,
        exceptions: Collection<DayException>,
        holidays: Collection<Holiday>,
        leaves: Collection<Leave>,
    ): DayStatus = statusOnBy(date, { d -> pattern?.modeOn(d.dayOfWeek) }, exceptions, holidays, leaves)

    /**
     * Same as [statusOn], for any way of knowing the person's usual mode on a date ([modeOn] returns null for a date where
     * nothing is known, which then shows as "not set").
     */
    fun statusOnBy(
        date: LocalDate,
        modeOn: (LocalDate) -> WorkMode?,
        exceptions: Collection<DayException>,
        holidays: Collection<Holiday>,
        leaves: Collection<Leave>,
    ): DayStatus {
        val base = baseStatus(date, modeOn, exceptions, holidays, leaves)
        if (base.kind != DayKind.OFFICE && base.kind != DayKind.HOME) return base
        val half = leaves.firstOrNull { it.part != LeavePart.FULL && it.startDate == date } ?: return base
        return base.copy(leaveKind = half.kind, leaveName = half.typeName, halfLeave = half.part)
    }

    private fun baseStatus(
        date: LocalDate,
        modeOn: (LocalDate) -> WorkMode?,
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
        leaves.firstOrNull { it.part == LeavePart.FULL && !date.isBefore(it.startDate) && !date.isAfter(it.endDate) }?.let {
            return DayStatus(date, DayKind.LEAVE, DaySource.LEAVE, it.note, it.kind, it.typeName)
        }
        modeOn(date)?.let { return DayStatus(date, it.toKind(), DaySource.PATTERN) }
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
     * How much leave [leaves] use inside [year], in hundredths of a day (see [LeaveAmount]), per [LeaveKind]: only days that
     * were actually working days count (a weekend, the person's own day off or one of their holidays inside a leave block does
     * not use up leave), and a half day counts as half. [pattern] null means "not known": every day then counts.
     */
    fun leaveUsed(
        year: Int,
        pattern: WeeklyPattern?,
        holidays: Collection<Holiday>,
        leaves: Collection<Leave>,
    ): Map<LeaveKind, Int> = leaveUsedBy(year, { d -> pattern?.modeOn(d.dayOfWeek) }, holidays, leaves)

    /** Same as [leaveUsed], for any way of knowing the person's usual mode on a date ([modeOn] null = not known, so it counts). */
    fun leaveUsedBy(
        year: Int,
        modeOn: (LocalDate) -> WorkMode?,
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
                if (modeOn(d) == WorkMode.OFF) continue
                result[leave.kind] = (result[leave.kind] ?: 0) + leave.part.units
            }
        }
        return result
    }

    /**
     * True when [other] leave (same person) overlaps a leave from [candidateStart] to [candidateEnd]; used to refuse
     * double-booking leave. Two half days on the same day do not clash when they are different halves.
     */
    fun overlaps(
        candidateStart: LocalDate,
        candidateEnd: LocalDate,
        other: Leave,
        candidatePart: LeavePart = LeavePart.FULL,
    ): Boolean {
        if (candidateStart.isAfter(other.endDate) || candidateEnd.isBefore(other.startDate)) return false
        if (candidatePart != LeavePart.FULL && other.part != LeavePart.FULL && candidatePart != other.part) return false
        return true
    }
}
