package com.twofold.app.domain.model

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * A "usual week" that starts on a date and can repeat over several weeks. Offices give new days every quarter, and the
 * days can alternate: one week 3 days in the office, the next week 2. A person has as many of these as they like; for any
 * date the latest one that started on or before it applies, so **past days keep their old pattern** when a new quarter is
 * added.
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
) {
    val repeatWeeks: Int get() = weeks.size

    /** Which of the [weeks] (0-based) the week containing [date] is. */
    fun weekIndexOn(date: LocalDate): Int {
        val between = ChronoUnit.WEEKS.between(mondayOf(startDate), mondayOf(date))
        return Math.floorMod(between + anchorWeek, repeatWeeks.toLong()).toInt()
    }

    fun modeOn(date: LocalDate): WorkMode = weeks[weekIndexOn(date)][date.dayOfWeek] ?: WorkMode.OFF

    companion object {
        const val MAX_WEEKS = 4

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
)

/**
 * Everything that says what one person usually does on a date: their quarter schedules ([periods]) and, for dates before the
 * first of them (or when they have none), their plain usual week ([base]). [modeOn] is null when nothing is known.
 */
class PatternSchedule(val base: WeeklyPattern?, periods: List<PatternPeriod>) {
    val periods: List<PatternPeriod> = periods.sortedBy { it.startDate }

    /** True when the person has set nothing at all. */
    val isEmpty: Boolean get() = base == null && periods.isEmpty()

    /** The quarter schedule in force on [date]: the latest one that started on or before it. */
    fun periodOn(date: LocalDate): PatternPeriod? = periods.lastOrNull { !it.startDate.isAfter(date) }

    fun modeOn(date: LocalDate): WorkMode? = periodOn(date)?.modeOn(date) ?: base?.modeOn(date.dayOfWeek)
}
