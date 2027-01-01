package com.twofold.app.domain.model

import java.time.LocalDate

/**
 * Everything known about the couple's office schedules at one moment, with the questions the screens ask. Built from
 * the repository's live data; immutable. [meUid] and [partnerUid] may be null while the space or the member names are
 * still loading, in which case that person's days are simply "not set".
 */
class OfficeBoard(
    val meUid: String?,
    val partnerUid: String?,
    val meName: String?,
    val partnerName: String?,
    private val patterns: Map<String, WeeklyPattern>,
    exceptions: List<DayException>,
    val holidays: List<Holiday>,
    val leaves: List<Leave>,
    /** Both people's yearly leave allowances (one per person per year). */
    val allowances: List<LeaveAllowance> = emptyList(),
    /** Both people's quarter schedules (a usual week that starts on a date and can alternate over several weeks). */
    val periods: List<PatternPeriod> = emptyList(),
) {
    private val exceptionsByUid = exceptions.groupBy { it.uid }
    private val leavesByUid = leaves.groupBy { it.uid }

    /** A holiday belongs to the person who added it (`createdBy`): the two of you work at different offices. */
    private val holidaysByUid = holidays.groupBy { it.createdBy }

    /** The holidays [uid] added, i.e. that person's own holidays. */
    fun holidaysOf(uid: String?): List<Holiday> = holidaysByUid[uid].orEmpty()

    private val periodsByUid = periods.groupBy { it.uid }

    /** Each person's whole usual-week picture (their plain week plus their quarter schedules), built once. */
    private val schedules: Map<String, PatternSchedule> =
        (patterns.keys + periodsByUid.keys).associateWith { PatternSchedule(patterns[it], periodsByUid[it].orEmpty()) }

    /** The plain usual week [uid] saved (used before their first quarter schedule, or when they have none). */
    fun patternOf(uid: String?): WeeklyPattern? = uid?.let { patterns[it] }

    /** [uid]'s quarter schedules, earliest first. */
    fun periodsOf(uid: String?): List<PatternPeriod> = schedules[uid]?.periods.orEmpty()

    /** What [uid] usually does on each date: their quarter schedules and plain week together; null when they set nothing. */
    fun scheduleOf(uid: String?): PatternSchedule? = schedules[uid]

    /** True when [uid] has set any usual week at all (a plain one or a quarter schedule). */
    fun hasPattern(uid: String?): Boolean = scheduleOf(uid) != null

    private fun modeFunction(uid: String?): (LocalDate) -> WorkMode? {
        val schedule = scheduleOf(uid)
        return { date -> schedule?.modeOn(date) }
    }

    fun statusOf(uid: String?, date: LocalDate): DayStatus {
        if (uid == null) return DayStatus(date, DayKind.UNSET, DaySource.NONE)
        return OfficeLogic.statusOnBy(
            date = date,
            modeOn = modeFunction(uid),
            exceptions = exceptionsByUid[uid].orEmpty(),
            holidays = holidaysOf(uid),
            leaves = leavesByUid[uid].orEmpty(),
        )
    }

    fun mine(date: LocalDate): DayStatus = statusOf(meUid, date)

    fun partners(date: LocalDate): DayStatus = statusOf(partnerUid, date)

    /** Days in the range when both partners are free at once (see [OfficeLogic.sharedFreeDays]). */
    fun sharedFreeDays(from: LocalDate, toInclusive: LocalDate): List<LocalDate> =
        OfficeLogic.sharedFreeDays(from, toInclusive, ::mine, ::partners)

    fun leavesOf(uid: String?): List<Leave> = leavesByUid[uid].orEmpty()

    /**
     * Leave [uid] uses in [year], per kind, in hundredths of a day (a half day is 50): only working days count, and only
     * [uid]'s own holidays are skipped.
     */
    fun leaveUsed(uid: String?, year: Int): Map<LeaveKind, Int> =
        OfficeLogic.leaveUsedBy(year, modeFunction(uid), holidaysOf(uid), leavesOf(uid))

    private val allowancesByKey = allowances.associateBy { it.uid to it.year }

    /** [uid]'s allowance for [year], or null when they have not set one. */
    fun allowanceOf(uid: String?, year: Int): LeaveAllowance? = allowancesByKey[uid to year]

    /** The latest allowance [uid] set for a year before [year]; its switches (which kinds the office has) carry forward. */
    fun previousAllowance(uid: String?, year: Int): LeaveAllowance? =
        allowances.filter { it.uid == uid && it.year < year }.maxByOrNull { it.year }

    /** [uid]'s balance of every leave kind they have switched on in [year] (empty until they set an allowance). */
    fun balancesOf(uid: String?, year: Int): List<LeaveBalance> =
        LeaveBalances.of(allowanceOf(uid, year), leaveUsed(uid, year))

    /**
     * The kinds [uid] can choose when applying for leave in [year]: the ones their office has (their allowance for that
     * year, else the previous year's switches, else the usual three).
     */
    fun applicableKinds(uid: String?, year: Int): List<LeaveKind> {
        val enabled = allowanceOf(uid, year)?.enabled ?: previousAllowance(uid, year)?.enabled ?: LeaveAllowance.DEFAULT_ENABLED
        return LeaveAllowance.BALANCE_KINDS.filter { it in enabled }
    }

    /**
     * How far over their balance [uid] would be, in hundredths of a day, if [candidate] were saved (replacing the leave
     * with id [ignoreId] when editing): 0 when within the balance, or when there is nothing to compare with (no allowance
     * for that year, the kind is switched off, or an "other" leave). The worst year counts when the leave spans two years.
     */
    fun leaveOverBalance(uid: String?, candidate: Leave, ignoreId: String?): Int {
        if (uid == null) return 0
        val leavesAfter = leavesOf(uid).filter { it.id != ignoreId } + candidate
        var worst = 0
        for (year in candidate.startDate.year..candidate.endDate.year) {
            val allowance = allowanceOf(uid, year) ?: continue
            if (!allowance.isEnabled(candidate.kind)) continue
            val used = OfficeLogic.leaveUsedBy(year, modeFunction(uid), holidaysOf(uid), leavesAfter)[candidate.kind] ?: 0
            worst = maxOf(worst, used - allowance.allowedFor(candidate.kind))
        }
        return worst
    }

    /** Every one-day change [uid] has set. */
    fun exceptionsOf(uid: String?): List<DayException> = exceptionsByUid[uid].orEmpty()

    /** The exception [uid] set for [date], if any. */
    fun exceptionOf(uid: String?, date: LocalDate): DayException? =
        exceptionsByUid[uid].orEmpty().firstOrNull { it.date == date }

    companion object {
        val EMPTY = OfficeBoard(null, null, null, null, emptyMap(), emptyList(), emptyList(), emptyList())
    }
}
