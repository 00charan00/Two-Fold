package com.twofold.app.domain

import com.twofold.app.domain.model.Reminder
import com.twofold.app.domain.model.ReminderScope
import java.time.Instant
import java.time.ZoneId

enum class ReminderScopeFilter { ALL, SHARED, MINE }

/** Upcoming reminders split for display. Each list is ordered soonest first. */
data class ReminderSections(
    val overdue: List<Reminder>,
    val today: List<Reminder>,
    val later: List<Reminder>,
) {
    val isEmpty: Boolean get() = overdue.isEmpty() && today.isEmpty() && later.isEmpty()
}

object ReminderQueries {

    /**
     * The reminders this person gets alerts for: shared ones and their own "just me" ones. The other partner's "just me"
     * reminders are visible in the app but never ring on this phone. With no known person, only shared ones count.
     */
    fun alertable(reminders: List<Reminder>, me: String?): List<Reminder> =
        reminders.filter { it.scope == ReminderScope.SHARED || (me != null && it.ownerUid == me) }
    /** "Mine" = personal reminders (the data layer only ever contains my own personal ones). */
    fun filter(reminders: List<Reminder>, filter: ReminderScopeFilter): List<Reminder> = when (filter) {
        ReminderScopeFilter.ALL -> reminders
        ReminderScopeFilter.SHARED -> reminders.filter { it.scope == ReminderScope.SHARED }
        ReminderScopeFilter.MINE -> reminders.filter { it.scope == ReminderScope.PERSONAL }
    }

    /** Not-yet-completed reminders grouped as overdue / due later today / after today. */
    fun sections(reminders: List<Reminder>, now: Instant, zone: ZoneId): ReminderSections {
        val today = now.atZone(zone).toLocalDate()
        val open = reminders.filter { !it.completed }.sortedWith(compareBy<Reminder> { it.dueAt }.thenBy { it.id })
        val (overdue, notOverdue) = open.partition { it.dueAt.isBefore(now) }
        val (dueToday, later) = notOverdue.partition { it.dueAt.atZone(zone).toLocalDate() == today }
        return ReminderSections(overdue, dueToday, later)
    }

    /** Completed reminders, most recently completed first. */
    fun completed(reminders: List<Reminder>): List<Reminder> =
        reminders.filter { it.completed }
            .sortedWith(compareByDescending<Reminder> { it.completedAt ?: it.updatedAt }.thenBy { it.id })
}
