package com.twofold.app.feature.health

import androidx.annotation.StringRes
import com.twofold.app.R
import com.twofold.app.domain.cycle.PeriodDays
import com.twofold.app.domain.cycle.PeriodProblem
import com.twofold.app.domain.model.HealthException
import com.twofold.app.domain.model.HealthProblem

/** The plain-language message for each way a period or health write can be refused. */
@StringRes
fun Throwable.healthMessageRes(): Int = when (this) {
    is HealthException.NoActiveSpace -> R.string.health_err_no_space
    is HealthException.NotFound -> R.string.health_err_not_found
    is HealthException.NotAllowed -> R.string.health_err_not_allowed
    is HealthException.InvalidPeriod -> when (problem) {
        PeriodProblem.InvalidStart, PeriodProblem.InvalidEnd -> R.string.health_err_bad_date
        PeriodProblem.EndBeforeStart -> R.string.health_err_end_before_start
        is PeriodProblem.AlreadyInProgress -> R.string.health_err_in_progress
        is PeriodProblem.Overlaps -> R.string.health_err_overlap
    }
    is HealthException.Invalid -> problem.messageRes()
    else -> R.string.health_err_unknown
}

@StringRes
fun HealthProblem.messageRes(): Int = when (this) {
    HealthProblem.BadDate -> R.string.health_err_bad_date
    HealthProblem.FutureDate -> R.string.health_err_future
    HealthProblem.EndBeforeStart -> R.string.health_err_end_before_start
    HealthProblem.NotesTooLong -> R.string.health_err_notes_long
    HealthProblem.WeightOutOfRange -> R.string.health_err_weight
    HealthProblem.HeightOutOfRange -> R.string.health_err_height
    HealthProblem.NameEmpty -> R.string.health_err_name_empty
    HealthProblem.NameTooLong -> R.string.health_err_name_long
    HealthProblem.DosageTooLong -> R.string.health_err_dosage_long
    HealthProblem.BadTime -> R.string.health_err_bad_time
    HealthProblem.CycleLengthOutOfRange -> R.string.health_err_cycle_length
    HealthProblem.PeriodLengthOutOfRange -> R.string.health_err_period_length
}

@StringRes
fun PeriodDays.DayEditError.messageRes(): Int = when (this) {
    PeriodDays.DayEditError.FUTURE_DAY -> R.string.health_err_future
    PeriodDays.DayEditError.NOT_EDITABLE -> R.string.health_err_day_not_editable
    PeriodDays.DayEditError.UNREADABLE_PERIOD -> R.string.health_err_unreadable_period
    PeriodDays.DayEditError.NEEDS_FLOW -> R.string.health_err_needs_flow
}
