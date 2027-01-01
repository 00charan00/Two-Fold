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
) {
    private val exceptionsByUid = exceptions.groupBy { it.uid }
    private val leavesByUid = leaves.groupBy { it.uid }

    /** A holiday belongs to the person who added it (`createdBy`): the two of you work at different offices. */
    private val holidaysByUid = holidays.groupBy { it.createdBy }

    /** The holidays [uid] added, i.e. that person's own holidays. */
    fun holidaysOf(uid: String?): List<Holiday> = holidaysByUid[uid].orEmpty()

    fun patternOf(uid: String?): WeeklyPattern? = uid?.let { patterns[it] }

    fun hasPattern(uid: String?): Boolean = patternOf(uid) != null

    fun statusOf(uid: String?, date: LocalDate): DayStatus {
        if (uid == null) return DayStatus(date, DayKind.UNSET, DaySource.NONE)
        return OfficeLogic.statusOn(
            date = date,
            pattern = patterns[uid],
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

    /** Working days of leave [uid] uses in [year], per kind (only [uid]'s own holidays are skipped). */
    fun leaveUsed(uid: String?, year: Int): Map<LeaveKind, Int> =
        OfficeLogic.leaveDaysUsed(year, patternOf(uid), holidaysOf(uid), leavesOf(uid))

    /** Every one-day change [uid] has set. */
    fun exceptionsOf(uid: String?): List<DayException> = exceptionsByUid[uid].orEmpty()

    /** The exception [uid] set for [date], if any. */
    fun exceptionOf(uid: String?, date: LocalDate): DayException? =
        exceptionsByUid[uid].orEmpty().firstOrNull { it.date == date }

    companion object {
        val EMPTY = OfficeBoard(null, null, null, null, emptyMap(), emptyList(), emptyList(), emptyList())
    }
}
