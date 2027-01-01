package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.PeriodRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class PeriodNextDayTest {
    private val today = LocalDate.of(2027, 1, 20)

    private fun period(start: String, end: String?) = PeriodRecord(id = "p", start = start, end = end)

    @Test
    fun theNextDayIsTheDayAfterTheEnd() {
        assertEquals(LocalDate.of(2027, 1, 8), PeriodDays.nextDayToAdd(period("2027-01-03", "2027-01-07"), today))
    }

    @Test
    fun noNextDayWhenItHasNotArrived() {
        assertNull(PeriodDays.nextDayToAdd(period("2027-01-15", "2027-01-20"), today))
    }

    @Test
    fun noNextDayForAPeriodStillInProgress() {
        assertNull(PeriodDays.nextDayToAdd(period("2027-01-15", null), today))
    }

    @Test
    fun addingTheNextDayWithAFlowExtendsThePeriod() {
        val periods = listOf(period("2027-01-03", "2027-01-07"))
        val next = PeriodDays.nextDayToAdd(periods[0], today)!!
        val edit = PeriodDays.setDay(periods, next, DailyFlow.LIGHT, today, openDays = 5) { "new" }
        assertNull(edit.error)
        assertEquals(1, edit.periods.size)
        assertEquals("2027-01-08", edit.periods[0].end)
        assertEquals(DailyFlow.LIGHT, PeriodDays.flowOn(edit.periods[0], next))
    }

    @Test
    fun noneIsNotAcceptedAsTheFlowOfAnAddedDay() {
        val periods = listOf(period("2027-01-03", "2027-01-07"))
        val edit = PeriodDays.setDay(periods, LocalDate.of(2027, 1, 8), DailyFlow.NONE, today, openDays = 5) { "new" }
        assertEquals(PeriodDays.DayEditError.NEEDS_FLOW, edit.error)
    }
}
