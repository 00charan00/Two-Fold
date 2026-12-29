package com.twofold.app.feature.reminders

import com.twofold.app.domain.model.Recurrence
import com.twofold.app.domain.model.RecurrenceUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RepeatFormTest {
    @Test
    fun presets_mapToTheirRecurrence() {
        assertEquals(Recurrence.NONE, RepeatForm(RepeatChoice.NONE).toRecurrence())
        assertEquals(Recurrence.DAILY, RepeatForm(RepeatChoice.DAILY).toRecurrence())
        assertEquals(Recurrence.WEEKLY, RepeatForm(RepeatChoice.WEEKLY).toRecurrence())
        assertEquals(Recurrence.MONTHLY, RepeatForm(RepeatChoice.MONTHLY).toRecurrence())
    }

    @Test
    fun custom_usesIntervalAndUnit() {
        assertEquals(
            Recurrence(RecurrenceUnit.WEEK, 3),
            RepeatForm(RepeatChoice.CUSTOM, " 3 ", RecurrenceUnit.WEEK).toRecurrence(),
        )
    }

    @Test
    fun custom_withNonNumericInterval_isNull() {
        assertNull(RepeatForm(RepeatChoice.CUSTOM, "abc").toRecurrence())
        assertNull(RepeatForm(RepeatChoice.CUSTOM, "").toRecurrence())
        assertNull(RepeatForm(RepeatChoice.CUSTOM, "1.5").toRecurrence())
    }

    @Test
    fun roundTrip_isStable() {
        listOf(
            Recurrence.NONE, Recurrence.DAILY, Recurrence.WEEKLY, Recurrence.MONTHLY,
            Recurrence(RecurrenceUnit.DAY, 2), Recurrence(RecurrenceUnit.MONTH, 6), Recurrence(RecurrenceUnit.WEEK, 2),
        ).forEach { assertEquals(it, it.toRepeatForm().toRecurrence()) }
    }

    @Test
    fun everyOneUnit_isShownAsThePreset_notCustom() {
        assertEquals(RepeatChoice.DAILY, Recurrence(RecurrenceUnit.DAY, 1).toRepeatForm().choice)
        assertEquals(RepeatChoice.CUSTOM, Recurrence(RecurrenceUnit.DAY, 2).toRepeatForm().choice)
    }
}
