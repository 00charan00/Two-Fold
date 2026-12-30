package com.twofold.app.domain.model

import java.time.Instant

enum class ReminderScope(val key: String) {
    /** Visible to and editable by its owner only. */
    PERSONAL("personal"),

    /** Visible to and editable by both partners. */
    SHARED("shared"),
    ;

    companion object {
        fun fromKey(key: String?): ReminderScope? = entries.firstOrNull { it.key == key }
    }
}

enum class RecurrenceUnit { NONE, DAY, WEEK, MONTH }

/** "Every [interval] [unit]s". Daily = DAY×1, weekly = WEEK×1, monthly = MONTH×1; anything else is custom. */
data class Recurrence(val unit: RecurrenceUnit = RecurrenceUnit.NONE, val interval: Int = 1) {
    val isRecurring: Boolean get() = unit != RecurrenceUnit.NONE

    companion object {
        val NONE = Recurrence()
        val DAILY = Recurrence(RecurrenceUnit.DAY, 1)
        val WEEKLY = Recurrence(RecurrenceUnit.WEEK, 1)
        val MONTHLY = Recurrence(RecurrenceUnit.MONTH, 1)
    }
}

data class Reminder(
    val id: String,
    val scope: ReminderScope,
    val ownerUid: String,
    val title: String,
    val description: String,
    /** When it is due (a UTC instant; shown in the device's time zone). */
    val dueAt: Instant,
    /** The first due date of a recurring reminder; later occurrences are computed from it so months do not drift. */
    val anchorAt: Instant,
    val recurrence: Recurrence,
    /** Notify this many minutes before [dueAt]. */
    val remindBeforeMinutes: Int,
    val completed: Boolean,
    val completedAt: Instant?,
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** True while this device holds a change the server has not confirmed yet. */
    val pendingSync: Boolean,
)

/** The user-editable part of a reminder. */
data class ReminderEdit(
    val title: String,
    val description: String = "",
    val dueAt: Instant,
    val recurrence: Recurrence = Recurrence.NONE,
    val remindBeforeMinutes: Int = 0,
)

data class ReminderDraft(val scope: ReminderScope, val edit: ReminderEdit)

enum class ReminderValidationError {
    TitleEmpty,
    TitleTooLong,
    DescriptionTooLong,
    RemindBeforeOutOfRange,
    IntervalOutOfRange,
}

object ReminderValidation {
    const val MAX_TITLE = 120
    const val MAX_DESCRIPTION = 1000
    const val MAX_REMIND_BEFORE_MINUTES = 7 * 24 * 60
    const val MAX_INTERVAL = 365

    /** Mirrors the limits in `firestore.rules` (validReminder). */
    fun validate(edit: ReminderEdit): ReminderValidationError? {
        val title = edit.title.trim()
        return when {
            title.isEmpty() -> ReminderValidationError.TitleEmpty
            title.length > MAX_TITLE -> ReminderValidationError.TitleTooLong
            edit.description.trim().length > MAX_DESCRIPTION -> ReminderValidationError.DescriptionTooLong
            edit.remindBeforeMinutes !in 0..MAX_REMIND_BEFORE_MINUTES -> ReminderValidationError.RemindBeforeOutOfRange
            edit.recurrence.isRecurring && edit.recurrence.interval !in 1..MAX_INTERVAL ->
                ReminderValidationError.IntervalOutOfRange
            else -> null
        }
    }

    /** Trims text and normalises "not recurring" to interval 1, ready to be stored. */
    fun normalize(edit: ReminderEdit): ReminderEdit = edit.copy(
        title = edit.title.trim(),
        description = edit.description.trim(),
        recurrence = if (edit.recurrence.isRecurring) edit.recurrence else Recurrence.NONE,
    )
}

sealed class ReminderException(message: String) : Exception(message) {
    class NoActiveSpace : ReminderException("No active couple space")
    class NotFound : ReminderException("Reminder not found")

    /** A "just me" reminder of the other partner: visible, but only its owner can change it. */
    class NotYours : ReminderException("Only the owner can change this reminder")
    class Invalid(val error: ReminderValidationError) : ReminderException("Invalid reminder: $error")
}
