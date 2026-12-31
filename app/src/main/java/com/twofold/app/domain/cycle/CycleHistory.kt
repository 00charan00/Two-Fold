package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.PeriodRecord
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Every issue stops fertility estimates for the affected 12 months; none is silently ignored. */
enum class HistoryIssueType {
    INVALID_DATE, DUPLICATE_START, OVERLAPPING_PERIODS, END_BEFORE_START, START_IN_FUTURE,

    /** Two period starts closer together than [CycleHistoryValidator.MIN_PLAUSIBLE_CYCLE] days. */
    IMPLAUSIBLY_SHORT_CYCLE,

    /** A gap longer than [CycleHistoryValidator.MAX_CONFIRMED_CYCLE] days: probably a period that was never logged. */
    POSSIBLE_MISSED_PERIOD,
}

/**
 * One problem found in the logged periods. The screen turns it into a sentence from `strings.xml`.
 * [date] is the period the problem is about (null when its date cannot even be read); [otherDate] is the earlier
 * period for the two-period problems (overlap, too close, gap); [days] is the gap length where that matters.
 */
data class HistoryIssue(val type: HistoryIssueType, val date: LocalDate?, val otherDate: LocalDate? = null, val days: Int? = null)

/** A cycle between two confirmed period starts. Only ever built from logged starts, never from predictions. */
data class CompletedCycle(val start: LocalDate, val nextStart: LocalDate) {
    val length: Int get() = ChronoUnit.DAYS.between(start, nextStart).toInt()
}

data class CycleHistory(
    /** Confirmed (logged, not in the future, de-duplicated) period starts in date order. */
    val starts: List<LocalDate>,
    /** Completed cycles whose length is plausible and not a suspected missed log. Safe to use for calculations. */
    val cycles: List<CompletedCycle>,
    val issues: List<HistoryIssue>,
)

/**
 * Checks logged periods before any fertility maths. Questionable data is reported, never silently dropped or trusted:
 * a suspicious gap is not counted as a confirmed cycle and the issue is returned so the UI can explain it.
 */
object CycleHistoryValidator {
    const val MIN_PLAUSIBLE_CYCLE = 15

    /** App rule (not a clinical threshold): a longer gap is more likely a missed log than one real cycle. */
    const val MAX_CONFIRMED_CYCLE = 45

    fun validate(periods: List<PeriodRecord>, today: LocalDate): CycleHistory {
        val issues = mutableListOf<HistoryIssue>()
        data class P(val start: LocalDate, val end: LocalDate?)
        val parsed = mutableListOf<P>()
        periods.forEach { r ->
            val s = runCatching { LocalDate.parse(r.start) }.getOrNull()
            if (s == null) { issues += HistoryIssue(HistoryIssueType.INVALID_DATE, null); return@forEach }
            val e = r.end?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            if (r.end != null && e == null) issues += HistoryIssue(HistoryIssueType.INVALID_DATE, s)
            if (e != null && e.isBefore(s)) issues += HistoryIssue(HistoryIssueType.END_BEFORE_START, s)
            parsed += P(s, e)
        }
        parsed.groupBy { it.start }.filter { it.value.size > 1 }.keys.forEach {
            issues += HistoryIssue(HistoryIssueType.DUPLICATE_START, it)
        }
        val ordered = parsed.sortedBy { it.start }
        ordered.zipWithNext().forEach { (a, b) ->
            val aEnd = a.end ?: a.start
            if (b.start != a.start && !b.start.isAfter(aEnd)) {
                issues += HistoryIssue(HistoryIssueType.OVERLAPPING_PERIODS, b.start, otherDate = a.start)
            }
        }
        val future = ordered.filter { it.start.isAfter(today) }
        future.forEach { issues += HistoryIssue(HistoryIssueType.START_IN_FUTURE, it.start) }

        val starts = ordered.map { it.start }.filter { !it.isAfter(today) }.distinct()
        val cycles = mutableListOf<CompletedCycle>()
        starts.zipWithNext().forEach { (a, b) ->
            val c = CompletedCycle(a, b)
            when {
                c.length < MIN_PLAUSIBLE_CYCLE ->
                    issues += HistoryIssue(HistoryIssueType.IMPLAUSIBLY_SHORT_CYCLE, b, otherDate = a, days = c.length)
                c.length > MAX_CONFIRMED_CYCLE ->
                    issues += HistoryIssue(HistoryIssueType.POSSIBLE_MISSED_PERIOD, b, otherDate = a, days = c.length)
                else -> cycles += c
            }
        }
        return CycleHistory(starts, cycles, issues)
    }
}
