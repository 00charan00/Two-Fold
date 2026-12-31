package com.twofold.app.feature.health.period

import androidx.annotation.StringRes
import com.twofold.app.R
import com.twofold.app.domain.model.DailyFlow

/** The words for each flow. "Not recorded" is the absence of a value, so it has its own string. */
@StringRes
fun DailyFlow.labelRes(): Int = when (this) {
    DailyFlow.NONE -> R.string.period_flow_none
    DailyFlow.SPOTTING -> R.string.period_flow_spotting
    DailyFlow.LIGHT -> R.string.period_flow_light
    DailyFlow.MEDIUM -> R.string.period_flow_medium
    DailyFlow.HEAVY -> R.string.period_flow_heavy
}

/** A stored flow name (`HEAVY`, ...) as a [DailyFlow], or null when it is not one. */
fun flowOfName(name: String): DailyFlow? = DailyFlow.entries.firstOrNull { it.name == name }
