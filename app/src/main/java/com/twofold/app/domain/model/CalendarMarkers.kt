package com.twofold.app.domain.model

/**
 * What a small calendar icon stands for. The order is the order icons are drawn in a day cell, so what matters most comes
 * first. The screen turns each kind into an icon and a word (see `ui/components/CalendarMarkers.kt`); this file only decides
 * which icons a day gets, so it can be tested without Android.
 */
enum class MarkerKind {
    PERIOD, OFFICE, HOME, DAY_OFF, MEDICATION, LEAVE, HOLIDAY, TRIP, PLAN, REMINDER, BUCKET, PLACE, WATCH, RENEWAL, BIRTHDAY, SPECIAL,
}

/**
 * One icon in a day cell. [owner] decides its colour (his blue, her pink, shared half and half); it is ignored for
 * [MarkerKind.PERIOD], which is always the red drop. [ticked] is only used for medication: every dose of that person that day
 * was recorded as taken.
 */
data class DayMarker(val kind: MarkerKind, val owner: CalendarOwner, val ticked: Boolean = false)

/** Which marker an event is drawn with. */
fun CalendarEvent.markerKind(): MarkerKind = when (source) {
    CalendarSource.HOLIDAY -> MarkerKind.HOLIDAY
    CalendarSource.LEAVE -> MarkerKind.LEAVE
    CalendarSource.TRIP -> MarkerKind.TRIP
    CalendarSource.PLAN -> MarkerKind.PLAN
    CalendarSource.REMINDER -> MarkerKind.REMINDER
    CalendarSource.BUCKET -> MarkerKind.BUCKET
    CalendarSource.PLACE -> MarkerKind.PLACE
    CalendarSource.WATCH -> MarkerKind.WATCH
    CalendarSource.SUBSCRIPTION -> MarkerKind.RENEWAL
    CalendarSource.DATE -> if (dateKind == ImportantDateKind.BIRTHDAY) MarkerKind.BIRTHDAY else MarkerKind.SPECIAL
    CalendarSource.PERIOD -> MarkerKind.PERIOD
    CalendarSource.MEDICATION -> MarkerKind.MEDICATION
    CalendarSource.OFFICE -> when (officeKind) {
        DayKind.HOME -> MarkerKind.HOME
        DayKind.OFF -> MarkerKind.DAY_OFF
        else -> MarkerKind.OFFICE
    }
}

object CalendarMarkers {
    /**
     * The icons for one day: at most one per kind and person, so a daily medication or two reminders do not repeat. Most
     * important first, and for the same kind my icon before my partner's before a shared one.
     */
    fun markersFor(events: List<CalendarEvent>): List<DayMarker> {
        val groups = LinkedHashMap<Pair<MarkerKind, CalendarOwner>, MutableList<CalendarEvent>>()
        for (event in events) {
            val kind = event.markerKind()
            // The period drop has one look for everyone, so it never splits into two.
            val owner = if (kind == MarkerKind.PERIOD) CalendarOwner.SHARED else event.owner
            groups.getOrPut(kind to owner) { mutableListOf() } += event
        }
        return groups.map { (key, list) ->
            DayMarker(key.first, key.second, ticked = key.first == MarkerKind.MEDICATION && list.all { it.dose == MedicationStatus.TAKEN })
        }.sortedWith(compareBy<DayMarker> { it.kind.ordinal }.thenBy { ownerOrder(it.owner) })
    }

    private fun ownerOrder(owner: CalendarOwner) = when (owner) {
        CalendarOwner.MINE -> 0
        CalendarOwner.PARTNER -> 1
        CalendarOwner.SHARED -> 2
    }
}
