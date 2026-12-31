package com.twofold.app.feature.health.insights

import com.twofold.app.domain.insights.InsightNote
import com.twofold.app.domain.insights.InsightRange
import com.twofold.app.domain.model.PeriodRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BuildInsightsStateTest {
    private val today = LocalDate.of(2026, 12, 31)

    private fun p(start: String, end: String) = PeriodRecord(id = start, start = start, end = end)

    @Test
    fun noPeriodsMeansNothingToShow() {
        val s = buildInsightsState(emptyList(), null, InsightsMode.TRENDS, InsightRange.ALL, 2026, today)
        assertFalse(s.hasAnyPeriod)
        assertEquals(listOf(2026), s.years)
    }

    @Test
    fun fourPeriodsGiveCycleNotes() {
        val periods = listOf(p("2026-09-01", "2026-09-05"), p("2026-09-29", "2026-10-03"), p("2026-10-27", "2026-10-31"), p("2026-11-24", "2026-11-28"))
        val s = buildInsightsState(periods, null, InsightsMode.TRENDS, InsightRange.ALL, 2026, today)
        assertTrue(s.hasAnyPeriod)
        assertEquals(28, s.trends!!.avgCycle)
        assertTrue(s.trends!!.notes.any { it is InsightNote.Consistent })
        assertEquals(4, s.yearly!!.totalPeriods)
    }

    @Test
    fun unknownYearFallsBackToTheNewest() {
        val s = buildInsightsState(listOf(p("2025-03-01", "2025-03-05")), null, InsightsMode.YEARLY, InsightRange.ALL, 1990, today)
        assertEquals(2026, s.year)
        assertEquals(listOf(2026, 2025), s.years)
    }
}
