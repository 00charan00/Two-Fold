package com.twofold.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * A trip the couple is planning together. Trips are always shared: both partners can see and edit them.
 * Dates are calendar dates (no time of day, no time zone) so they can never shift to the neighbouring day.
 */
data class Trip(
    val id: String,
    val name: String,
    val destination: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val notes: String,
    /**
     * The status the couple chose. What is shown is [TripLogic.status], which also follows the dates (a planned trip
     * becomes ongoing, then completed, by itself). Trips saved before statuses existed read as [TripStatus.UPCOMING].
     */
    val status: TripStatus = TripStatus.UPCOMING,
    /** Who added it; shown as "Added by ...". */
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** True while this device holds a change the server has not confirmed yet. */
    val pendingSync: Boolean,
) {
    /** Number of days the trip covers, counting both the first and the last day. */
    val durationDays: Int get() = TripLogic.durationDays(startDate, endDate)
}

/** The user-editable part of a trip. */
data class TripEdit(
    val name: String,
    val destination: String,
    val startDate: LocalDate,
    val endDate: LocalDate,
    val notes: String = "",
    val status: TripStatus = TripStatus.PLANNING,
)

/**
 * Where a trip is in its life. The key is what is stored; never rename a key. The declaration order is the order the
 * trips list shows its sections in (see [TripLogic.ordered]).
 */
enum class TripStatus(val key: String) {
    ONGOING("ongoing"),
    UPCOMING("upcoming"),
    PLANNING("planning"),
    COMPLETED("completed"),
    CANCELLED("cancelled"),
    ;

    companion object {
        fun fromKey(key: String?): TripStatus? = entries.firstOrNull { it.key == key }
    }
}

enum class TripValidationError {
    NameEmpty,
    NameTooLong,
    DestinationEmpty,
    DestinationTooLong,
    NotesTooLong,
    EndBeforeStart,
    TooLong,
}

object TripValidation {
    const val MAX_NAME = 80
    const val MAX_DESTINATION = 80
    const val MAX_NOTES = 2000

    /**
     * A trip longer than this is almost certainly a typo in the year. App-side only: `firestore.rules` (validTrip)
     * enforces the other limits and `endDate >= startDate`, but cannot do date arithmetic.
     */
    const val MAX_DAYS = 366

    fun validate(edit: TripEdit): TripValidationError? = when {
        edit.name.trim().isEmpty() -> TripValidationError.NameEmpty
        edit.name.trim().length > MAX_NAME -> TripValidationError.NameTooLong
        edit.destination.trim().isEmpty() -> TripValidationError.DestinationEmpty
        edit.destination.trim().length > MAX_DESTINATION -> TripValidationError.DestinationTooLong
        edit.notes.trim().length > MAX_NOTES -> TripValidationError.NotesTooLong
        edit.endDate.isBefore(edit.startDate) -> TripValidationError.EndBeforeStart
        TripLogic.durationDays(edit.startDate, edit.endDate) > MAX_DAYS -> TripValidationError.TooLong
        else -> null
    }

    fun normalize(edit: TripEdit): TripEdit = edit.copy(
        name = edit.name.trim(),
        destination = edit.destination.trim(),
        notes = edit.notes.trim(),
    )
}

sealed class TripException(message: String) : Exception(message) {
    class NoActiveSpace : TripException("No active couple space")
    class NotFound : TripException("Trip not found")
    class Invalid(val error: TripValidationError) : TripException("Invalid trip: $error")
}

/** Pure functions about trips. "Today" is always passed in so they are testable and time-zone explicit. */
object TripLogic {
    /** Inclusive day count: a trip from the 3rd to the 3rd is 1 day, the 3rd to the 5th is 3 days. */
    fun durationDays(start: LocalDate, end: LocalDate): Int = (ChronoUnit.DAYS.between(start, end) + 1).toInt()

    /**
     * The status to show for [trip] on [today]. A cancelled trip stays cancelled. Otherwise the dates move a trip on by
     * themselves: once its last day has passed it is completed, and from its first day until then it is ongoing. Before
     * it starts it keeps the status the couple chose (planning or upcoming). A status chosen by hand ("completed" a
     * day early) is respected.
     */
    fun status(trip: Trip, today: LocalDate): TripStatus = when {
        trip.status == TripStatus.CANCELLED -> TripStatus.CANCELLED
        trip.status == TripStatus.COMPLETED || trip.endDate.isBefore(today) -> TripStatus.COMPLETED
        trip.status == TripStatus.ONGOING || !trip.startDate.isAfter(today) -> TripStatus.ONGOING
        else -> trip.status
    }

    /** Days from [today] until the trip starts. Negative once it has started. */
    fun daysUntilStart(trip: Trip, today: LocalDate): Int = ChronoUnit.DAYS.between(today, trip.startDate).toInt()

    /** Which day of the trip [today] is (1-based), or null when [today] is outside the trip. */
    fun dayNumber(trip: Trip, today: LocalDate): Int? =
        if (today.isBefore(trip.startDate) || today.isAfter(trip.endDate)) null else durationDays(trip.startDate, today)

    /**
     * The end date to use after the start date changes to [newStart]: unchanged unless it would now come before
     * the start, in which case it moves to the start (a one-day trip) so the form can never be left invalid.
     */
    fun endAfterStartChange(newStart: LocalDate, currentEnd: LocalDate): LocalDate =
        if (currentEnd.isBefore(newStart)) newStart else currentEnd

    /** Every calendar date the trip covers, in order. */
    fun days(trip: Trip): List<LocalDate> = (0 until trip.durationDays).map { trip.startDate.plusDays(it.toLong()) }

    /**
     * Ongoing trips first, then upcoming and planning ones (soonest first), then completed and cancelled ones (most
     * recent first). Ties fall back to name then id so the order is stable.
     */
    fun ordered(trips: List<Trip>, today: LocalDate): List<Trip> {
        val byName = compareBy<Trip>({ it.name.lowercase() }, { it.id })
        return trips.sortedWith(
            compareBy<Trip> { status(it, today).ordinal }
                .thenComparator { a, b ->
                    when (status(a, today)) {
                        TripStatus.ONGOING, TripStatus.UPCOMING, TripStatus.PLANNING -> a.startDate.compareTo(b.startDate)
                        TripStatus.COMPLETED, TripStatus.CANCELLED -> b.startDate.compareTo(a.startDate)
                    }
                }
                .then(byName),
        )
    }
}
