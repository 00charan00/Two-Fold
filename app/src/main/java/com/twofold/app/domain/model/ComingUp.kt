package com.twofold.app.domain.model

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** What a "Coming up" line is about. The order is the order within one day. */
enum class ComingUpKind { REMINDER, SPECIAL_DAY, TRIP, RENEWAL, LEAVE }

/** One line of the Home "Coming up" list. The screen writes the words; [title] is the item's own name. */
data class ComingUpItem(
    val date: LocalDate,
    val kind: ComingUpKind,
    val title: String,
    val time: LocalTime? = null,
    /** A reminder that was due before today and is still open. It is listed first, on today's date. */
    val overdue: Boolean = false,
    /** A trip or leave that has already started and is still running. */
    val ongoing: Boolean = false,
    /** True for leave that belongs to my partner. */
    val partners: Boolean = false,
    val leaveKind: LeaveKind? = null,
)

/** Merges what is coming up in every module into one short list, soonest first. Pure, so it is tested without Android. */
object ComingUpLogic {
    const val DAYS = 14
    const val LIMIT = 8

    fun build(
        reminders: List<Reminder>,
        dates: List<ImportantDate>,
        trips: List<Trip>,
        subscriptions: List<Subscription>,
        leaves: List<Leave>,
        meUid: String?,
        today: LocalDate,
        zone: ZoneId,
        days: Int = DAYS,
        limit: Int = LIMIT,
    ): List<ComingUpItem> {
        val last = today.plusDays(days.toLong())
        val out = ArrayList<ComingUpItem>()

        reminders.filter { !it.completed }.forEach { r ->
            val local = r.dueAt.atZone(zone)
            val day = local.toLocalDate()
            when {
                day.isBefore(today) -> out += ComingUpItem(today, ComingUpKind.REMINDER, r.title, local.toLocalTime(), overdue = true)
                !day.isAfter(last) -> out += ComingUpItem(day, ComingUpKind.REMINDER, r.title, local.toLocalTime())
            }
        }
        ImportantDates.occurrencesBetween(dates, today, last).forEach { (item, day) ->
            out += ComingUpItem(day, ComingUpKind.SPECIAL_DAY, item.title)
        }
        trips.filter { it.status != TripStatus.CANCELLED && !it.endDate.isBefore(today) }.forEach { t ->
            when {
                t.startDate.isAfter(last) -> Unit
                t.startDate.isBefore(today) -> out += ComingUpItem(today, ComingUpKind.TRIP, t.name, ongoing = true)
                else -> out += ComingUpItem(t.startDate, ComingUpKind.TRIP, t.name)
            }
        }
        subscriptions.filter { it.status == SubscriptionStatus.ACTIVE && !it.nextBilling.isBefore(today) && !it.nextBilling.isAfter(last) }
            .forEach { out += ComingUpItem(it.nextBilling, ComingUpKind.RENEWAL, it.name) }
        leaves.filter { !it.endDate.isBefore(today) }.forEach { l ->
            val partners = l.uid != meUid
            when {
                l.startDate.isAfter(last) -> Unit
                l.startDate.isBefore(today) ->
                    out += ComingUpItem(today, ComingUpKind.LEAVE, l.typeName, ongoing = true, partners = partners, leaveKind = l.kind)
                else -> out += ComingUpItem(l.startDate, ComingUpKind.LEAVE, l.typeName, partners = partners, leaveKind = l.kind)
            }
        }

        return out.sortedWith(
            compareBy<ComingUpItem> { !it.overdue }
                .thenBy { it.date }
                .thenBy { it.kind.ordinal }
                .thenBy { it.time ?: LocalTime.MIN }
                .thenBy { it.title.lowercase() },
        ).take(limit)
    }
}
