package com.twofold.app.domain

import com.twofold.app.domain.model.Recurrence
import com.twofold.app.domain.model.RecurrenceUnit
import com.twofold.app.domain.model.ReminderEdit
import com.twofold.app.domain.model.ReminderValidation
import com.twofold.app.domain.model.ReminderValidationError
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class ReminderValidationTest {
    private val due = Instant.parse("2027-01-01T09:00:00Z")
    private fun edit(
        title: String = "Pay rent",
        description: String = "",
        remind: Int = 0,
        recurrence: Recurrence = Recurrence.NONE,
    ) = ReminderEdit(title, description, due, recurrence, remind)

    @Test
    fun validEdit_hasNoError() = assertNull(ReminderValidation.validate(edit()))

    @Test
    fun blankTitle_isRejected() {
        assertEquals(ReminderValidationError.TitleEmpty, ReminderValidation.validate(edit(title = "   ")))
    }

    @Test
    fun titleLimit_isMeasuredAfterTrimming() {
        assertNull(ReminderValidation.validate(edit(title = " " + "x".repeat(120) + " ")))
        assertEquals(ReminderValidationError.TitleTooLong, ReminderValidation.validate(edit(title = "x".repeat(121))))
    }

    @Test
    fun descriptionLimit() {
        assertNull(ReminderValidation.validate(edit(description = "x".repeat(1000))))
        assertEquals(
            ReminderValidationError.DescriptionTooLong,
            ReminderValidation.validate(edit(description = "x".repeat(1001))),
        )
    }

    @Test
    fun remindBefore_mustBeBetweenZeroAndOneWeek() {
        assertNull(ReminderValidation.validate(edit(remind = 0)))
        assertNull(ReminderValidation.validate(edit(remind = 10_080)))
        assertEquals(ReminderValidationError.RemindBeforeOutOfRange, ReminderValidation.validate(edit(remind = -1)))
        assertEquals(ReminderValidationError.RemindBeforeOutOfRange, ReminderValidation.validate(edit(remind = 10_081)))
    }

    @Test
    fun recurrenceInterval_mustBeBetween1And365_butOnlyWhenRecurring() {
        assertNull(ReminderValidation.validate(edit(recurrence = Recurrence(RecurrenceUnit.DAY, 365))))
        assertEquals(
            ReminderValidationError.IntervalOutOfRange,
            ReminderValidation.validate(edit(recurrence = Recurrence(RecurrenceUnit.WEEK, 0))),
        )
        assertEquals(
            ReminderValidationError.IntervalOutOfRange,
            ReminderValidation.validate(edit(recurrence = Recurrence(RecurrenceUnit.MONTH, 366))),
        )
        // The interval is irrelevant for a non-recurring reminder.
        assertNull(ReminderValidation.validate(edit(recurrence = Recurrence(RecurrenceUnit.NONE, 0))))
    }

    @Test
    fun normalize_trimsTextAndResetsNonRecurringInterval() {
        val normalized = ReminderValidation.normalize(
            edit(title = "  Call mum ", description = " hi ", recurrence = Recurrence(RecurrenceUnit.NONE, 7)),
        )
        assertEquals("Call mum", normalized.title)
        assertEquals("hi", normalized.description)
        assertEquals(Recurrence.NONE, normalized.recurrence)
    }
}
