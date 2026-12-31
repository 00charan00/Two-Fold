package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.PeriodRecord
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class FertilityEstimatorTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun p(start: String, end: String? = null) = PeriodRecord(id = start, start = start, end = end)

    /** Period start dates chained from [first] using the given cycle lengths (in days). */
    private fun chain(first: String, vararg lengths: Int): List<String> {
        val out = mutableListOf(d(first))
        lengths.forEach { out += out.last().plusDays(it.toLong()) }
        return out.map { it.toString() }
    }

    private fun periods(first: String, vararg lengths: Int, periodDays: Int = 5): List<PeriodRecord> =
        chain(first, *lengths).map { p(it, d(it).plusDays(periodDays - 1L).toString()) }

    // ---- Standard Days Method ----
    @Test fun standardDaysMarksCycleDays8To19() {
        val ps = periods("2026-01-01", 28, 28, 28, 28, 28)            // last start 2026-05-21
        val today = d("2026-06-10")                                    // cycle day 21
        val a = FertilityEstimator.assess(ps, today)
        assertEquals(FertilityAvailability.AVAILABLE, a.availability)
        assertEquals(FertilityMethod.STANDARD_DAYS, a.method)
        assertEquals(8..19, a.fertileCycleDays)
        val start = d("2026-05-21")
        fun est(day: Int) = a.fertilityOn(start.plusDays(day - 1L))
        assertEquals(FertilityEstimate.OUTSIDE_IDENTIFIED_WINDOW, est(1))
        assertEquals(FertilityEstimate.OUTSIDE_IDENTIFIED_WINDOW, est(7))
        assertEquals(FertilityEstimate.POTENTIALLY_FERTILE, est(8))
        assertEquals(FertilityEstimate.POTENTIALLY_FERTILE, est(19))
        assertEquals(FertilityEstimate.OUTSIDE_IDENTIFIED_WINDOW, est(20))
        assertEquals(FertilityEstimate.OUTSIDE_IDENTIFIED_WINDOW, est(32))
        assertEquals("not extended beyond day 32", FertilityEstimate.UNKNOWN, est(33))
    }

    @Test fun cycleDayOneIsTheFirstDayOfBleeding() {
        val a = FertilityEstimator.assess(periods("2026-01-01", 28, 28, 28), d("2026-04-10"))
        assertEquals(1, a.cycleDayOn(d("2026-03-26")))
        assertEquals(28, a.cycleDayOn(d("2026-04-22")))
    }

    @Test fun oneCycleOutsideRangeIsStillEligibleButTwoAreNot() {
        val one = FertilityEstimator.assess(periods("2026-01-01", 24, 28, 28, 28, 28), d("2026-06-05"))
        assertEquals(FertilityAvailability.AVAILABLE, one.availability)
        assertEquals(FertilityMethod.STANDARD_DAYS, one.method)
        val two = FertilityEstimator.assess(periods("2026-01-01", 24, 34, 28, 28), d("2026-05-10"))
        assertEquals("2+ cycles outside 26-32 and fewer than 6 cycles", FertilityAvailability.IRREGULAR, two.availability)
        assertNull(two.method); assertEquals(FertilityEstimate.UNKNOWN, two.fertilityOn(d("2026-05-01")))
        assertEquals(2, two.cyclesOutsideStandardRange)
    }

    @Test fun onlyTheLast12MonthsCountForStandardDaysEligibility() {
        // Two odd cycles long ago, then a year of regular 28s.
        val old = chain("2024-01-01", 20, 40)
        val regular = chain(old.last(), *IntArray(15) { 28 }).drop(1)
        val a = FertilityEstimator.assess((old + regular).map { p(it) }, d(regular.last()).plusDays(10))
        assertEquals(FertilityAvailability.AVAILABLE, a.availability)
        assertEquals(FertilityMethod.STANDARD_DAYS, a.method)
    }

    // ---- Calendar Rhythm Method ----
    @Test fun calendarRhythmUsesShortestMinus18AndLongestMinus11() {
        // Older odd cycles (24, 35) make Standard Days unsuitable; the six most recent are 27..31.
        val ps = periods("2025-12-01", 24, 35, 27, 31, 28, 29, 30, 27)   // last start 2026-07-20
        val a = FertilityEstimator.assess(ps, d("2026-08-05"))
        assertEquals(FertilityAvailability.AVAILABLE, a.availability)
        assertEquals(FertilityMethod.CALENDAR_RHYTHM, a.method)
        assertEquals("27 - 18 = 9 and 31 - 11 = 20", 9..20, a.fertileCycleDays)
        val start = d("2026-07-20")
        fun est(day: Int) = a.fertilityOn(start.plusDays(day - 1L))
        assertEquals(FertilityEstimate.OUTSIDE_ESTIMATED_WINDOW, est(8))
        assertEquals(FertilityEstimate.POTENTIALLY_FERTILE, est(9))
        assertEquals(FertilityEstimate.POTENTIALLY_FERTILE, est(20))
        assertEquals(FertilityEstimate.OUTSIDE_ESTIMATED_WINDOW, est(21))
        assertEquals(FertilityEstimate.UNKNOWN, est(32))   // past the longest cycle seen (31)
    }

    @Test fun rhythmWindowUpdatesWhenANewCycleIsCompleted() {
        val base = periods("2025-12-01", 24, 35, 27, 31, 28, 29, 30, 27)
        val before = FertilityEstimator.assess(base, d("2026-08-05"))
        assertEquals(9..20, before.fertileCycleDays)
        // A new 26-day cycle completes: six most recent are now 31, 28, 29, 30, 27, 26.
        val extended = base + p("2026-08-15", "2026-08-19")
        val after = FertilityEstimator.assess(extended, d("2026-08-20"))
        assertEquals(8..20, after.fertileCycleDays)
    }

    @Test fun noMarginsAreAdded() {
        val a = FertilityEstimator.assess(periods("2025-12-01", 24, 35, 27, 31, 28, 29, 30, 27), d("2026-08-05"))
        assertEquals(20, a.fertileCycleDays?.last); assertEquals(9, a.fertileCycleDays?.first)
    }

    @Test fun rhythmIsChosenWhenItsWindowIsWiderThanStandardDays() {
        val a = FertilityEstimator.assess(periods("2026-01-01", 26, 32, 26, 32, 26, 32), d("2026-07-05"))
        assertEquals(FertilityMethod.CALENDAR_RHYTHM, a.method)
        assertEquals(8..21, a.fertileCycleDays)
    }

    @Test fun rhythmNeedsSixCyclesAndAUsableWindow() {
        // Six cycles from 15 to 45 days: longest - 11 reaches past the shortest cycle, so nothing is outside the window.
        val wild = FertilityEstimator.assess(periods("2026-01-01", 20, 45, 20, 45, 20, 45), d("2026-10-01"))
        assertEquals(FertilityAvailability.IRREGULAR, wild.availability)
    }

    // ---- Availability states ----
    @Test fun notEnoughHistory() {
        assertEquals(FertilityAvailability.NEED_MORE_CYCLES, FertilityEstimator.assess(emptyList(), d("2026-06-01")).availability)
        val two = FertilityEstimator.assess(periods("2026-01-01", 28, 28), d("2026-03-10"))   // only 2 completed cycles
        assertEquals(FertilityAvailability.NEED_MORE_CYCLES, two.availability)
        assertEquals(FertilityEstimate.UNKNOWN, two.fertilityOn(d("2026-03-05")))
    }

    @Test fun theCurrentCycleIsNotACompletedCycle() {
        // Three period starts = two completed cycles; the open third doesn't count.
        assertEquals(FertilityAvailability.NEED_MORE_CYCLES, FertilityEstimator.assess(periods("2026-01-01", 28, 28), d("2026-03-05")).availability)
        assertEquals(FertilityAvailability.AVAILABLE, FertilityEstimator.assess(periods("2026-01-01", 28, 28, 28), d("2026-04-05")).availability)
    }

    @Test fun latePeriodPausesEveryEstimate() {
        val ps = periods("2026-01-01", 28, 28, 28, 28, 28)            // last start 2026-05-21
        val a = FertilityEstimator.assess(ps, d("2026-06-23"))         // cycle day 34
        assertEquals(FertilityAvailability.PERIOD_LATE, a.availability)
        assertEquals(FertilityEstimate.UNKNOWN, a.fertilityOn(d("2026-06-05")))
        assertEquals(FertilityEstimate.UNKNOWN, a.fertilityOn(d("2026-06-23")))
        // Day 32 is still within the method's range, so it is not "late" yet.
        assertEquals(FertilityAvailability.AVAILABLE, FertilityEstimator.assess(ps, d("2026-06-21")).availability)
    }

    @Test fun duplicateOverlappingFutureAndTooCloseStartsInvalidateTheHistory() {
        val good = periods("2026-01-01", 28, 28, 28)
        val today = d("2026-04-10")
        assertEquals(FertilityAvailability.INVALID_HISTORY, FertilityEstimator.assess(good + p("2026-01-01"), today).availability)
        assertEquals(FertilityAvailability.INVALID_HISTORY, FertilityEstimator.assess(good + p("2026-02-20", "2026-03-02"), today).availability)   // overlaps
        assertEquals(FertilityAvailability.INVALID_HISTORY, FertilityEstimator.assess(good + p("2026-04-20"), today).availability)               // future start
        assertEquals(FertilityAvailability.INVALID_HISTORY, FertilityEstimator.assess(good + p("2026-03-30"), today).availability)               // 4 days after a start
        assertEquals(FertilityAvailability.INVALID_HISTORY, FertilityEstimator.assess(good + PeriodRecord("x", "2026-03-01", "2026-02-20"), today).availability)
    }

    @Test fun aSuspiciouslyLongGapIsNeverCountedAsACycle() {
        val ps = periods("2026-01-01", 28, 28, 28, 60, 28, 28, 28)
        val a = FertilityEstimator.assess(ps, d("2026-09-10"))
        assertEquals(FertilityAvailability.MISSING_DATA, a.availability)
        assertEquals(FertilityEstimate.UNKNOWN, a.fertilityOn(d("2026-09-01")))
        assertTrue(a.issues.any { it.type == HistoryIssueType.POSSIBLE_MISSED_PERIOD })
        val h = CycleHistoryValidator.validate(ps, d("2026-09-10"))
        assertTrue("the 60-day gap is excluded from usable cycles", h.cycles.none { it.length == 60 })
        assertEquals(6, h.cycles.size)
        assertEquals(60, h.issues.single { it.type == HistoryIssueType.POSSIBLE_MISSED_PERIOD }.days)
    }

    @Test fun problemsOlderThanAYearDoNotBlockButAreStillReported() {
        val ps = periods("2024-01-01", 28, 70, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28, 28)
        val today = d(ps.last().start).plusDays(10)
        val a = FertilityEstimator.assess(ps, today)
        assertEquals(FertilityAvailability.AVAILABLE, a.availability)
        assertTrue(a.issues.any { it.type == HistoryIssueType.POSSIBLE_MISSED_PERIOD })
    }

    // ---- Menstruation and fertility are independent ----
    @Test fun aPeriodDayCanBePotentiallyFertileAndIsNeverAutomaticallyInfertile() {
        // A long 10-day bleed in the latest cycle: cycle days 8-10 are both menstruation and inside the window.
        val ps = periods("2026-01-01", 28, 28, 28, 28, 28).dropLast(1) + p("2026-05-21", "2026-05-30")
        val a = FertilityEstimator.assess(ps, d("2026-06-10"))
        val day9 = d("2026-05-29")
        assertEquals(MenstrualStatus.PERIOD, a.menstrualOn(day9))
        assertEquals(FertilityEstimate.POTENTIALLY_FERTILE, a.fertilityOn(day9))
        assertEquals(DayAssessment(MenstrualStatus.PERIOD, FertilityEstimate.POTENTIALLY_FERTILE), a.on(day9))
    }

    @Test fun periodDaysOutsideTheWindowStillDoNotMeanZeroRisk() {
        val a = FertilityEstimator.assess(periods("2026-01-01", 28, 28, 28, 28, 28), d("2026-06-10"))
        val day2 = a.on(d("2026-05-22"))
        assertEquals(MenstrualStatus.PERIOD, day2.menstrual)
        // The estimate is its own value, never "safe": the UI wording always adds "pregnancy is still possible".
        assertEquals(FertilityEstimate.OUTSIDE_IDENTIFIED_WINDOW, day2.fertility)
    }

    @Test fun menstrualStatusUsesOnlyLoggedPeriods() {
        val a = FertilityEstimator.assess(periods("2026-01-01", 28, 28, 28, 28, 28), d("2026-06-10"))
        assertEquals(MenstrualStatus.NOT_PERIOD, a.menstrualOn(d("2026-06-01")))
        assertEquals(MenstrualStatus.UNKNOWN, a.menstrualOn(d("2025-12-01")))           // before any record
        assertEquals("a predicted period is not a recorded one", MenstrualStatus.UNKNOWN, a.menstrualOn(d("2026-06-18")))
        val open = FertilityEstimator.assess(listOf(p("2026-06-10")), d("2026-06-10"))
        assertEquals(MenstrualStatus.PERIOD, open.menstrualOn(d("2026-06-10")))
        assertEquals(MenstrualStatus.UNKNOWN, open.menstrualOn(d("2026-06-11")))
    }

    @Test fun predictedCyclesAreNeverUsedAsHistory() {
        val ps = periods("2026-01-01", 28, 28, 28)
        val a = FertilityEstimator.assess(ps, d("2026-04-10"))
        // The cycle after the last logged start is only estimated from its day number, not from a predicted period start.
        assertEquals(FertilityEstimate.UNKNOWN, a.fertilityOn(d("2026-05-30")))
        assertEquals(3, CycleHistoryValidator.validate(ps, d("2026-04-10")).cycles.size)
    }

    @Test fun flowIntensityPlaysNoPartInFertility() {
        val ps = periods("2026-01-01", 28, 28, 28, 28, 28)
        val withFlow = ps.map { it.copy(dailyFlow = mapOf(it.start to "HEAVY"), flow = "HEAVY") }
        val today = d("2026-06-10")
        val a = FertilityEstimator.assess(ps, today); val b = FertilityEstimator.assess(withFlow, today)
        (0..40).map { d("2026-05-21").plusDays(it.toLong()) }.forEach { assertEquals(a.on(it), b.on(it)) }
    }
}
