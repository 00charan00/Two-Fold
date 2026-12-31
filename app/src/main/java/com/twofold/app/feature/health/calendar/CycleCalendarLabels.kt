package com.twofold.app.feature.health.calendar

import androidx.annotation.StringRes
import com.twofold.app.R
import com.twofold.app.domain.cycle.Confidence
import com.twofold.app.domain.cycle.FertilityAvailability
import com.twofold.app.domain.cycle.FertilityMethod
import com.twofold.app.domain.model.Phase

@StringRes
fun Phase.labelRes(): Int = when (this) {
    Phase.MENSTRUAL -> R.string.cal_phase_menstrual
    Phase.FOLLICULAR -> R.string.cal_phase_follicular
    Phase.OVULATION -> R.string.cal_phase_ovulation
    Phase.LUTEAL -> R.string.cal_phase_luteal
}

@StringRes
fun Confidence.labelRes(): Int = when (this) {
    Confidence.NONE -> R.string.cal_confidence_none
    Confidence.LOW -> R.string.cal_confidence_low
    Confidence.MEDIUM -> R.string.cal_confidence_medium
    Confidence.HIGH -> R.string.cal_confidence_high
}

@StringRes
fun FertilityMethod.labelRes(): Int = when (this) {
    FertilityMethod.STANDARD_DAYS -> R.string.safe_method_standard
    FertilityMethod.CALENDAR_RHYTHM -> R.string.safe_method_rhythm
}

/** Why there is no estimate. Never worded as a diagnosis; the late-period note only suggests a test. */
@StringRes
fun FertilityAvailability.unavailableRes(): Int? = when (this) {
    FertilityAvailability.AVAILABLE -> null
    FertilityAvailability.NEED_MORE_CYCLES -> R.string.safe_unavailable_need_more
    FertilityAvailability.IRREGULAR -> R.string.safe_unavailable_irregular
    FertilityAvailability.MISSING_DATA -> R.string.safe_unavailable_missing
    FertilityAvailability.INVALID_HISTORY -> R.string.safe_unavailable_invalid
    FertilityAvailability.PERIOD_LATE -> R.string.safe_unavailable_late
}
