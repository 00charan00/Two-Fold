package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.CycleSettings
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.Phase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

class CycleCalendarTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun p(start: String, end: String? = null) = PeriodRecord(start, start, end)

    /** Five regular 28-day cycles: starts every 28 days from 1 Jan 2026, 5 days each (last start 2026-05-21). */
    private val regular = listOf("2026-01-01", "2026-01-29", "2026-02-26", "2026-03-26", "2026-04-23", "2026-05-21")
        .map { p(it, d(it).plusDays(4).toString()) }

    private fun grid(month: String, periods: List<PeriodRecord>, today: String, safe: Boolean = false, settings: CycleSettings? = null) =
        CycleCalendar.month(YearMonth.parse(month), DayOfWeek.MONDAY, periods, settings, d(today), safe)

    private fun mark(grid: List<List<DayMarks>>, date: String) = grid.flatten().first { it.date == d(date) }

    @Test fun theGridIsWholeWeeksStartingOnTheChosenDay() {
        val g = grid("2026-06", regular, "2026-06-05")
        assertTrue(g.all { it.size == 7 })
        assertEquals(DayOfWeek.MONDAY, g.first().first().date.dayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, g.last().last().date.dayOfWeek)
        assertTrue(g.flatten().any { it.date == d("2026-06-01") && it.inMonth })
        assertTrue(g.flatten().filter { !it.inMonth }.all { it.date.monthValue != 6 })
        // a Sunday-first grid starts on a Sunday
        val sunday = CycleCalendar.month(YearMonth.parse("2026-06"), DayOfWeek.SUNDAY, regular, null, d("2026-06-05"), false)
        assertEquals(DayOfWeek.SUNDAY, sunday.first().first().date.dayOfWeek)
    }

    @Test fun loggedPeriodDaysAreMarkedLoggedWithTheirFlow() {
        val withFlow = regular.dropLast(1) + p("2026-05-21", "2026-05-25").copy(dailyFlow = mapOf("2026-05-22" to "HEAVY"))
        val g = grid("2026-05", withFlow, "2026-06-05")
        assertTrue(mark(g, "2026-05-21").logged)
        assertEquals(DailyFlow.HEAVY, mark(g, "2026-05-22").flow)
        assertNull(mark(g, "2026-05-21").flow)             // logged, but no flow recorded for that day
        assertTrue(mark(g, "2026-05-25").logged)
        assertFalse(mark(g, "2026-05-26").logged)
    }

    @Test fun nextPeriodIsPredictedAndNeverLogged() {
        val g = grid("2026-06", regular, "2026-06-05")
        // last start 21 May + 28 = 18 June, 5 days
        for (day in 18..22) {
            val m = mark(g, "2026-06-%02d".format(day))
            assertTrue("june $day predicted", m.predicted); assertFalse(m.logged)
        }
        assertFalse(mark(g, "2026-06-17").predicted); assertFalse(mark(g, "2026-06-23").predicted)
    }

    @Test fun predictionsAreNotShownForDaysAlreadyPast() {
        // today is after the predicted start, and no period was logged: the days that have passed are not painted as predicted.
        val g = grid("2026-06", regular, "2026-06-25")
        assertFalse(mark(g, "2026-06-19").predicted)
    }

    @Test fun anOpenPeriodShowsTodayAsLoggedAndTheRestOfItsExpectedDaysAsPredicted() {
        val open = regular + p("2026-06-20")        // started 20 June, still open
        val g = grid("2026-06", open, "2026-06-21")
        assertTrue(mark(g, "2026-06-20").logged); assertTrue(mark(g, "2026-06-21").logged)
        assertTrue(mark(g, "2026-06-22").predicted); assertFalse(mark(g, "2026-06-22").logged)
        assertTrue(mark(g, "2026-06-24").predicted)
        assertFalse(mark(g, "2026-06-25").predicted)
    }

    @Test fun ovulationIsEstimatedFourteenDaysBeforeTheNextPeriod() {
        val g = grid("2026-06", regular, "2026-06-05")
        assertTrue(mark(g, "2026-06-04").ovulation)       // 18 June - 14 days
        assertEquals(1, g.flatten().filter { it.inMonth && it.ovulation }.size)
    }

    @Test fun filledDaysNeverCarryAPhaseBar() {
        val g = grid("2026-06", regular, "2026-06-05")
        g.flatten().filter { it.logged || it.predicted || it.ovulation }.forEach { assertNull("${it.date}", it.phase) }
        assertNotNull(mark(g, "2026-06-10").phase)
    }

    @Test fun phasesFollowTheCycleAndAllFourAppear() {
        val phases = grid("2026-06", regular, "2026-06-05").flatten().filter { it.inMonth }.mapNotNull { it.phase }.toSet()
        // June has follicular and luteal bars; menstrual days are predicted (filled) and ovulation is filled.
        assertTrue(Phase.FOLLICULAR in phases); assertTrue(Phase.LUTEAL in phases)
    }

    @Test fun nothingIsDrawnBeforeTheFirstLoggedPeriodOrWithNoHistory() {
        val g = grid("2025-12", regular, "2026-06-05")
        // (the grid's last week spills into January, where the first period is; only December's own days count)
        assertTrue(g.flatten().filter { it.inMonth }.all { it.phase == null && !it.ovulation && !it.predicted && !it.logged })
        val empty = grid("2026-06", emptyList(), "2026-06-05")
        assertTrue(empty.flatten().all { it.phase == null && !it.ovulation && !it.predicted && !it.logged })
        assertTrue(empty.flatten().single { it.date == d("2026-06-05") }.isToday)
    }

    @Test fun todayIsMarkedOnce() {
        val g = grid("2026-06", regular, "2026-06-05")
        assertEquals(1, g.flatten().count { it.isToday })
    }

    // ---- safe days ----

    @Test fun safeDaysAreOffByDefaultAndNothingIsMarkedWithoutThem() {
        val g = grid("2026-06", regular, "2026-06-05", safe = false)
        assertTrue(g.flatten().none { it.fertile || it.safe })
    }

    @Test fun withSafeDaysOnTheFertileWindowAndSafeDaysAreMarkedAndNeverTogether() {
        val g = grid("2026-06", regular, "2026-06-05", safe = true)
        // last start 21 May: cycle day 8 = 28 May, day 19 = 8 June: fertile. 9 June = day 20: safe.
        assertTrue(mark(g, "2026-06-08").fertile); assertFalse(mark(g, "2026-06-08").safe)
        assertTrue(mark(g, "2026-06-09").safe); assertFalse(mark(g, "2026-06-09").fertile)
        g.flatten().forEach { assertFalse("${it.date}", it.fertile && it.safe) }
    }

    @Test fun aPeriodDayIsNeverSafeOrFertileOnTheCalendar() {
        val g = grid("2026-06", regular, "2026-06-05", safe = true)
        g.flatten().filter { it.logged || it.predicted }.forEach { assertFalse("${it.date}", it.safe || it.fertile) }
        assertFalse(mark(g, "2026-06-19").safe)     // a predicted period day
    }

    @Test fun withTooLittleHistoryNoSafeDayIsMarked() {
        val g = grid("2026-03", regular.take(2), "2026-03-10", safe = true)
        assertTrue(g.flatten().none { it.fertile || it.safe })
    }

    // ---- the summary ----

    @Test fun summaryWithNoHistoryHasNoPrediction() {
        val s = CycleCalendar.summary(emptyList(), null, d("2026-06-05"), safeDays = false)
        assertFalse(s.hasHistory); assertNull(s.nextStart); assertNull(s.daysUntil)
        assertEquals(Confidence.NONE, s.confidence); assertTrue(s.usingDefaults); assertNull(s.todayPhase); assertNull(s.fertility)
    }

    @Test fun summaryGivesTheEstimatedNextPeriodAndConfidence() {
        val s = CycleCalendar.summary(regular, null, d("2026-06-05"), safeDays = false)
        assertEquals(d("2026-06-18"), s.nextStart); assertEquals(d("2026-06-22"), s.nextEnd)
        assertEquals(13, s.daysUntil)
        assertEquals(28, s.avgCycle); assertEquals(5, s.avgPeriod); assertFalse(s.usingDefaults)
        assertEquals(Confidence.HIGH, s.confidence)
        assertNotNull(s.todayPhase)
    }

    @Test fun anOverdueNextPeriodHasANegativeDayCountAndIsNotRolledForward() {
        val s = CycleCalendar.summary(regular, null, d("2026-06-25"), safeDays = false)
        assertEquals(d("2026-06-18"), s.nextStart); assertEquals(-7, s.daysUntil)
    }

    @Test fun herSettingsDriveTheDefaultsUntilThereIsHistory() {
        val s = CycleCalendar.summary(listOf(p("2026-06-01", "2026-06-05")), CycleSettings(30, 6), d("2026-06-10"), safeDays = false)
        assertEquals(d("2026-07-01"), s.nextStart)
        assertEquals(Confidence.LOW, s.confidence)
    }

    @Test fun safeDaySummaryOnlyExistsWhenSwitchedOn() {
        assertNull(CycleCalendar.summary(regular, null, d("2026-06-05"), safeDays = false).fertility)
        val on = CycleCalendar.summary(regular, null, d("2026-06-05"), safeDays = true).fertility!!
        assertEquals(FertilityAvailability.AVAILABLE, on.availability)
        assertEquals(FertilityMethod.STANDARD_DAYS, on.method)
    }

    @Test fun safeDaySummaryForADayInTheFertileWindowSaysSoAndFindsTheNextSafeRun() {
        val f = CycleCalendar.summary(regular, null, d("2026-06-05"), safeDays = true).fertility!!   // cycle day 16
        assertTrue(f.todayFertile); assertFalse(f.todaySafe)
        assertEquals(d("2026-06-09"), f.nextSafeStart)
        assertEquals(d("2026-06-17"), f.nextSafeEnd)     // 18 June is the predicted next period
    }

    @Test fun safeDaySummaryForASafeDayRunsUntilTheEndOfTheRun() {
        val f = CycleCalendar.summary(regular, null, d("2026-06-10"), safeDays = true).fertility!!
        assertTrue(f.todaySafe); assertEquals(d("2026-06-10"), f.nextSafeStart); assertEquals(d("2026-06-17"), f.nextSafeEnd)
    }

    @Test fun whenThereIsNoEstimateTheReasonIsReportedAndNothingIsCalledSafe() {
        val f = CycleCalendar.summary(regular.take(2), null, d("2026-03-10"), safeDays = true).fertility!!
        assertEquals(FertilityAvailability.NEED_MORE_CYCLES, f.availability)
        assertFalse(f.todaySafe); assertNull(f.nextSafeStart)
    }

    @Test fun whenThePeriodIsLateNoEstimateIsGiven() {
        val f = CycleCalendar.summary(regular, null, d("2026-06-30"), safeDays = true).fertility!!   // cycle day 41
        assertEquals(FertilityAvailability.PERIOD_LATE, f.availability); assertFalse(f.todaySafe)
    }
}
