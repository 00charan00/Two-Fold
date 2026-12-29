package com.twofold.app.domain

import com.twofold.app.domain.model.Recurrence
import com.twofold.app.domain.model.RecurrenceUnit
import com.twofold.app.domain.model.Reminder
import com.twofold.app.domain.model.ReminderScope
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderAlarmPlannerTest {
    private val zone = ZoneId.of("UTC")
    private fun at(text: String): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()
    private val now = at("2027-01-10T12:00")

    private fun reminder(
        due: String,
        before: Int = 0,
        recurrence: Recurrence = Recurrence.NONE,
        completed: Boolean = false,
        anchor: String = due,
    ) = Reminder(
        id = "r", scope = ReminderScope.SHARED, ownerUid = "a", title = "t", description = "", dueAt = at(due),
        anchorAt = at(anchor), recurrence = recurrence, remindBeforeMinutes = before, completed = completed,
        completedAt = null, createdBy = "a", createdAt = at("2027-01-01T00:00"), updatedAt = at("2027-01-01T00:00"),
        pendingSync = false,
    )

    private fun plan(r: Reminder, lastNotified: String? = null) =
        ReminderAlarmPlanner.plan(r, now, zone, lastNotified?.let(::at))

    @Test
    fun aFutureReminder_isArmedAtItsDueTime() {
        assertEquals(AlarmPlan.ArmAt(at("2027-01-11T09:00")), plan(reminder("2027-01-11T09:00")))
    }

    @Test
    fun remindBefore_movesTheTriggerEarlier() {
        assertEquals(AlarmPlan.ArmAt(at("2027-01-11T08:45")), plan(reminder("2027-01-11T09:00", before = 15)))
        assertEquals(AlarmPlan.ArmAt(at("2027-01-11T09:00")), plan(reminder("2027-01-12T09:00", before = 1440)))
    }

    @Test
    fun remindBefore_whoseTimeAlreadyPassedRecently_isShownNow() {
        // Due tomorrow 09:00 with "1 day before" means today 09:00, which was 3 hours ago.
        assertEquals(
            AlarmPlan.FireNow(at("2027-01-10T09:00")),
            plan(reminder("2027-01-11T09:00", before = 1440)),
        )
    }

    @Test
    fun aCompletedReminder_isNeverScheduled() {
        assertEquals(AlarmPlan.None, plan(reminder("2027-01-11T09:00", completed = true)))
    }

    @Test
    fun aRecentlyMissedTrigger_isShownOnce() {
        assertEquals(AlarmPlan.FireNow(at("2027-01-10T09:00")), plan(reminder("2027-01-10T09:00")))
    }

    @Test
    fun aTriggerThatWasAlreadyShown_isNotShownAgain() {
        assertEquals(AlarmPlan.None, plan(reminder("2027-01-10T09:00"), lastNotified = "2027-01-10T09:00"))
    }

    @Test
    fun aTriggerMissedLongAgo_isDropped() {
        assertEquals(AlarmPlan.None, plan(reminder("2027-01-09T09:00")))
        // Just outside the 12-hour grace period (now = 12:00; trigger 23:59 the previous day = 12h01m ago).
        assertEquals(AlarmPlan.None, plan(reminder("2027-01-09T23:59")))
    }

    @Test
    fun aTriggerMissedJustInsideTheGracePeriod_isShown() {
        assertEquals(AlarmPlan.FireNow(at("2027-01-10T00:00")), plan(reminder("2027-01-10T00:00")))
    }

    @Test
    fun aRepeatingReminder_afterItsOccurrenceFired_isArmedForTheNextOne() {
        val daily = reminder("2027-01-10T09:00", recurrence = Recurrence.DAILY)
        assertEquals(AlarmPlan.ArmAt(at("2027-01-11T09:00")), plan(daily, lastNotified = "2027-01-10T09:00"))
    }

    @Test
    fun aRepeatingReminderThatWasNeverCompleted_keepsNotifyingFutureOccurrences() {
        // Due date is stale (5 days ago) because the user never ticked it off; it must still notify tomorrow.
        val stale = reminder("2027-01-05T09:00", recurrence = Recurrence.DAILY)
        assertEquals(AlarmPlan.ArmAt(at("2027-01-11T09:00")), plan(stale))
    }

    @Test
    fun repeatingReminderWithRemindBefore_armsTheOccurrenceMinusTheLeadTime() {
        val weekly = reminder("2027-01-04T09:00", before = 30, recurrence = Recurrence.WEEKLY)
        assertEquals(AlarmPlan.ArmAt(at("2027-01-11T08:30")), plan(weekly))
    }

    @Test
    fun monthlyReminder_usesTheAnchorSoItDoesNotDrift() {
        val monthly = reminder("2027-01-31T09:00", recurrence = Recurrence(RecurrenceUnit.MONTH, 1))

        // Just after the 31 Jan occurrence fired: the next is 28 Feb (a short month)...
        val afterJan = ReminderAlarmPlanner.plan(monthly, at("2027-01-31T09:00:30"), zone, at("2027-01-31T09:00"))
        assertEquals(AlarmPlan.ArmAt(at("2027-02-28T09:00")), afterJan)

        // ...and, with the due date still stale, after 28 Feb it is 31 Mar again (not 28 Mar).
        val afterFeb = ReminderAlarmPlanner.plan(monthly, at("2027-02-28T09:00:30"), zone, at("2027-02-28T09:00"))
        assertEquals(AlarmPlan.ArmAt(at("2027-03-31T09:00")), afterFeb)
    }

    @Test
    fun aOneTimeReminderThatAlreadyFired_hasNothingLeftToSchedule() {
        assertEquals(AlarmPlan.None, plan(reminder("2027-01-10T11:00"), lastNotified = "2027-01-10T11:00"))
    }
}
