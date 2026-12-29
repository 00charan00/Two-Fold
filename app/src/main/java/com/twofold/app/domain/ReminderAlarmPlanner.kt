package com.twofold.app.domain

import com.twofold.app.domain.model.Reminder
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** What the device should do about one reminder's notification right now. */
sealed interface AlarmPlan {
    /** Nothing to schedule (completed, or a one-time reminder that already fired / is long past). */
    data object None : AlarmPlan

    /** Wake the device at [trigger] to show the notification. */
    data class ArmAt(val trigger: Instant) : AlarmPlan

    /** The notification time passed recently while the device could not show it (e.g. it was off). Show it now. */
    data class FireNow(val trigger: Instant) : AlarmPlan
}

/**
 * Decides when to notify. Pure function of the reminder, the clock and what this device already notified, so
 * it can be re-run at any time (app start, reboot, time-zone change, edits) without ever duplicating a notification.
 *
 * - The notification time is `dueAt − remindBefore`.
 * - A repeating reminder that is not completed keeps notifying at each future occurrence even if the user has not
 *   completed the current one (otherwise ignoring a daily reminder once would silence it for good).
 * - A trigger that was missed by up to [MISSED_GRACE] and was never shown is shown once, now.
 */
object ReminderAlarmPlanner {
    val MISSED_GRACE: Duration = Duration.ofHours(12)

    fun plan(reminder: Reminder, now: Instant, zone: ZoneId, lastNotifiedTrigger: Instant?): AlarmPlan {
        if (reminder.completed) return AlarmPlan.None
        val before = Duration.ofMinutes(reminder.remindBeforeMinutes.toLong())
        val trigger = reminder.dueAt.minus(before)

        if (trigger.isAfter(now)) return AlarmPlan.ArmAt(trigger)

        val missedRecently = Duration.between(trigger, now) <= MISSED_GRACE
        if (missedRecently && lastNotifiedTrigger != trigger) return AlarmPlan.FireNow(trigger)

        if (reminder.recurrence.isRecurring) {
            // Next occurrence whose notification time is still ahead: occurrence − before > now.
            val next = RecurrenceCalculator.nextAfter(reminder.anchorAt, reminder.recurrence, now.plus(before), zone)
                ?: return AlarmPlan.None
            return AlarmPlan.ArmAt(next.minus(before))
        }
        return AlarmPlan.None
    }
}
