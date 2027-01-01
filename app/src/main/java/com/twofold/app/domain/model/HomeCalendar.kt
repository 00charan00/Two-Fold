package com.twofold.app.domain.model

import com.twofold.app.domain.cycle.PeriodDays
import com.twofold.app.domain.health.MedicationSchedule
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Which part of the app a calendar entry comes from. The order here is the order entries are listed within a day. */
enum class CalendarSource { HOLIDAY, LEAVE, TRIP, PLAN, REMINDER, BUCKET, PLACE, WATCH, SUBSCRIPTION, DATE, PERIOD, MEDICATION, OFFICE }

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
    /** Only for [CalendarSource.OFFICE]: Office, Home or Off. [title] is then the person's name. */
    val officeKind: DayKind? = null,
    /** Only for [CalendarSource.DATE]: a birthday gets a cake, anything else a heart. */
    val dateKind: ImportantDateKind? = null,
    /** Only for [CalendarSource.MEDICATION]: what was recorded for that day's dose (null = nothing yet). */
    val dose: MedicationStatus? = null,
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
    /** Her logged periods (everyone may read them). */
    val periods: List<PeriodRecord> = emptyList(),
    /** True when I am the Girl (so the period days are mine), false when my partner is, null when not known (nothing is drawn). */
    val periodOwnerIsMe: Boolean? = null,
    val usualPeriodDays: Int = 5,
    /** An open period is drawn only up to today; later days are not yet known. */
    val today: LocalDate? = null,
    /** Office, Home and one-off Off days of both partners. */
    val board: OfficeBoard? = null,
    /** Both partners' medications, and what was recorded as taken or skipped. Everyone may read all of it. */
    val medications: List<Owned<Medication>> = emptyList(),
    val medicationLogs: List<Owned<MedicationLog>> = emptyList(),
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
        // A holiday belongs to the person who added it (you work at different offices), so it takes that person's colour.
        inputs.holidays.filter { inRange(it.date) }.forEach { h ->
            val owner = if (h.createdBy == me) CalendarOwner.MINE else CalendarOwner.PARTNER
            out += CalendarEvent(h.date, CalendarSource.HOLIDAY, owner, h.name)
        }
        ImportantDates.occurrencesBetween(inputs.dates, from, to).forEach { (item, day) ->
            // A person's own birthday belongs to that person (their colour); every other special day is shared.
            val birthdayOwner = me?.takeIf { item.kind == ImportantDateKind.BIRTHDAY && item.id.startsWith("birthday_") }?.let {
                if (item.id == birthdayDateId(it)) CalendarOwner.MINE else CalendarOwner.PARTNER
            }
            out += CalendarEvent(day, CalendarSource.DATE, birthdayOwner ?: CalendarOwner.SHARED, item.title, dateKind = item.kind)
        }

        // Medication: one entry on every day a dose is due, with what was recorded for it. (A daily medication therefore
        // shows on every day; the screen draws one capsule per person per day.)
        val doses = inputs.medicationLogs.associate { (it.value.medicationId to it.value.date) to it.value.status }
        inputs.medications.forEach { owned ->
            val med = owned.value
            val owner = if (owned.ownerUid == me) CalendarOwner.MINE else CalendarOwner.PARTNER
            val time = runCatching { LocalTime.parse(med.time) }.getOrNull()
            eachDay(from, to) { day ->
                if (MedicationSchedule.isDueOn(med.startDate, med.endDate, med.repeat, day)) {
                    out += CalendarEvent(day, CalendarSource.MEDICATION, owner, med.name, time, dose = doses[med.id to day.toString()])
                }
            }
        }
        inputs.leaves.forEach { l ->
            val owner = if (l.uid == me) CalendarOwner.MINE else CalendarOwner.PARTNER
            eachDay(maxOf(l.startDate, from), minOf(l.endDate, to)) { day ->
                out += CalendarEvent(day, CalendarSource.LEAVE, owner, l.typeName, leaveKind = l.kind)
            }
        }

        // Period days: a drop on every day of a logged period, in her colour. An open period stops at today.
        inputs.periodOwnerIsMe?.let { isMe ->
            val owner = if (isMe) CalendarOwner.MINE else CalendarOwner.PARTNER
            inputs.periods.forEach { p ->
                val bounds = PeriodDays.bounds(p, inputs.usualPeriodDays) ?: return@forEach
                val last = if (p.end == null && inputs.today != null) minOf(bounds.endInclusive, inputs.today) else bounds.endInclusive
                eachDay(maxOf(bounds.start, from), minOf(last, to)) { day ->
                    out += CalendarEvent(day, CalendarSource.PERIOD, owner, "")
                }
            }
        }

        // Office status: Office and Home from anyone's usual week, and a one-day Off. Usual days off (weekends), holidays
        // and leave are not repeated here: holidays and leave have their own entries.
        inputs.board?.let { board ->
            val people = listOf(
                Triple(board.meUid, board.meName.orEmpty(), CalendarOwner.MINE),
                Triple(board.partnerUid, board.partnerName.orEmpty(), CalendarOwner.PARTNER),
            )
            people.forEach { (uid, name, owner) ->
                if (uid == null) return@forEach
                eachDay(from, to) { day ->
                    val status = board.statusOf(uid, day)
                    val show = status.kind == DayKind.OFFICE || status.kind == DayKind.HOME ||
                        (status.kind == DayKind.OFF && status.source == DaySource.EXCEPTION)
                    if (show) out += CalendarEvent(day, CalendarSource.OFFICE, owner, name, officeKind = status.kind)
                }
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
