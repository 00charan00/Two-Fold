package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.PeriodRecord
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * Calendar-based fertility awareness, kept separate from CycleEngine (which only does general predictions).
 *
 * Two recognised methods, never merged and never combined with the old "ovulation = next period - 14" approximation:
 *  - Standard Days Method (CDC / Georgetown IRH): cycle days 8-19 are potentially fertile, for people whose cycles are
 *    consistently 26-32 days.
 *  - Calendar Rhythm Method (WHO Family Planning: A Global Handbook for Providers): from the six most recent completed
 *    cycles, first fertile day = shortest cycle - 18, last fertile day = longest cycle - 11.
 *
 * Results describe a *window in which pregnancy is more likely*. Days outside it are NOT "safe": pregnancy is still
 * possible. Menstrual status and fertility estimate are reported independently and never override each other.
 * Only logged, validated, completed cycles are used; predicted periods are never historical data.
 *
 * All wording (method names, "why there is no estimate", the disclaimer) lives in strings.xml and is chosen by the
 * screen from [FertilityAvailability] and [FertilityMethod]; nothing here is worded as a diagnosis.
 */

enum class FertilityMethod { STANDARD_DAYS, CALENDAR_RHYTHM }

enum class FertilityAvailability { AVAILABLE, NEED_MORE_CYCLES, IRREGULAR, MISSING_DATA, INVALID_HISTORY, PERIOD_LATE }

enum class FertilityEstimate {
    POTENTIALLY_FERTILE,
    /** Standard Days: outside cycle days 8-19. */
    OUTSIDE_IDENTIFIED_WINDOW,
    /** Calendar Rhythm: outside the calculated window. */
    OUTSIDE_ESTIMATED_WINDOW,
    UNKNOWN,
}

enum class MenstrualStatus { PERIOD, NOT_PERIOD, UNKNOWN }

/** Independent facts about one day. A period day can also be potentially fertile; neither implies the other. */
data class DayAssessment(val menstrual: MenstrualStatus, val fertility: FertilityEstimate)

class FertilityAssessment internal constructor(
    val availability: FertilityAvailability,
    val method: FertilityMethod?,
    /** Potentially fertile cycle days (1 = first day of bleeding), when a method applies. */
    val fertileCycleDays: IntRange?,
    private val maxSupportedCycleDay: Int?,
    val cyclesConsidered: Int,
    val cyclesOutsideStandardRange: Int,
    val issues: List<HistoryIssue>,
    private val starts: List<LocalDate>,
    private val loggedRanges: List<ClosedRange<LocalDate>>,
    private val today: LocalDate,
) {
    /** Cycle day (1 = first day of bleeding) of [date] within the cycle that began at the latest confirmed start on/before it. */
    fun cycleDayOn(date: LocalDate): Int? {
        val s = starts.lastOrNull { !it.isAfter(date) } ?: return null
        return ChronoUnit.DAYS.between(s, date).toInt() + 1
    }

    fun menstrualOn(date: LocalDate): MenstrualStatus = when {
        loggedRanges.any { date in it } -> MenstrualStatus.PERIOD
        starts.isEmpty() || date.isBefore(starts.first()) || date.isAfter(today) -> MenstrualStatus.UNKNOWN
        else -> MenstrualStatus.NOT_PERIOD
    }

    fun fertilityOn(date: LocalDate): FertilityEstimate {
        if (availability != FertilityAvailability.AVAILABLE) return FertilityEstimate.UNKNOWN
        val window = fertileCycleDays ?: return FertilityEstimate.UNKNOWN
        val day = cycleDayOn(date) ?: return FertilityEstimate.UNKNOWN
        if (day > (maxSupportedCycleDay ?: return FertilityEstimate.UNKNOWN)) return FertilityEstimate.UNKNOWN
        return when {
            day in window -> FertilityEstimate.POTENTIALLY_FERTILE
            method == FertilityMethod.STANDARD_DAYS -> FertilityEstimate.OUTSIDE_IDENTIFIED_WINDOW
            else -> FertilityEstimate.OUTSIDE_ESTIMATED_WINDOW
        }
    }

    fun on(date: LocalDate) = DayAssessment(menstrualOn(date), fertilityOn(date))

    /** Outside the estimated fertile window and not a recorded period day. An estimate, never a guarantee. */
    fun isSafeDay(date: LocalDate): Boolean =
        fertilityOn(date).let { it == FertilityEstimate.OUTSIDE_IDENTIFIED_WINDOW || it == FertilityEstimate.OUTSIDE_ESTIMATED_WINDOW } &&
            menstrualOn(date) != MenstrualStatus.PERIOD
}

/** A safe day is outside the estimated fertile window and not a logged or predicted period day. */
fun isSafeDay(assessment: FertilityAssessment, engine: CycleEngine, date: LocalDate): Boolean =
    assessment.isSafeDay(date) && engine.periodOn(date) == null && !engine.isPredictedPeriodDay(date)

object FertilityEstimator {
    const val MIN_CYCLES_STANDARD_DAYS = 3   // app minimum so eligibility is evidenced, not assumed
    const val MIN_CYCLES_CALENDAR_RHYTHM = 6 // WHO: the six most recent cycles
    const val SDM_MIN_CYCLE = 26
    const val SDM_MAX_CYCLE = 32
    val SDM_FERTILE_DAYS = 8..19

    fun assess(periods: List<PeriodRecord>, today: LocalDate): FertilityAssessment {
        val history = CycleHistoryValidator.validate(periods, today)
        val cutoff = today.minusMonths(12)
        val relevant = history.issues.filter { it.date == null || !it.date.isBefore(cutoff) }
        // Same period-day rule as the calendar, so a day is never a period day in one place and not in another.
        val openDays = CycleEngine(periods).stats.avgPeriod
        // Days of an unfinished period after today are only expected, not recorded, so they stop at today here.
        val ranges = periods.mapNotNull { r ->
            PeriodDays.bounds(r, openDays)?.let { b -> if (r.end == null && b.endInclusive.isAfter(today)) b.start..maxOf(b.start, today) else b }
        }

        fun result(a: FertilityAvailability, method: FertilityMethod? = null, window: IntRange? = null, maxDay: Int? = null, considered: Int = 0, outside: Int = 0) =
            FertilityAssessment(a, method, window, maxDay, considered, outside, history.issues, history.starts, ranges, today)

        val recent12 = history.cycles.filter { !it.nextStart.isBefore(cutoff) }
        val outside = recent12.count { it.length !in SDM_MIN_CYCLE..SDM_MAX_CYCLE }
        return when {
            history.starts.isEmpty() -> result(FertilityAvailability.NEED_MORE_CYCLES)
            relevant.any { it.type != HistoryIssueType.POSSIBLE_MISSED_PERIOD } -> result(FertilityAvailability.INVALID_HISTORY)
            relevant.any { it.type == HistoryIssueType.POSSIBLE_MISSED_PERIOD } -> result(FertilityAvailability.MISSING_DATA)
            else -> {
                val sdmEligible = recent12.size >= MIN_CYCLES_STANDARD_DAYS && outside < 2
                val sixRecent = history.cycles.takeLast(MIN_CYCLES_CALENDAR_RHYTHM)
                val shortest = sixRecent.minOfOrNull { it.length }
                val longest = sixRecent.maxOfOrNull { it.length }
                // WHO rule: first = shortest - 18, last = longest - 11. If the window would run to the end of the shortest
                // cycle there is nothing outside it to report, so the method gives no usable answer (app rule).
                val rhythmEligible = sixRecent.size == MIN_CYCLES_CALENDAR_RHYTHM && shortest != null && longest != null && longest - 11 < shortest

                val lastStart = history.starts.last()
                val dayToday = ChronoUnit.DAYS.between(lastStart, today).toInt() + 1
                val rhythmWindow = if (rhythmEligible) maxOf(1, shortest - 18)..(longest - 11) else null
                // If both methods apply, the one that flags more days as potentially fertile is used (the more cautious
                // choice); a tie goes to Standard Days. The two formulas are never combined.
                val useRhythm = rhythmWindow != null && (!sdmEligible || rhythmWindow.count() > SDM_FERTILE_DAYS.count())
                when {
                    useRhythm -> {
                        if (dayToday > longest!!) result(FertilityAvailability.PERIOD_LATE, considered = sixRecent.size)
                        else result(FertilityAvailability.AVAILABLE, FertilityMethod.CALENDAR_RHYTHM, rhythmWindow, longest, sixRecent.size)
                    }
                    sdmEligible -> {
                        if (dayToday > SDM_MAX_CYCLE) result(FertilityAvailability.PERIOD_LATE, considered = recent12.size, outside = outside)
                        else result(FertilityAvailability.AVAILABLE, FertilityMethod.STANDARD_DAYS, SDM_FERTILE_DAYS, SDM_MAX_CYCLE, recent12.size, outside)
                    }
                    history.cycles.size >= MIN_CYCLES_STANDARD_DAYS && recent12.size >= MIN_CYCLES_STANDARD_DAYS ->
                        result(FertilityAvailability.IRREGULAR, considered = recent12.size, outside = outside)
                    else -> result(FertilityAvailability.NEED_MORE_CYCLES, considered = recent12.size, outside = outside)
                }
            }
        }
    }
}
