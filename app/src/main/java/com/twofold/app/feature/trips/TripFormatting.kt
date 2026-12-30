package com.twofold.app.feature.trips

import android.text.format.DateFormat
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.twofold.app.R
import com.twofold.app.domain.model.Trip
import com.twofold.app.domain.model.TripLogic
import com.twofold.app.domain.model.TripStatus
import com.twofold.app.domain.model.TripValidationError
import com.twofold.app.domain.model.ItineraryValidationError
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** Date-only values are formatted without any time zone, so they can never display as the wrong day. */
internal fun LocalDate.formatTripDate(): String = dateFormatter.format(this)

/** "Sat, Jul 3" in the order and language of the phone's locale. */
internal fun LocalDate.formatDayLabel(): String {
    val locale = Locale.getDefault()
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, "EEEMMMd"), locale).format(this)
}

/** A wall-clock time, in 24-hour or 12-hour style following the phone's setting. */
@Composable
internal fun LocalTime.formatClock(): String {
    val locale = LocalConfiguration.current.locales[0]
    val skeleton = if (DateFormat.is24HourFormat(LocalContext.current)) "Hm" else "hm"
    return DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale).format(this)
}

@Composable
internal fun tripDatesLabel(trip: Trip): String =
    stringResource(R.string.trip_dates_range, trip.startDate.formatTripDate(), trip.endDate.formatTripDate())

@Composable
internal fun tripDurationLabel(trip: Trip): String =
    pluralStringResource(R.plurals.trip_duration_days, trip.durationDays, trip.durationDays)

/** The status name: "Planning", "Upcoming", "Ongoing", "Completed" or "Cancelled". */
@StringRes
internal fun TripStatus.labelRes(): Int = when (this) {
    TripStatus.PLANNING -> R.string.trip_status_planning
    TripStatus.UPCOMING -> R.string.trip_status_upcoming
    TripStatus.ONGOING -> R.string.trip_status_ongoing
    TripStatus.COMPLETED -> R.string.trip_status_completed
    TripStatus.CANCELLED -> R.string.trip_status_cancelled
}

/** The order the statuses are offered in when editing a trip: the life of a trip, then cancelled. */
internal fun TripStatus.statusPickerOrder(): Int = when (this) {
    TripStatus.PLANNING -> 0
    TripStatus.UPCOMING -> 1
    TripStatus.ONGOING -> 2
    TripStatus.COMPLETED -> 3
    TripStatus.CANCELLED -> 4
}

/**
 * The status name followed by timing: "Upcoming · Starts in 12 days", "Ongoing · Day 2 of 5", "Completed", "Cancelled".
 * Relative to [today].
 */
@Composable
internal fun tripStatusLabel(trip: Trip, today: LocalDate): String {
    val status = TripLogic.status(trip, today)
    val name = stringResource(status.labelRes())
    val timing = when (status) {
        TripStatus.ONGOING -> stringResource(
            R.string.trip_status_ongoing_day,
            TripLogic.dayNumber(trip, today) ?: 1,
            trip.durationDays,
        )
        TripStatus.UPCOMING, TripStatus.PLANNING -> {
            val days = TripLogic.daysUntilStart(trip, today)
            if (days == 1) {
                stringResource(R.string.trip_status_tomorrow)
            } else {
                pluralStringResource(R.plurals.trip_status_in_days, days, days)
            }
        }
        TripStatus.COMPLETED, TripStatus.CANCELLED -> null
    }
    return if (timing == null) name else stringResource(R.string.trip_status_with_timing, name, timing)
}

internal fun TripValidationError.messageRes(): Int = when (this) {
    TripValidationError.NameEmpty -> R.string.trip_err_name_empty
    TripValidationError.NameTooLong -> R.string.trip_err_name_long
    TripValidationError.DestinationEmpty -> R.string.trip_err_destination_empty
    TripValidationError.DestinationTooLong -> R.string.trip_err_destination_long
    TripValidationError.NotesTooLong -> R.string.trip_err_notes_long
    TripValidationError.EndBeforeStart -> R.string.trip_err_end_before_start
    TripValidationError.TooLong -> R.string.trip_err_too_long
}

internal fun ItineraryValidationError.messageRes(): Int = when (this) {
    ItineraryValidationError.TitleEmpty -> R.string.itinerary_err_title_empty
    ItineraryValidationError.TitleTooLong -> R.string.itinerary_err_title_long
    ItineraryValidationError.PlaceTooLong -> R.string.itinerary_err_place_long
    ItineraryValidationError.NotesTooLong -> R.string.itinerary_err_notes_long
    ItineraryValidationError.DateOutsideTrip -> R.string.itinerary_err_date_outside
    ItineraryValidationError.EndWithoutStart -> R.string.itinerary_err_end_without_start
    ItineraryValidationError.EndNotAfterStart -> R.string.itinerary_err_end_not_after
}
