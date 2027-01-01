package com.twofold.app.domain

import com.twofold.app.domain.model.PatternPeriod
import com.twofold.app.domain.model.WorkMode
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate

/** Monday to Friday in the office, the weekend off. */
val OFFICE_WEEK: Map<DayOfWeek, WorkMode> =
    DayOfWeek.entries.associateWith { if (it == DayOfWeek.SATURDAY || it == DayOfWeek.SUNDAY) WorkMode.OFF else WorkMode.OFFICE }

/**
 * One week repeated from 2020 to 2040: stands in for "a person who always works the same week" in tests, now that a week
 * only exists as a schedule with a start and an end date.
 */
fun weeklyPeriod(uid: String, modes: Map<DayOfWeek, WorkMode> = OFFICE_WEEK): PatternPeriod = PatternPeriod(
    uid = uid,
    startDate = LocalDate.of(2020, 1, 6), // a Monday
    weeks = listOf(modes),
    anchorWeek = 0,
    updatedAt = Instant.EPOCH,
    pendingSync = false,
    endDate = LocalDate.of(2040, 12, 31),
)
