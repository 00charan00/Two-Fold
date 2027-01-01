package com.twofold.app.domain.model

import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * How long old office data is kept, so it is not stored for ever (decided by the user):
 *
 * - **Schedules and one-day changes** are kept through the calendar quarter they fall in and the whole next quarter. Data from
 *   January to March goes after 30 June; April to June goes after 30 September; and so on.
 * - **Holidays, leave and yearly leave allowances** are kept through their calendar year and the whole next year. Data from 2027
 *   goes on 1 January 2029. This is what keeps a leave balance from ever changing by itself: a balance is worked out from the
 *   leave, the holidays and the schedule of that year, and all of them outlive the year.
 *
 * Each phone removes only its own records (the rules allow only the owner to delete them).
 */
object OfficeRetention {
    /** The last day of the calendar quarter that contains [date] (31 Mar, 30 Jun, 30 Sep or 31 Dec). */
    fun quarterEnd(date: LocalDate): LocalDate =
        LocalDate.of(date.year, (date.monthValue - 1) / 3 * 3 + 3, 1).with(TemporalAdjusters.lastDayOfMonth())

    /** The last day a schedule or a one-day change that falls on [date] is kept: the end of the quarter after its own. */
    fun keepQuarterRecordUntil(date: LocalDate): LocalDate = quarterEnd(quarterEnd(date).plusDays(1))

    /** The last day a holiday, leave or allowance of calendar [year] is kept: the end of the following year. */
    fun keepYearRecordUntil(year: Int): LocalDate = LocalDate.of(year + 1, 12, 31)

    /** True once [today] is past the last day the record is kept. */
    fun isExpired(keepUntil: LocalDate, today: LocalDate): Boolean = today.isAfter(keepUntil)

    /** A schedule is judged by its last day, so one that runs into a new quarter is kept for that quarter as well. */
    fun scheduleExpired(endDate: LocalDate, today: LocalDate): Boolean = isExpired(keepQuarterRecordUntil(endDate), today)

    fun exceptionExpired(date: LocalDate, today: LocalDate): Boolean = isExpired(keepQuarterRecordUntil(date), today)

    fun holidayExpired(date: LocalDate, today: LocalDate): Boolean = isExpired(keepYearRecordUntil(date.year), today)

    /** Leave is judged by its last day, so a block that runs over New Year is kept as long as the later year. */
    fun leaveExpired(endDate: LocalDate, today: LocalDate): Boolean = isExpired(keepYearRecordUntil(endDate.year), today)

    fun allowanceExpired(year: Int, today: LocalDate): Boolean = isExpired(keepYearRecordUntil(year), today)
}
