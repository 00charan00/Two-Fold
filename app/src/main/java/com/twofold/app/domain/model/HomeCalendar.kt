package com.twofold.app.domain.model

import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Which part of the app a calendar entry comes from. The order here is the order entries are listed within a day. */
enum class CalendarSource { HOLIDAY, LEAVE, TRIP, PLAN, REMINDER, BUCKET, PLACE, WATCH, SUBSCRIPTION, DATE }

/** Whose entry it is, which decides its colour: shared = rose, mine = blush, partner's = lavender. */
enum class CalendarOwner { SHARED, MINE, PARTNER }

/** One thing to show on one day. A trip or a leave that lasts several days gives one entry per day. */
data class CalendarEvent(
    val date: LocalDate,
    val source: CalendarSource,
    val owner: CalendarOwner,
    val title: String,
    /** Time of day when the entry has one (a reminder, a plan), otherwise null. */
    val time: LocalTime? = null,
    /** Only for [CalendarSource.LEAVE]: the screen turns this (and [title], the custom name) into words. */
    val leaveKind: LeaveKind? = null,
)

/** Which entries to show. An empty set of sources or owners shows nothing, so the screen always starts with everything on. */
data class HomeCalendarFilter(
    val sources: Set<CalendarSource> = CalendarSource.entries.toSet(),
    val owners: Set<CalendarOwner> = CalendarOwner.entries.toSet(),
) {
    val isActive: Boolean get() = sources.size != CalendarSource.entries.size || owners.size != CalendarOwner.entries.size

    fun matches(event: CalendarEvent): Boolean = event.source in sources && event.owner in owners

    fun toggle(source: CalendarSource): HomeCalendarFilter =
        copy(sources = if (source in sources) sources - source else sources + source)

    fun toggle(owner: CalendarOwner): HomeCalendarFilter =
        copy(owners = if (owner in owners) owners - owner else owners + owner)
}

/** Everything the calendar draws from, taken from the live data of every module. */
data class CalendarInputs(
    val meUid: String?,
    val reminders: List<Reminder> = emptyList(),
    val bucket: List<BucketItem> = emptyList(),
    val trips: List<Trip> = emptyList(),
    val plans: List<ItineraryItem> = emptyList(),
    val places: List<Place> = emptyList(),
    val watch: List<WatchItem> = emptyList(),
    val subscriptions: List<Subscription> = emptyList(),
    val holidays: List<Holiday> = emptyList(),
    val leaves: List<Leave> = emptyList(),
    val dates: List<ImportantDate> = emptyList(),
)

object HomeCalendarLogic {
    /**
     * Every entry that falls on a day from [from] to [to] (both included), in day order and, within a day, in
     * [CalendarSource] order then by time then by title. Finished things are left out (a done reminder or bucket item,
     * a cancelled trip, a paused or cancelled subscription), because the calendar is for what is still ahead; a place
     * already visited and a title already watched are kept, on the day they happened.
     */
    fun events(inputs: CalendarInputs, from: LocalDate, to: LocalDate, zone: ZoneId): List<CalendarEvent> {
        if (to.isBefore(from)) return emptyList()
        val me = inputs.meUid
        val out = ArrayList<CalendarEvent>()

        fun inRange(date: LocalDate) = !date.isBefore(from) && !date.isAfter(to)

        fun owned(scopeIsShared: Boolean, ownerUid: String) = when {
            scopeIsShared -> CalendarOwner.SHARED
            ownerUid == me -> CalendarOwner.MINE
            else -> CalendarOwner.PARTNER
        }

        inputs.reminders.filter { !it.completed }.forEach { r ->
            val local = r.dueAt.atZone(zone)
            if (inRange(local.toLocalDate())) {
                out += CalendarEvent(local.toLocalDate(), CalendarSource.REMINDER, owned(r.scope == ReminderScope.SHARED, r.ownerUid), r.title, local.toLocalTime())
            }
        }
        inputs.bucket.filter { !it.completed }.forEach { b ->
            val date = b.targetDate ?: return@forEach
            if (inRange(date)) out += CalendarEvent(date, CalendarSource.BUCKET, owned(b.scope == ItemScope.SHARED, b.ownerUid), b.title)
        }
        inputs.trips.filter { it.status != TripStatus.CANCELLED }.forEach { t ->
            eachDay(maxOf(t.startDate, from), minOf(t.endDate, to)) { day ->
                out += CalendarEvent(day, CalendarSource.TRIP, CalendarOwner.SHARED, t.name)
            }
        }
        val liveTrips = inputs.trips.filter { it.status != TripStatus.CANCELLED }.mapTo(HashSet()) { it.id }
        inputs.plans.filter { it.tripId in liveTrips && inRange(it.date) }.forEach { p ->
            out += CalendarEvent(p.date, CalendarSource.PLAN, CalendarOwner.SHARED, p.title, p.time)
        }
        inputs.places.forEach { p ->
            val date = if (p.status == PlaceStatus.VISITED) p.visitedOn else p.plannedOn
            if (date != null && inRange(date)) out += CalendarEvent(date, CalendarSource.PLACE, owned(p.scope == ItemScope.SHARED, p.ownerUid), p.name)
        }
        inputs.watch.forEach { w ->
            val date = w.watchedOn
            if (date != null && inRange(date)) out += CalendarEvent(date, CalendarSource.WATCH, owned(w.scope == ItemScope.SHARED, w.ownerUid), w.title)
        }
        inputs.subscriptions.filter { it.status == SubscriptionStatus.ACTIVE }.forEach { s ->
            if (inRange(s.nextBilling)) out += CalendarEvent(s.nextBilling, CalendarSource.SUBSCRIPTION, CalendarOwner.SHARED, s.name)
        }
        inputs.holidays.filter { inRange(it.date) }.forEach { h ->
            out += CalendarEvent(h.date, CalendarSource.HOLIDAY, CalendarOwner.SHARED, h.name)
        }
        ImportantDates.occurrencesBetween(inputs.dates, from, to).forEach { (item, day) ->
            out += CalendarEvent(day, CalendarSource.DATE, CalendarOwner.SHARED, item.title)
        }
        inputs.leaves.forEach { l ->
            val owner = if (l.uid == me) CalendarOwner.MINE else CalendarOwner.PARTNER
            eachDay(maxOf(l.startDate, from), minOf(l.endDate, to)) { day ->
                out += CalendarEvent(day, CalendarSource.LEAVE, owner, l.typeName, leaveKind = l.kind)
            }
        }

        return out.sortedWith(
            compareBy<CalendarEvent> { it.date }
                .thenBy { it.source.ordinal }
                .thenBy { it.time ?: LocalTime.MIN }
                .thenBy { it.title.lowercase() },
        )
    }

    /** The entries of [events] that pass [filter], grouped by day. */
    fun byDay(events: List<CalendarEvent>, filter: HomeCalendarFilter): Map<LocalDate, List<CalendarEvent>> =
        events.filter(filter::matches).groupBy { it.date }

    private inline fun eachDay(start: LocalDate, end: LocalDate, action: (LocalDate) -> Unit) {
        var day = start
        while (!day.isAfter(end)) {
            action(day)
            day = day.plusDays(1)
        }
    }
}
