package com.twofold.app.feature.trips

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.twofold.app.R
import com.twofold.app.domain.model.Trip
import com.twofold.app.domain.model.TripLogic
import com.twofold.app.domain.model.TripStatus
import com.twofold.app.domain.model.TripValidationError
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)

/** Date-only values are formatted without any time zone, so they can never display as the wrong day. */
internal fun LocalDate.formatTripDate(): String = dateFormatter.format(this)

@Composable
internal fun tripDatesLabel(trip: Trip): String =
    stringResource(R.string.trip_dates_range, trip.startDate.formatTripDate(), trip.endDate.formatTripDate())

@Composable
internal fun tripDurationLabel(trip: Trip): String =
    pluralStringResource(R.plurals.trip_duration_days, trip.durationDays, trip.durationDays)

/** "Starts in 12 days", "Starts tomorrow", "Day 2 of 5" or "Ended", relative to [today]. */
@Composable
internal fun tripStatusLabel(trip: Trip, today: LocalDate): String = when (TripLogic.status(trip, today)) {
    TripStatus.ONGOING -> stringResource(
        R.string.trip_status_ongoing_day,
        TripLogic.dayNumber(trip, today) ?: 1,
        trip.durationDays,
    )
    TripStatus.UPCOMING -> {
        val days = TripLogic.daysUntilStart(trip, today)
        if (days == 1) {
            stringResource(R.string.trip_status_tomorrow)
        } else {
            pluralStringResource(R.plurals.trip_status_in_days, days, days)
        }
    }
    TripStatus.PAST -> stringResource(R.string.trip_status_ended)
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
