package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.PeriodRecord
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class PeriodDayEditTest {
    private fun d(s: String) = LocalDate.parse(s)
    private val today = d("2027-01-20")
    private var n = 0
    private fun id() = "new${++n}"
    private fun p(id: String, start: String, end: String?) = PeriodRecord(id, start, end)
    private fun set(ps: List<PeriodRecord>, date: String, flow: DailyFlow?) = PeriodDays.setDay(ps, d(date), flow, today, 5, ::id)
    private fun spans(e: PeriodDays.DayEdit) = e.periods.map { it.start to it.end }

    @Test fun dayAfterTheEndExtendsAPeriodThatRanLonger() {
        val e = set(listOf(p("a", "2027-01-01", "2027-01-05")), "2027-01-06", DailyFlow.LIGHT)
        assertNull(e.error)
        assertEquals(listOf("2027-01-01" to "2027-01-06"), spans(e))
        assertEquals(DailyFlow.LIGHT.name, e.periods.single().dailyFlow["2027-01-06"])
    }

    @Test fun dayBeforeTheStartMovesTheStartEarlier() {
        val e = set(listOf(p("a", "2027-01-03", "2027-01-06")), "2027-01-02", DailyFlow.SPOTTING)
        assertEquals(listOf("2027-01-02" to "2027-01-06"), spans(e))
        assertEquals(DailyFlow.SPOTTING.name, e.periods.single().flow)
    }

    @Test fun removingTheLastDayShortensThePeriod() {
        val e = set(listOf(p("a", "2027-01-01", "2027-01-05").copy(dailyFlow = mapOf("2027-01-05" to "LIGHT", "2027-01-04" to "MEDIUM"))), "2027-01-05", null)
        assertEquals(listOf("2027-01-01" to "2027-01-04"), spans(e))
        assertEquals(setOf("2027-01-04"), e.periods.single().dailyFlow.keys)
    }

    @Test fun removingTheFirstDayMovesTheStartLater() {
        val e = set(listOf(p("a", "2027-01-01", "2027-01-05")), "2027-01-01", null)
        assertEquals(listOf("2027-01-02" to "2027-01-05"), spans(e))
    }

    @Test fun removingAMiddleDaySplitsThePeriodKeepingFlow() {
        val a = p("a", "2027-01-01", "2027-01-05").copy(dailyFlow = mapOf("2027-01-01" to "HEAVY", "2027-01-03" to "LIGHT", "2027-01-04" to "MEDIUM"))
        val e = set(listOf(a), "2027-01-03", null)
        assertEquals(listOf("2027-01-01" to "2027-01-02", "2027-01-04" to "2027-01-05"), spans(e))
        assertEquals(setOf("2027-01-01"), e.periods[0].dailyFlow.keys)
        assertEquals(setOf("2027-01-04"), e.periods[1].dailyFlow.keys)
        assertEquals(2, e.periods.map { it.id }.toSet().size)
    }

    @Test fun removingTheOnlyDayDeletesThePeriod() {
        assertTrue(set(listOf(p("a", "2027-01-01", "2027-01-01")), "2027-01-01", null).periods.isEmpty())
    }

    @Test fun markingTheGapDayJoinsTwoPeriods() {
        val e = set(listOf(p("a", "2027-01-01", "2027-01-03"), p("b", "2027-01-05", "2027-01-07")), "2027-01-04", DailyFlow.MEDIUM)
        assertEquals(listOf("2027-01-01" to "2027-01-07"), spans(e))
    }

    @Test fun isolatedDayStartsANewOneDayPeriod() {
        val e = set(listOf(p("a", "2027-01-01", "2027-01-05")), "2027-01-15", DailyFlow.HEAVY)
        assertEquals(listOf("2027-01-01" to "2027-01-05", "2027-01-15" to "2027-01-15"), spans(e))
        assertEquals(DailyFlow.HEAVY.name, e.periods[1].flow)
    }

    @Test fun editingFlowOnAPeriodDayKeepsThePeriodLength() {
        val e = set(listOf(p("a", "2027-01-01", "2027-01-05")), "2027-01-03", DailyFlow.HEAVY)
        assertEquals(listOf("2027-01-01" to "2027-01-05"), spans(e))
        assertEquals("HEAVY", e.periods.single().dailyFlow["2027-01-03"])
    }

    @Test fun futureDaysAndNonPeriodNoneAreRejected() {
        assertEquals(PeriodDays.DayEditError.FUTURE_DAY, set(emptyList(), "2027-01-21", DailyFlow.LIGHT).error)
        assertEquals(PeriodDays.DayEditError.NEEDS_FLOW, set(emptyList(), "2027-01-10", DailyFlow.NONE).error)
        assertNull(set(emptyList(), "2027-01-10", null).error)
    }

    // ---- one rule for an open (started, not ended) period ----
    @Test fun anOpenPeriodCoversTheUsualLengthNotFourteenDays() {
        val open = p("o", "2027-01-15", null)
        assertEquals(d("2027-01-15")..d("2027-01-19"), PeriodDays.bounds(open, 5))
        // The cycle engine uses the same rule: five 5-day periods make the usual length 5.
        val history = (0..4).map { i -> d("2026-08-01").plusDays(30L * i).let { p("h$i", it.toString(), it.plusDays(4).toString()) } }
        val engine = CycleEngine(history + open)
        assertEquals(5, engine.stats.avgPeriod)
        assertNotNull(engine.periodOn(d("2027-01-19"))); assertNull(engine.periodOn(d("2027-01-20")))
    }

    @Test fun recordingFlowLaterInAnOpenPeriodExtendsItAndKeepsItOpen() {
        val e = set(listOf(p("o", "2027-01-12", null)), "2027-01-18", DailyFlow.LIGHT)   // day 7, usual length 5
        assertNull(e.error)
        val o = e.periods.single()
        assertNull(o.end)
        assertEquals(d("2027-01-12")..d("2027-01-18"), PeriodDays.bounds(o, 5))
    }

    @Test fun periodEndedCanShortenOrLengthen() {
        val open = p("o", "2027-01-10", null)
        assertEquals("2027-01-13", PeriodDays.endedOn(listOf(open), d("2027-01-13"))!!.end)
        val closed = p("c", "2027-01-10", "2027-01-14")
        assertEquals("2027-01-17", PeriodDays.endedOn(listOf(closed), d("2027-01-17"))!!.end)
        assertEquals("2027-01-12", PeriodDays.endedOn(listOf(closed), d("2027-01-12"))!!.end)
        assertNull(PeriodDays.endedOn(listOf(closed), d("2027-01-24")))   // more than 14 days after the start
        assertNull(PeriodDays.endedOn(emptyList(), d("2027-01-12")))
    }

    @Test fun anOpenPeriodCanBeShortenedFromTheMiddle() {
        val e = set(listOf(p("a", "2027-01-17", null)), "2027-01-19", null)   // open period running 17..20
        assertEquals(listOf("2027-01-17" to "2027-01-18", "2027-01-20" to null), spans(e))
    }

    // ---- validation before saving (was FloralisRepository.validatePeriod) ----
    @Test fun aNewStartInsideAPeriodInProgressIsRejected() {
        val open = p("o", "2027-01-10", null)
        assertEquals(PeriodProblem.AlreadyInProgress(d("2027-01-10")), PeriodValidation.validate(p("n", "2027-01-16", null), listOf(open)))
        assertNull(PeriodValidation.validate(p("n", "2027-02-08", null), listOf(open)))
    }

    @Test fun overlapsAndBadDatesAreRejected() {
        val closed = p("c", "2027-01-10", "2027-01-14")
        assertEquals(PeriodProblem.Overlaps(d("2027-01-10")), PeriodValidation.validate(p("n", "2027-01-13", "2027-01-18"), listOf(closed)))
        assertEquals(PeriodProblem.Overlaps(d("2027-01-10")), PeriodValidation.validate(p("n", "2027-01-05", "2027-01-10"), listOf(closed)))
        assertNull(PeriodValidation.validate(p("n", "2027-01-15", "2027-01-18"), listOf(closed)))
        assertEquals(PeriodProblem.InvalidStart, PeriodValidation.validate(p("n", "nope", null), emptyList()))
        assertEquals(PeriodProblem.InvalidEnd, PeriodValidation.validate(p("n", "2027-01-15", "nope"), emptyList()))
        assertEquals(PeriodProblem.EndBeforeStart, PeriodValidation.validate(p("n", "2027-01-15", "2027-01-10"), emptyList()))
    }

    @Test fun editingAPeriodDoesNotConflictWithItself() {
        val closed = p("c", "2027-01-10", "2027-01-14")
        assertNull(PeriodValidation.validate(closed.copy(end = "2027-01-16"), listOf(closed)))
    }
}
