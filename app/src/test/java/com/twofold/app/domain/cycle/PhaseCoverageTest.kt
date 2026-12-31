package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.Phase
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** Every calendar day from the first logged period onwards must have a phase, in all four phases, across months. */
class PhaseCoverageTest {
    private fun d(s: String) = LocalDate.parse(s)

    // Four months logged: starts Sep 1, Sep 30, Oct 28, Nov 25, Dec 22 (the last 5 days: Dec 22 to 26).
    private val periods = listOf("2026-09-01", "2026-09-30", "2026-10-28", "2026-11-25", "2026-12-22")
        .map { PeriodRecord(it, it, d(it).plusDays(4).toString()) }
    private val engine = CycleEngine(periods)

    @Test fun everyDayHasAPhaseFromTheFirstPeriodOn() {
        var day = d("2026-09-01")
        while (!day.isAfter(d("2027-02-28"))) {
            assertNotNull("no phase on $day", engine.phaseOn(day))
            day = day.plusDays(1)
        }
    }

    @Test fun allFourPhasesAppearInDecember() {
        val phases = (1..31).map { engine.phaseOn(d("2026-12-01").plusDays(it - 1L))!!.phase }.toSet()
        assertEquals(Phase.entries.toSet(), phases)
    }

    @Test fun decemberPhasesFollowTheLoggedPeriod() {
        assertEquals(Phase.MENSTRUAL, engine.phaseOn(d("2026-12-22"))!!.phase)
        assertEquals(Phase.FOLLICULAR, engine.phaseOn(d("2026-12-29"))!!.phase)   // after the 5 logged period days
        assertEquals(Phase.FOLLICULAR, engine.phaseOn(d("2026-12-01"))!!.phase)   // day 7 of the Nov 25 cycle
        assertEquals(Phase.LUTEAL, engine.phaseOn(d("2026-12-18"))!!.phase)       // day 24 of a 27-day cycle
    }
}
