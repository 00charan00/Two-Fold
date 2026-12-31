package com.twofold.app.feature.health.period

import com.twofold.app.domain.cycle.PeriodDays
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.repository.PeriodRepository
import com.twofold.app.feature.health.healthMessageRes
import com.twofold.app.feature.health.messageRes
import java.time.LocalDate
import java.util.UUID

/**
 * Records the flow of one day (or, with a null [flow], takes the day out of its period) through the one period-day rule,
 * [PeriodDays.setDay], and saves the resulting list. Returns the string resource of the reason when it was refused, or
 * null on success. Shared by the period screen and the calendar so a day is edited the same way from both.
 */
internal suspend fun PeriodRepository.recordDay(
    periods: List<PeriodRecord>,
    date: LocalDate,
    flow: DailyFlow?,
    today: LocalDate,
    usualDays: Int,
): Int? {
    val edit = PeriodDays.setDay(periods, date, flow, today, usualDays) { UUID.randomUUID().toString() }
    edit.error?.let { return it.messageRes() }
    return replaceWith(edit.periods).exceptionOrNull()?.healthMessageRes()
}
