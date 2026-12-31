package com.twofold.app.domain.insights

import com.twofold.app.domain.model.PeriodRecord
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class InsightsTest {
    private val today = LocalDate.of(2026, 6, 15)

    private val periods = listOf(
        PeriodRecord("1", "2026-03-01", "2026-03-05", notes = "private note"),
        PeriodRecord("2", "2026-03-29", "2026-04-02"),
        PeriodRecord("3", "2026-04-27", "2026-05-01"),
        PeriodRecord("4", "2026-05-25", "2026-05-29"),
    )

    @Test fun insightsRefuseConclusionsWithTooLittleData() {
        val r = InsightsCalculator.compute(listOf(PeriodRecord("1", "2026-05-01"), PeriodRecord("2", "2026-05-29")), InsightRange.ALL, today)
        assertFalse(r.enoughForCycleInsights)
        assertEquals(listOf<InsightNote>(InsightNote.FewCycles(have = 1, needed = 3)), r.notes)
        assertTrue(InsightsCalculator.compute(emptyList(), InsightRange.ALL, today).cycleLengths.isEmpty())
        assertEquals(listOf<InsightNote>(InsightNote.NeedMorePeriods(3)), InsightsCalculator.compute(emptyList(), InsightRange.ALL, today).notes)
    }

    @Test fun insightsUseActualRecords() {
        val r = InsightsCalculator.compute(periods, InsightRange.ALL, today)
        assertTrue(r.enoughForCycleInsights)
        assertEquals(28, r.avgCycle); assertEquals(5, r.avgPeriod)
        assertEquals(28, r.shortest); assertEquals(29, r.longest)   // cycles of 28, 29 and 28 days
        assertEquals(3, r.cycleLengths.size); assertEquals(4, r.periodDurations.size)
        assertEquals(listOf(InsightNote.AverageCycle(28, 28, 29), InsightNote.Consistent(1)), r.notes)
        assertEquals(listOf("MEDIUM" to 4), r.flowPattern)
    }

    @Test fun variedCyclesAreSaidToVaryNotConsistent() {
        val varied = listOf("2026-01-01", "2026-01-25", "2026-03-01", "2026-03-27", "2026-05-02").map { PeriodRecord(it, it) }
        val r = InsightsCalculator.compute(varied, InsightRange.ALL, today)
        assertTrue(r.notes.any { it is InsightNote.Varies })
        assertTrue(r.notes.none { it is InsightNote.Consistent })
    }

    @Test fun rangeFilterExcludesOlderRecords() {
        val one = InsightsCalculator.compute(periods, InsightRange.ONE_MONTH, today)
        val all = InsightsCalculator.compute(periods, InsightRange.ALL, today)
        assertTrue(one.cycleLengths.size < all.cycleLengths.size)
    }

    @Test fun futureRecordsAreNeverCounted() {
        val r = InsightsCalculator.compute(periods + PeriodRecord("f", "2026-07-20", "2026-07-24"), InsightRange.ALL, today)
        assertEquals(3, r.cycleLengths.size)
    }

    @Test fun monthlyActivityCountsPeriodsPerMonth() {
        val r = InsightsCalculator.compute(periods, InsightRange.ALL, today)
        assertEquals(listOf("3/26" to 2f, "4/26" to 1f, "5/26" to 1f), r.monthlyActivity.map { it.label to it.value })
    }
}
