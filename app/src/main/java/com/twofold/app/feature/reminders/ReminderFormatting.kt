package com.twofold.app.feature.reminders

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.twofold.app.R
import com.twofold.app.domain.model.Recurrence
import com.twofold.app.domain.model.RecurrenceUnit
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

private val dateFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT)
private val dateTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)

internal fun LocalDate.formatDate(): String = dateFormatter.format(this)
internal fun LocalTime.formatTime(): String = timeFormatter.format(this)
internal fun Instant.formatDateTime(zone: ZoneId = ZoneId.systemDefault()): String = dateTimeFormatter.format(atZone(zone))

/** The minutes-before choices offered in the form. */
internal val RemindBeforeOptions = listOf(0, 5, 15, 30, 60, 1440)

@Composable
internal fun recurrenceLabel(recurrence: Recurrence): String = when {
    !recurrence.isRecurring -> stringResource(R.string.repeat_none)
    recurrence == Recurrence.DAILY -> stringResource(R.string.repeat_daily)
    recurrence == Recurrence.WEEKLY -> stringResource(R.string.repeat_weekly)
    recurrence == Recurrence.MONTHLY -> stringResource(R.string.repeat_monthly)
    else -> when (recurrence.unit) {
        RecurrenceUnit.DAY -> pluralStringResource(R.plurals.repeat_every_days, recurrence.interval, recurrence.interval)
        RecurrenceUnit.WEEK -> pluralStringResource(R.plurals.repeat_every_weeks, recurrence.interval, recurrence.interval)
        RecurrenceUnit.MONTH -> pluralStringResource(R.plurals.repeat_every_months, recurrence.interval, recurrence.interval)
        RecurrenceUnit.NONE -> stringResource(R.string.repeat_none)
    }
}

@Composable
internal fun remindBeforeLabel(minutes: Int): String = when (minutes) {
    0 -> stringResource(R.string.remind_at_time)
    5 -> stringResource(R.string.remind_5_min)
    15 -> stringResource(R.string.remind_15_min)
    30 -> stringResource(R.string.remind_30_min)
    60 -> stringResource(R.string.remind_1_hour)
    1440 -> stringResource(R.string.remind_1_day)
    else -> pluralStringResource(R.plurals.remind_minutes_before, minutes, minutes)
}

@Composable
internal fun unitLabel(unit: RecurrenceUnit): String = when (unit) {
    RecurrenceUnit.DAY, RecurrenceUnit.NONE -> stringResource(R.string.unit_days)
    RecurrenceUnit.WEEK -> stringResource(R.string.unit_weeks)
    RecurrenceUnit.MONTH -> stringResource(R.string.unit_months)
}

@Composable
internal fun repeatChoiceLabel(choice: RepeatChoice): String = stringResource(
    when (choice) {
        RepeatChoice.NONE -> R.string.repeat_none
        RepeatChoice.DAILY -> R.string.repeat_daily
        RepeatChoice.WEEKLY -> R.string.repeat_weekly
        RepeatChoice.MONTHLY -> R.string.repeat_monthly
        RepeatChoice.CUSTOM -> R.string.repeat_custom
    },
)
