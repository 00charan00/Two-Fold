package com.twofold.app.feature.reminders

import com.twofold.app.domain.model.Recurrence
import com.twofold.app.domain.model.RecurrenceUnit

enum class RepeatChoice { NONE, DAILY, WEEKLY, MONTHLY, CUSTOM }

/** How the "Repeat" part of the reminder form is edited. */
data class RepeatForm(
    val choice: RepeatChoice = RepeatChoice.NONE,
    /** Raw text of the custom interval field. */
    val customInterval: String = "1",
    val customUnit: RecurrenceUnit = RecurrenceUnit.DAY,
)

/** Null means the custom interval is not a whole number. Range checks are left to ReminderValidation. */
fun RepeatForm.toRecurrence(): Recurrence? = when (choice) {
    RepeatChoice.NONE -> Recurrence.NONE
    RepeatChoice.DAILY -> Recurrence.DAILY
    RepeatChoice.WEEKLY -> Recurrence.WEEKLY
    RepeatChoice.MONTHLY -> Recurrence.MONTHLY
    RepeatChoice.CUSTOM -> customInterval.trim().toIntOrNull()?.let {
        Recurrence(customUnit.takeIf { unit -> unit != RecurrenceUnit.NONE } ?: RecurrenceUnit.DAY, it)
    }
}

fun Recurrence.toRepeatForm(): RepeatForm = when {
    !isRecurring -> RepeatForm()
    this == Recurrence.DAILY -> RepeatForm(RepeatChoice.DAILY)
    this == Recurrence.WEEKLY -> RepeatForm(RepeatChoice.WEEKLY)
    this == Recurrence.MONTHLY -> RepeatForm(RepeatChoice.MONTHLY)
    else -> RepeatForm(RepeatChoice.CUSTOM, interval.toString(), unit)
}
