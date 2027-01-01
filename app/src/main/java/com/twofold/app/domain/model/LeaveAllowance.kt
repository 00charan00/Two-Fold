package com.twofold.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

/**
 * Amounts of leave are kept as whole **hundredths of a day** ("units"), never as decimals: 1 day = 100, a half day = 50,
 * 1.25 days = 125. Whole numbers cannot drift when they are added up, and the server rules can check them.
 */
object LeaveAmount {
    const val UNITS_PER_DAY = 100

    /** The biggest amount accepted anywhere (999.99 days). The server rules use the same limit. */
    const val MAX_UNITS = 99_999

    /** "12", "7.5" or "1.25" (a leading minus for an overdrawn balance); never a trailing zero. */
    fun format(units: Int): String {
        val sign = if (units < 0) "-" else ""
        val abs = kotlin.math.abs(units)
        val whole = abs / UNITS_PER_DAY
        val fraction = abs % UNITS_PER_DAY
        return when {
            fraction == 0 -> "$sign$whole"
            fraction % 10 == 0 -> "$sign$whole.${fraction / 10}"
            else -> "$sign$whole.${fraction.toString().padStart(2, '0')}"
        }
    }

    /**
     * Reads what a person typed ("7", "7.5", "7,5", "1.25", ".5") into units. Null when it is empty, has more than two
     * decimals, is not a number, or is above [MAX_UNITS]. Blank is left to the caller (usually "0").
     */
    fun parse(text: String): Int? {
        val clean = text.trim().replace(',', '.')
        if (clean.isEmpty()) return null
        val match = PATTERN.matchEntire(clean) ?: return null
        val whole = match.groupValues[1].ifEmpty { "0" }.toInt()
        val fraction = match.groupValues[2].padEnd(2, '0').toInt()
        val units = whole * UNITS_PER_DAY + fraction
        return units.takeIf { it in 0..MAX_UNITS }
    }

    private val PATTERN = Regex("""(\d{0,3})(?:\.(\d{1,2}))?""")
}

/**
 * One person's leave entitlement for one calendar year: which kinds their office has (a switch for each), how many days
 * they get of each, and the days of Earned leave they were credited for each month. **Nothing carries over**: the person
 * types each year's numbers themselves. The document id is `<uid>_<year>`.
 */
data class LeaveAllowance(
    val uid: String,
    val year: Int,
    /** The kinds this person's office has. Only these show a balance. */
    val enabled: Set<LeaveKind>,
    /** Days allowed for [LeaveKind.ANNUAL], [LeaveKind.CASUAL], [LeaveKind.SICK] and [LeaveKind.BEREAVEMENT], in units. */
    val allowed: Map<LeaveKind, Int>,
    /** Earned leave credited for each month, January first (exactly twelve), in units. Earned starts at 0 every January. */
    val earnedByMonth: List<Int>,
    val updatedAt: Instant,
    val pendingSync: Boolean,
) {
    fun isEnabled(kind: LeaveKind): Boolean = kind in enabled

    /** Everything available to take in this year for [kind]: the typed allowance, or the sum of the Earned months entered. */
    fun allowedFor(kind: LeaveKind): Int =
        if (kind == LeaveKind.EARNED) earnedByMonth.sum() else allowed[kind] ?: 0

    companion object {
        /** The kinds that keep a balance, in the order they are shown. */
        val BALANCE_KINDS = listOf(LeaveKind.ANNUAL, LeaveKind.CASUAL, LeaveKind.SICK, LeaveKind.BEREAVEMENT, LeaveKind.EARNED)

        /** What a new person starts with: most offices have these three; Bereavement and Earned are opt-in. */
        val DEFAULT_ENABLED = setOf(LeaveKind.ANNUAL, LeaveKind.CASUAL, LeaveKind.SICK)

        fun empty(uid: String, year: Int, enabled: Set<LeaveKind> = DEFAULT_ENABLED) = LeaveAllowance(
            uid = uid, year = year, enabled = enabled, allowed = emptyMap(), earnedByMonth = List(12) { 0 },
            updatedAt = Instant.EPOCH, pendingSync = false,
        )

        /** The id of a person's allowance document for a year. Matches the `allowanceId == uid_year` rule. */
        fun id(uid: String, year: Int): String = "${uid}_$year"
    }
}

/** What the person edits: the switches, the typed allowances and the twelve Earned months. */
data class LeaveAllowanceEdit(
    val enabled: Set<LeaveKind>,
    val allowed: Map<LeaveKind, Int>,
    val earnedByMonth: List<Int>,
) {
    companion object {
        /** A starting point for a year: [previous]'s switches if there was an earlier year, otherwise the defaults. */
        fun startingPoint(existing: LeaveAllowance?, previous: LeaveAllowance?) = LeaveAllowanceEdit(
            enabled = existing?.enabled ?: previous?.enabled ?: LeaveAllowance.DEFAULT_ENABLED,
            allowed = existing?.allowed ?: emptyMap(),
            earnedByMonth = existing?.earnedByMonth ?: List(12) { 0 },
        )
    }
}

/** A kind's balance for a year: what was available, what has been used, and what is left (negative when overdrawn). */
data class LeaveBalance(val kind: LeaveKind, val allowed: Int, val used: Int) {
    val left: Int get() = allowed - used
    val isOver: Boolean get() = left < 0
}

object LeaveBalances {
    /**
     * The balance of every kind the person has switched on, in [LeaveAllowance.BALANCE_KINDS] order. Empty when they have not
     * set a [LeaveAllowance] for the year yet (there is nothing to compare the used days with).
     */
    fun of(allowance: LeaveAllowance?, used: Map<LeaveKind, Int>): List<LeaveBalance> {
        allowance ?: return emptyList()
        return LeaveAllowance.BALANCE_KINDS
            .filter { allowance.isEnabled(it) }
            .map { LeaveBalance(it, allowance.allowedFor(it), used[it] ?: 0) }
    }

    /**
     * True when Earned leave for [month] (1 to 12) of [year] may be entered: the month has ended, or today is its last day.
     * A month still to come has nothing earned yet.
     */
    fun canEnterEarned(year: Int, month: Int, today: LocalDate): Boolean =
        !today.isBefore(YearMonth.of(year, month).atEndOfMonth())
}
