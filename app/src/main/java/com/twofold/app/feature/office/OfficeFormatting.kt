package com.twofold.app.feature.office

import androidx.annotation.StringRes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.twofold.app.R
import com.twofold.app.domain.model.DayKind
import com.twofold.app.domain.model.AllowanceValidationError
import com.twofold.app.domain.model.DayStatus
import com.twofold.app.domain.model.HolidayValidationError
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.LeavePart
import com.twofold.app.domain.model.LeaveValidationError
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.OfficeException
import com.twofold.app.domain.model.PeriodValidationError
import com.twofold.app.domain.model.WorkMode
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale

@StringRes
internal fun DayKind.labelRes(): Int = when (this) {
    DayKind.OFFICE -> R.string.office_kind_office
    DayKind.HOME -> R.string.office_kind_home
    DayKind.OFF -> R.string.office_kind_off
    DayKind.LEAVE -> R.string.office_kind_leave
    DayKind.HOLIDAY -> R.string.office_kind_holiday
    DayKind.UNSET -> R.string.office_kind_unset
}

/** One-character mark shown in a calendar cell, so colour is never the only signal. */
internal fun DayKind.mark(): String = when (this) {
    DayKind.OFFICE -> "O"
    DayKind.HOME -> "H"
    DayKind.OFF -> "–"
    DayKind.LEAVE -> "L"
    DayKind.HOLIDAY -> "★"
    DayKind.UNSET -> ""
}

/** One-character mark for a usual-week day, so a whole week fits on a line: O office, H home, – off. */
internal fun WorkMode.mark(): String = when (this) {
    WorkMode.OFFICE -> "O"
    WorkMode.HOME -> "H"
    WorkMode.OFF -> "–"
}

@StringRes
internal fun WorkMode.labelRes(): Int = when (this) {
    WorkMode.OFFICE -> R.string.office_kind_office
    WorkMode.HOME -> R.string.office_kind_home
    WorkMode.OFF -> R.string.office_kind_off
}

@StringRes
internal fun LeaveKind.labelRes(): Int = when (this) {
    LeaveKind.ANNUAL -> R.string.office_leave_annual
    LeaveKind.SICK -> R.string.office_leave_sick
    LeaveKind.CASUAL -> R.string.office_leave_casual
    LeaveKind.OTHER -> R.string.office_leave_other
    LeaveKind.BEREAVEMENT -> R.string.office_leave_bereavement
    LeaveKind.EARNED -> R.string.office_leave_earned
}

@StringRes
internal fun LeavePart.labelRes(): Int = when (this) {
    LeavePart.FULL -> R.string.office_leave_part_full
    LeavePart.FIRST_HALF -> R.string.office_leave_part_first
    LeavePart.SECOND_HALF -> R.string.office_leave_part_second
}

/** What to call a block of leave: the person's own name for an "other" leave that has one, else the kind. */
@Composable
internal fun leaveTitle(kind: LeaveKind, typeName: String): String =
    if (kind == LeaveKind.OTHER && typeName.isNotBlank()) typeName else stringResource(kind.labelRes())

/** Background and text colours for a day of this kind. */
@Composable
internal fun DayKind.container(): Color = when (this) {
    DayKind.OFFICE -> MaterialTheme.colorScheme.primaryContainer
    DayKind.HOME -> MaterialTheme.colorScheme.tertiaryContainer
    DayKind.OFF -> MaterialTheme.colorScheme.surfaceVariant
    DayKind.LEAVE -> MaterialTheme.colorScheme.secondaryContainer
    DayKind.HOLIDAY -> MaterialTheme.colorScheme.errorContainer
    DayKind.UNSET -> Color.Transparent
}

@Composable
internal fun DayKind.onContainer(): Color = when (this) {
    DayKind.OFFICE -> MaterialTheme.colorScheme.onPrimaryContainer
    DayKind.HOME -> MaterialTheme.colorScheme.onTertiaryContainer
    DayKind.OFF -> MaterialTheme.colorScheme.onSurfaceVariant
    DayKind.LEAVE -> MaterialTheme.colorScheme.onSecondaryContainer
    DayKind.HOLIDAY -> MaterialTheme.colorScheme.onErrorContainer
    DayKind.UNSET -> MaterialTheme.colorScheme.outline
}

/** "Office", "Holiday: Holi", "Leave (Sick)", ... in words. */
@Composable
internal fun DayStatus.describe(): String = when (kind) {
    DayKind.HOLIDAY -> if (label.isBlank()) stringResource(kind.labelRes()) else stringResource(R.string.office_holiday_named, label)
    DayKind.LEAVE -> stringResource(R.string.office_leave_described, leaveKind?.let { leaveTitle(it, leaveName) }.orEmpty())
    // A half day of leave on a working day: still an office or home day, with half of it on leave.
    else -> if (halfLeave != null && leaveKind != null) {
        stringResource(
            if (halfLeave == LeavePart.FIRST_HALF) R.string.office_first_half_leave else R.string.office_second_half_leave,
            stringResource(kind.labelRes()),
            leaveTitle(leaveKind, leaveName),
        )
    } else {
        stringResource(kind.labelRes())
    }
}

internal fun DayOfWeek.shortName(locale: Locale): String = getDisplayName(TextStyle.SHORT, locale)

/** Names for the heading of a person's column: "You" for me, otherwise their name (or a neutral fallback). */
@Composable
internal fun OfficeBoard.partnerLabel(): String = partnerName ?: stringResource(R.string.budget_partner_fallback)

@StringRes
internal fun Throwable.officeMessageRes(): Int = when (this) {
    is OfficeException.NoActiveSpace -> R.string.reminder_err_no_space
    is OfficeException.NotFound -> R.string.office_err_not_found
    is OfficeException.NotYours -> R.string.office_err_not_yours
    is OfficeException.LeaveOverlaps -> R.string.office_err_leave_overlaps
    is OfficeException.InvalidHoliday -> when (error) {
        HolidayValidationError.NameEmpty -> R.string.office_err_holiday_name_empty
        HolidayValidationError.NameTooLong -> R.string.office_err_holiday_name_long
    }
    is OfficeException.InvalidLeave -> when (error) {
        LeaveValidationError.EndBeforeStart -> R.string.office_err_leave_end
        LeaveValidationError.TooLong -> R.string.office_err_leave_long
        LeaveValidationError.NoteTooLong -> R.string.office_err_note_long
        LeaveValidationError.TypeNameTooLong -> R.string.office_err_type_name_long
        LeaveValidationError.HalfDayNeedsOneDay -> R.string.office_err_half_day_one_day
    }
    is OfficeException.InvalidAllowance -> when (error) {
        AllowanceValidationError.NegativeOrTooBig -> R.string.office_err_allowance_amount
        AllowanceValidationError.WrongMonthCount, AllowanceValidationError.UnknownKind -> R.string.err_unknown
    }
    is OfficeException.InvalidPeriod -> when (error) {
        PeriodValidationError.BadRepeat, PeriodValidationError.IncompleteWeek, PeriodValidationError.BadAnchor ->
            R.string.office_err_schedule_invalid
        PeriodValidationError.EndBeforeStart -> R.string.office_err_schedule_end
        PeriodValidationError.TooLong -> R.string.office_err_schedule_long
    }
    is OfficeException.ScheduleStartTaken -> R.string.office_err_schedule_taken
    is OfficeException.ScheduleOverlaps -> R.string.office_err_schedule_overlaps
    is OfficeException.InvalidException -> R.string.office_err_note_long
    else -> R.string.err_unknown
}
