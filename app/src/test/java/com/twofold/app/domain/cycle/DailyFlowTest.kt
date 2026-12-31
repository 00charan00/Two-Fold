package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.PeriodRecord
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** The per-day flow rules. (Floralis also tested its file-based repository here; Two Fold's storage is rebuilt in a later step.) */
class DailyFlowTest {
    private fun d(s: String) = LocalDate.parse(s)
    private val today = d("2027-01-10")
    /** The example period: Dec 29 to Jan 2 (five days). */
    private val dec29 = PeriodRecord("p1", "2026-12-29", "2027-01-02")

    private fun record(vararg flows: Pair<String, DailyFlow>) = dec29.copy(dailyFlow = flows.associate { it.first to it.second.name })

    @Test fun eachDayIsIndependentlyEditable() {
        var p = dec29
        listOf("2026-12-29" to DailyFlow.HEAVY, "2026-12-30" to DailyFlow.MEDIUM, "2026-12-31" to DailyFlow.LIGHT, "2027-01-01" to DailyFlow.LIGHT, "2027-01-02" to DailyFlow.SPOTTING)
            .forEach { (date, f) -> p = PeriodDays.withFlow(p, d(date), f, today)!! }
        assertEquals(DailyFlow.HEAVY, PeriodDays.flowOn(p, d("2026-12-29")))
        assertEquals(DailyFlow.MEDIUM, PeriodDays.flowOn(p, d("2026-12-30")))
        assertEquals(DailyFlow.LIGHT, PeriodDays.flowOn(p, d("2026-12-31")))
        assertEquals(DailyFlow.SPOTTING, PeriodDays.flowOn(p, d("2027-01-02")))
        // Changing one day leaves the others alone.
        p = PeriodDays.withFlow(p, d("2026-12-30"), DailyFlow.NONE, today)!!
        assertEquals(DailyFlow.NONE, PeriodDays.flowOn(p, d("2026-12-30")))
        assertEquals(DailyFlow.HEAVY, PeriodDays.flowOn(p, d("2026-12-29")))
    }

    @Test fun noneIsDifferentFromNotRecorded() {
        val p = PeriodDays.withFlow(dec29, d("2026-12-31"), DailyFlow.NONE, today)!!
        assertEquals(DailyFlow.NONE, PeriodDays.flowOn(p, d("2026-12-31")))
        assertNull(PeriodDays.flowOn(p, d("2026-12-30")))               // never recorded
        val cleared = PeriodDays.withFlow(p, d("2026-12-31"), null, today)!!
        assertNull(PeriodDays.flowOn(cleared, d("2026-12-31")))         // back to not recorded
        assertTrue(cleared.dailyFlow.isEmpty())
    }

    @Test fun onlyDaysOfThePeriodCanBeEdited() {
        assertNull(PeriodDays.withFlow(dec29, d("2026-12-28"), DailyFlow.LIGHT, today))
        assertNull(PeriodDays.withFlow(dec29, d("2027-01-03"), DailyFlow.LIGHT, today))
    }

    @Test fun anOpenPeriodAllowsFlowOnlyUpToToday() {
        val open = PeriodRecord("o", "2027-01-08")
        assertNotNull(PeriodDays.withFlow(open, d("2027-01-10"), DailyFlow.LIGHT, today))
        assertNull(PeriodDays.withFlow(open, d("2027-01-11"), DailyFlow.LIGHT, today))
        assertNull(PeriodDays.withFlow(open, d("2027-01-07"), DailyFlow.LIGHT, today))
    }

    @Test fun startDayFlowKeepsTheHeadlineFlowInSync() {
        val p = PeriodDays.withFlow(dec29, d("2026-12-29"), DailyFlow.HEAVY, today)!!
        assertEquals("HEAVY", p.flow)
        val s = PeriodDays.withFlow(p, d("2026-12-29"), DailyFlow.SPOTTING, today)!!
        assertEquals("SPOTTING", s.flow); assertTrue(s.spotting)
        // Another day never changes it.
        assertEquals("HEAVY", PeriodDays.withFlow(p, d("2026-12-31"), DailyFlow.LIGHT, today)!!.flow)
    }

    // ---- editing a period's dates ----
    @Test fun shorteningDropsOnlyFlowForDaysThatLeaveThePeriod() {
        val p = record("2026-12-29" to DailyFlow.HEAVY, "2026-12-31" to DailyFlow.LIGHT, "2027-01-02" to DailyFlow.SPOTTING)
        val shorter = PeriodDays.pruned(p.copy(end = "2026-12-31"))
        assertEquals(setOf("2026-12-29", "2026-12-31"), shorter.dailyFlow.keys)
        assertEquals("HEAVY", shorter.dailyFlow["2026-12-29"]); assertEquals("LIGHT", shorter.dailyFlow["2026-12-31"])
    }

    @Test fun extendingKeepsEverythingAndLeavesNewDaysUnrecorded() {
        val p = record("2026-12-29" to DailyFlow.HEAVY, "2027-01-02" to DailyFlow.SPOTTING)
        val longer = PeriodDays.pruned(p.copy(end = "2027-01-04"))
        assertEquals(p.dailyFlow, longer.dailyFlow)
        assertNull(PeriodDays.flowOn(longer, d("2027-01-03")))
    }

    @Test fun movingTheStartNeverShiftsFlowToAnotherDate() {
        val p = record("2026-12-29" to DailyFlow.HEAVY, "2026-12-30" to DailyFlow.MEDIUM, "2026-12-31" to DailyFlow.LIGHT)
        val later = PeriodDays.pruned(p.copy(start = "2026-12-30"))
        assertEquals(mapOf("2026-12-30" to "MEDIUM", "2026-12-31" to "LIGHT"), later.dailyFlow)   // Dec 29 dropped, others unmoved
        val earlier = PeriodDays.pruned(p.copy(start = "2026-12-27"))
        assertEquals(p.dailyFlow, earlier.dailyFlow)
        assertNull(PeriodDays.flowOn(earlier, d("2026-12-27")))
    }

    @Test fun unknownValuesAndBadKeysAreDropped() {
        val p = dec29.copy(dailyFlow = mapOf("2026-12-29" to "TORRENT", "garbage" to "LIGHT", "2026-12-30" to "LIGHT"))
        assertEquals(mapOf("2026-12-30" to "LIGHT"), PeriodDays.pruned(p).dailyFlow)
    }

    @Test fun flowNeverCreatesOrMovesPeriodStartDates() {
        val p = PeriodDays.withFlow(dec29, d("2027-01-01"), DailyFlow.HEAVY, today)!!
        val e = CycleEngine(listOf(p))
        assertEquals(listOf("2026-12-29"), e.periods.map { it.start })
        assertEquals(d("2026-12-29"), e.lastStart)
    }

    @Test fun adjacentPeriodsKeepTheirOwnFlow() {
        val p2 = PeriodRecord("p2", "2027-01-03", "2027-01-05")
        val a = PeriodDays.withFlow(dec29, d("2027-01-02"), DailyFlow.LIGHT, today)!!
        val b = PeriodDays.withFlow(p2, d("2027-01-03"), DailyFlow.HEAVY, today)!!
        assertEquals(mapOf("2027-01-02" to "LIGHT"), a.dailyFlow)
        assertEquals(mapOf("2027-01-03" to "HEAVY"), b.dailyFlow)
    }
}
