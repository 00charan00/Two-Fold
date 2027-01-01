package com.twofold.app.domain.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * A schedule: a week pattern that runs from a start date to an end date and can repeat over several weeks. Offices give
 * new days every quarter, and the days can alternate: one week 3 days in the office, the next week 2. A person has as many
 * of these as they like, but never two that share a day; a date that no schedule covers stays blank.
 *
 * The weeks count from Monday. [weeks] holds one week per step of the repeat (1 to [MAX_WEEKS]); [anchorWeek] says which of
 * them the week containing [startDate] is (0 = the first). The rotation goes on by calendar week, whatever holidays or leave
 * fall in it.
 */
data class PatternPeriod(
    val uid: String,
    val startDate: LocalDate,
    val weeks: List<Map<DayOfWeek, WorkMode>>,
    val anchorWeek: Int,
    val updatedAt: Instant,
    val pendingSync: Boolean,
    /** The last day this schedule applies (inclusive). Typed by the person; never before [startDate]. */
    val endDate: LocalDate = startDate.plusDays(DEFAULT_LENGTH_DAYS - 1),
) {
    val repeatWeeks: Int get() = weeks.size

    /** True when [date] falls from [startDate] to [endDate], both included. */
    fun covers(date: LocalDate): Boolean = !date.isBefore(startDate) && !date.isAfter(endDate)

    /** True when this schedule and the dates [from]..[to] share at least one day. */
    fun overlaps(from: LocalDate, to: LocalDate): Boolean = !from.isAfter(endDate) && !to.isBefore(startDate)

    /** Which of the [weeks] (0-based) the week containing [date] is. */
    fun weekIndexOn(date: LocalDate): Int {
        val between = ChronoUnit.WEEKS.between(mondayOf(startDate), mondayOf(date))
        return Math.floorMod(between + anchorWeek, repeatWeeks.toLong()).toInt()
    }

    fun modeOn(date: LocalDate): WorkMode = weeks[weekIndexOn(date)][date.dayOfWeek] ?: WorkMode.OFF

    companion object {
        const val MAX_WEEKS = 4

        /** Longest a schedule may run, in days (a quarter plus some room). */
        const val MAX_LENGTH_DAYS = 366L

        /** Length given to a schedule that was saved before end dates existed (about a quarter). */
        const val DEFAULT_LENGTH_DAYS = 90L

        /** The id of a person's schedule that starts on [startDate]. Matches the `scheduleId == uid_startDate` rule. */
        fun id(uid: String, startDate: LocalDate): String = "${uid}_$startDate"

        fun mondayOf(date: LocalDate): LocalDate = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    }
}

/**
 * A week as seven letters, Monday first: `o` office, `h` home, `x` off. This is how a week is stored (Room and Firestore) and
 * how the schedule editor keeps its state, so it is checked in one place.
 */
object WeekLetters {
    /** A week that is all off: what a week past the repeat is stored as. */
    const val OFF_WEEK = "xxxxxxx"

    fun encode(modes: Map<DayOfWeek, WorkMode>): String = DayOfWeek.entries.joinToString("") {
        when (modes[it] ?: WorkMode.OFF) {
            WorkMode.OFFICE -> "o"
            WorkMode.HOME -> "h"
            WorkMode.OFF -> "x"
        }
    }

    /** Reads [encode]; null when it is not exactly seven of the three letters. */
    fun decode(text: String): Map<DayOfWeek, WorkMode>? {
        if (text.length != 7) return null
        val modes = HashMap<DayOfWeek, WorkMode>()
        text.forEachIndexed { index, letter ->
            modes[DayOfWeek.entries[index]] = when (letter) {
                'o' -> WorkMode.OFFICE
                'h' -> WorkMode.HOME
                'x' -> WorkMode.OFF
                else -> return null
            }
        }
        return modes
    }
}

/** What the person edits: when it starts, the weeks of the repeat, and which of them the starting week is. */
data class PatternPeriodEdit(
    val startDate: LocalDate,
    val weeks: List<Map<DayOfWeek, WorkMode>>,
    val anchorWeek: Int,
    /** The last day the schedule applies (inclusive). */
    val endDate: LocalDate = startDate.plusDays(PatternPeriod.DEFAULT_LENGTH_DAYS - 1),
)

/**
 * Everything that says what one person usually does on a date: their schedules ([periods]). [modeOn] is null when no schedule
 * covers the date, and the day then stays blank.
 */
class PatternSchedule(periods: List<PatternPeriod>) {
    val periods: List<PatternPeriod> = periods.sortedBy { it.startDate }

    /** True when the person has no schedule at all. */
    val isEmpty: Boolean get() = periods.isEmpty()

    /** The quarter schedule in force on [date]: the one whose start and end dates include it (the latest start wins). */
    fun periodOn(date: LocalDate): PatternPeriod? = periods.lastOrNull { it.covers(date) }

    fun modeOn(date: LocalDate): WorkMode? = periodOn(date)?.modeOn(date)
}
