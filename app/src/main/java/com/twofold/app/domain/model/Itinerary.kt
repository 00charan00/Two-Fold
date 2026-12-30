package com.twofold.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/**
 * One planned thing on one day of a trip ("Dinner at 8pm", "Visit the castle"). Shared by both partners like the
 * trip itself. [date] is a calendar date and [time] a wall-clock time of day, neither with a time zone, so a
 * 19:30 dinner stays 19:30 wherever the phone is.
 */
data class ItineraryItem(
    val id: String,
    val tripId: String,
    val date: LocalDate,
    /** Null for an all-day item with no particular time. */
    val time: LocalTime?,
    val title: String,
    val place: String,
    val notes: String,
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    /** True while this device holds a change the server has not confirmed yet. */
    val pendingSync: Boolean,
)

/** The user-editable part of an itinerary item. */
data class ItineraryEdit(
    val date: LocalDate,
    val time: LocalTime? = null,
    val title: String,
    val place: String = "",
    val notes: String = "",
)

enum class ItineraryValidationError {
    TitleEmpty,
    TitleTooLong,
    PlaceTooLong,
    NotesTooLong,
    DateOutsideTrip,
}

object ItineraryValidation {
    const val MAX_TITLE = 120
    const val MAX_PLACE = 120
    const val MAX_NOTES = 1000

    /**
     * Mirrors the limits in `firestore.rules` (validItineraryItem), plus the rule the security rules cannot
     * express cheaply: the day must be one of the trip's days.
     */
    fun validate(edit: ItineraryEdit, tripStart: LocalDate, tripEnd: LocalDate): ItineraryValidationError? = when {
        edit.title.trim().isEmpty() -> ItineraryValidationError.TitleEmpty
        edit.title.trim().length > MAX_TITLE -> ItineraryValidationError.TitleTooLong
        edit.place.trim().length > MAX_PLACE -> ItineraryValidationError.PlaceTooLong
        edit.notes.trim().length > MAX_NOTES -> ItineraryValidationError.NotesTooLong
        edit.date.isBefore(tripStart) || edit.date.isAfter(tripEnd) -> ItineraryValidationError.DateOutsideTrip
        else -> null
    }

    fun normalize(edit: ItineraryEdit): ItineraryEdit = edit.copy(
        title = edit.title.trim(),
        place = edit.place.trim(),
        notes = edit.notes.trim(),
    )
}

sealed class ItineraryException(message: String) : Exception(message) {
    class NoActiveSpace : ItineraryException("No active couple space")
    class NotFound : ItineraryException("Itinerary item not found")
    class TripNotFound : ItineraryException("Trip not found")
    class Invalid(val error: ItineraryValidationError) : ItineraryException("Invalid itinerary item: $error")
}

/** One day of a trip with its items in order. [dayNumber] is 1-based. */
data class DayPlan(val date: LocalDate, val dayNumber: Int, val items: List<ItineraryItem>)

/**
 * A trip's itinerary laid out day by day. [outsideTrip] holds items whose date is no longer inside the trip, which
 * happens when the trip's dates are changed after items were added; they are kept (never silently dropped) so the
 * user can move or delete them.
 */
data class Schedule(val days: List<DayPlan>, val outsideTrip: List<ItineraryItem>)

object ItineraryLogic {
    /** Items with no time first (all-day), then by time of day; ties keep creation order, then id, so it is stable. */
    fun ordered(items: List<ItineraryItem>): List<ItineraryItem> = items.sortedWith(
        compareBy<ItineraryItem> { it.time != null }
            .thenBy { it.time }
            .thenBy { it.createdAt }
            .thenBy { it.id },
    )

    /** Every day of [trip] (even empty ones, so the user can add to them) plus any stray items. */
    fun schedule(trip: Trip, items: List<ItineraryItem>): Schedule {
        val byDate = items.groupBy { it.date }
        val days = TripLogic.days(trip).mapIndexed { index, date ->
            DayPlan(date = date, dayNumber = index + 1, items = ordered(byDate[date].orEmpty()))
        }
        val inTrip = days.mapTo(HashSet()) { it.date }
        val outside = items.filter { it.date !in inTrip }.sortedWith(compareBy<ItineraryItem> { it.date }.thenBy { it.id })
        return Schedule(days, outside)
    }

    /** Where a new item should default to: today if the trip is on today, otherwise the first day of the trip. */
    fun suggestedDate(trip: Trip, today: LocalDate): LocalDate =
        if (today.isBefore(trip.startDate) || today.isAfter(trip.endDate)) trip.startDate else today
}
