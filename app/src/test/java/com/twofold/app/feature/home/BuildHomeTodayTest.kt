package com.twofold.app.feature.home

import com.twofold.app.domain.model.Owned
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.WeightEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BuildHomeTodayTest {
    private val today = LocalDate.of(2026, 12, 31)

    private fun build(periods: List<PeriodRecord> = emptyList(), weights: List<Owned<WeightEntry>> = emptyList(), girl: Boolean = true) =
        buildHomeToday(girl, "me", "Me", periods, null, emptyList(), emptyList(), weights, today)

    @Test
    fun noPeriodsMeansNoCycleLine() {
        assertNull(build().cycle)
        assertFalse(build().hasForYou)
    }

    @Test
    fun aPeriodStartedTodayIsDayOneAndHasANextEstimate() {
        val cycle = build(periods = listOf(PeriodRecord(id = "p", start = "2026-12-31")), girl = false).cycle
        assertNotNull(cycle)
        assertEquals(1, cycle!!.periodDay)
        assertNotNull(cycle.daysUntilNext)
    }

    @Test
    fun aWeighInOverAMonthOldIsDueButNobodyWhoNeverWeighedIsNagged() {
        val old = listOf(Owned("me", WeightEntry("1", "2026-10-01", 60f)))
        assertTrue(build(weights = old).weighInDue)
        assertTrue(build(weights = old).hasForYou)
        assertFalse(build().weighInDue)
        val recent = listOf(Owned("me", WeightEntry("1", "2026-12-20", 60f)))
        assertFalse(build(weights = recent).weighInDue)
    }
}
