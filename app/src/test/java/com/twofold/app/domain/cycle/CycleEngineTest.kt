package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.Phase
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class CycleEngineTest {
    private fun p(start: String, end: String? = null) = PeriodRecord(id = start, start = start, end = end)
    private fun d(s: String) = LocalDate.parse(s)

    @Test fun regular28DayCycle() {
        val e = CycleEngine(listOf(p("2026-01-01", "2026-01-05"), p("2026-01-29", "2026-02-02"), p("2026-02-26", "2026-03-02")))
        assertEquals(28, e.stats.avgCycle)
        assertEquals(5, e.stats.avgPeriod)
        assertEquals(d("2026-03-26"), e.nextPrediction(d("2026-03-10"))!!.start)
        assertEquals(d("2026-03-12"), e.ovulationFor(d("2026-02-26")))
        assertEquals(Confidence.LOW, e.stats.confidence)
    }

    @Test fun shortAndLongCyclesAreReported() {
        val e = CycleEngine(listOf(p("2026-01-01"), p("2026-01-22"), p("2026-02-28")))
        assertEquals(listOf(21, 37), e.stats.cycleLengths)
        assertEquals(21, e.stats.shortestCycle)
        assertEquals(37, e.stats.longestCycle)
        assertEquals(29, e.stats.avgCycle)
    }

    @Test fun irregularCycleLowersConfidence() {
        val starts = listOf("2026-01-01", "2026-01-25", "2026-03-05", "2026-03-27", "2026-05-10", "2026-06-01")
        val e = CycleEngine(starts.map { p(it) })
        assertNotEquals(Confidence.HIGH, e.stats.confidence)
    }

    @Test fun noRecordsUsesDefaultsAndNoPrediction() {
        val e = CycleEngine(emptyList(), defaultCycle = 30)
        assertEquals(30, e.stats.avgCycle)
        assertTrue(e.stats.usingDefaults)
        assertNull(e.nextPrediction(d("2026-01-01")))
        assertNull(e.phaseOn(d("2026-01-01")))
        assertEquals(Confidence.NONE, e.stats.confidence)
    }

    @Test fun singleRecordIsLowConfidenceButPredicts() {
        val e = CycleEngine(listOf(p("2026-01-01")), defaultCycle = 28)
        assertEquals(Confidence.LOW, e.stats.confidence)
        assertEquals(d("2026-01-29"), e.nextPrediction(d("2026-01-10"))!!.start)
    }

    @Test fun invalidGapsAreIgnoredInAverages() {
        // 5 day gap (invalid) and 200 day gap (missing records) must not distort averages.
        val e = CycleEngine(listOf(p("2026-01-01"), p("2026-01-06"), p("2026-07-25")))
        assertTrue(e.stats.cycleLengths.isEmpty())
        assertEquals(28, e.stats.avgCycle)
    }

    @Test fun duplicateStartDatesAreCollapsed() {
        val e = CycleEngine(listOf(p("2026-01-01"), PeriodRecord("x", "2026-01-01"), p("2026-01-29")))
        assertEquals(2, e.periods.size)
    }

    @Test fun phasesFollowTheCycle() {
        val e = CycleEngine(listOf(p("2026-01-01", "2026-01-05"), p("2026-01-29", "2026-02-02")))
        assertEquals(Phase.MENSTRUAL, e.phaseOn(d("2026-01-30"))!!.phase)
        assertEquals(Phase.FOLLICULAR, e.phaseOn(d("2026-02-05"))!!.phase)
        assertEquals(Phase.OVULATION, e.phaseOn(d("2026-02-12"))!!.phase)
        assertEquals(Phase.LUTEAL, e.phaseOn(d("2026-02-20"))!!.phase)
        assertEquals(2, e.phaseOn(d("2026-01-30"))!!.cycleDay)
    }

    @Test fun manualCorrectionChangesPrediction() {
        val before = CycleEngine(listOf(p("2026-01-01"), p("2026-01-29")))
        val after = CycleEngine(listOf(p("2026-01-01"), p("2026-01-31"))) // user corrected start date
        assertNotEquals(before.nextPrediction(d("2026-02-01"))!!.start, after.nextPrediction(d("2026-02-01"))!!.start)
    }

    @Test fun predictionsAreNotPeriods() {
        val e = CycleEngine(listOf(p("2026-01-01", "2026-01-05")))
        assertNull(e.periodOn(d("2026-01-29")))
        assertTrue(e.isPredictedPeriodDay(d("2026-01-29")))
    }

    @Test fun openPeriodIsOngoing() {
        val e = CycleEngine(listOf(p("2026-01-01")))
        assertTrue(e.isOngoing(d("2026-01-03")))
        assertFalse(e.isOngoing(d("2026-02-20")))
    }
}
