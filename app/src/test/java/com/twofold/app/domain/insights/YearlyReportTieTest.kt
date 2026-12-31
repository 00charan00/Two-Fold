package com.twofold.app.domain.insights

import com.twofold.app.domain.model.PeriodRecord
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class YearlyReportTieTest {
    private fun monthly(year: Int = 2026) = (1..12).map { PeriodRecord("p$it", "$year-%02d-05".format(it), "$year-%02d-09".format(it)) }

    @Test fun evenlyActiveMonthsDoNotCrownAMostActiveMonth() {
        // one period in every month => identical activity
        val r = YearlyReport.compute(monthly(), 2026)
        assertTrue(r.highlights.none { it is YearlyHighlight.MostActiveMonth })
    }

    @Test fun anOutstandingMonthIsNamed() {
        val busy = (1..3).map { PeriodRecord("m$it", "2026-03-1$it", "2026-03-1$it") }
        val r = YearlyReport.compute(monthly() + busy, 2026)
        assertTrue(r.highlights.contains(YearlyHighlight.MostActiveMonth(3)))
    }

    @Test fun twoLeadingMonthsTieAndNameNobody() {
        val extra = listOf(PeriodRecord("a", "2026-03-20", "2026-03-21"), PeriodRecord("b", "2026-04-20", "2026-04-21"))
        val r = YearlyReport.compute(monthly() + extra, 2026)
        assertTrue(r.highlights.none { it is YearlyHighlight.MostActiveMonth })
    }

    @Test fun totalsAndAverages() {
        val r = YearlyReport.compute(listOf(
            PeriodRecord("1", "2026-03-01", "2026-03-05"), PeriodRecord("2", "2026-03-29", "2026-04-02"),
            PeriodRecord("3", "2026-04-27", "2026-05-01"), PeriodRecord("4", "2026-05-25", "2026-05-29"),
        ), 2026)
        assertEquals(4, r.totalPeriods); assertEquals(28, r.avgCycle); assertEquals(5, r.avgPeriod); assertTrue(r.hasData)
        assertTrue(r.highlights.contains(YearlyHighlight.PeriodsLogged(4)))
        assertTrue(r.highlights.contains(YearlyHighlight.CycleRange(28, 29)))
        assertEquals(12, r.monthlyOverview.size)
        assertEquals(2, r.monthlyOverview.first { it.month == 3 }.count)
    }

    @Test fun anEmptyYearHasNoData() {
        assertFalse(YearlyReport.compute(monthly(), 2019).hasData)
    }

    @Test fun yearsListIncludesTheCurrentYearAndEveryLoggedYear() {
        val ys = YearlyReport.years(listOf(PeriodRecord("a", "2024-05-01"), PeriodRecord("b", "2025-05-01")), LocalDate.of(2026, 6, 1))
        assertEquals(listOf(2026, 2025, 2024), ys)
    }
}
