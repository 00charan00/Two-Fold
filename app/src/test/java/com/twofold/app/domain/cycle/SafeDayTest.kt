package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.PeriodRecord
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class SafeDayTest {
    private fun d(s: String) = LocalDate.parse(s)
    // Five 28-day cycles; last period 2026-05-21 to 05-25.
    private val periods = listOf("2026-01-01", "2026-01-29", "2026-02-26", "2026-03-26", "2026-04-23", "2026-05-21")
        .map { PeriodRecord(it, it, d(it).plusDays(4).toString()) }
    private val today = d("2026-06-05")
    private val a = FertilityEstimator.assess(periods, today)

    @Test fun fertileWindowAndPeriodDaysAreNotSafe() {
        assertFalse(a.isSafeDay(d("2026-05-22")))   // logged period day
        assertFalse(a.isSafeDay(d("2026-05-28")))   // cycle day 8: fertile
        assertFalse(a.isSafeDay(d("2026-06-08")))   // cycle day 19: fertile
    }

    @Test fun daysOutsideTheWindowAreSafeAndUnknownDaysAreNot() {
        assertTrue(a.isSafeDay(d("2026-05-27")))    // cycle day 7
        assertTrue(a.isSafeDay(d("2026-06-09")))    // cycle day 20
        assertFalse(a.isSafeDay(d("2026-06-23")))   // cycle day 34: beyond the method's range
    }

    @Test fun aPredictedPeriodDayIsNeverSafeEvenOutsideTheWindow() {
        val engine = CycleEngine(periods)
        val predictedStart = engine.nextPrediction(today)!!.start            // 2026-06-18 = cycle day 29
        assertTrue(a.isSafeDay(predictedStart))                              // the estimate alone says outside the window
        assertFalse(isSafeDay(a, engine, predictedStart))                    // but the predicted period day is excluded
    }
}
