package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.PeriodRecord
import java.time.LocalDate

/** Why a period cannot be saved. The screen turns it into text from `strings.xml`. */
sealed interface PeriodProblem {
    data object InvalidStart : PeriodProblem
    data object InvalidEnd : PeriodProblem
    data object EndBeforeStart : PeriodProblem

    /** The new period starts inside another one that has not ended yet ([startedOn] is that period's start). */
    data class AlreadyInProgress(val startedOn: LocalDate) : PeriodProblem

    /** The new period overlaps one that is already logged ([startingOn] is that period's start). */
    data class Overlaps(val startingOn: LocalDate) : PeriodProblem
}

/** The checks run before a period is saved (the repository will call this in a later step). */
object PeriodValidation {
    /**
     * Returns null when [r] can be saved next to [existing], else the first problem found. A period still in progress
     * can run up to [PeriodDays.OPEN_PERIOD_MAX_DAYS] days, so a new start inside that span is the same period.
     */
    fun validate(r: PeriodRecord, existing: List<PeriodRecord>): PeriodProblem? {
        val start = runCatching { LocalDate.parse(r.start) }.getOrNull() ?: return PeriodProblem.InvalidStart
        val end = r.end?.let { runCatching { LocalDate.parse(it) }.getOrNull() ?: return PeriodProblem.InvalidEnd }
        if (end != null && end.isBefore(start)) return PeriodProblem.EndBeforeStart
        val effEnd = end ?: start
        existing.filter { it.id != r.id }.forEach { o ->
            val os = runCatching { LocalDate.parse(o.start) }.getOrNull() ?: return@forEach
            val oe = o.end?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: os.plusDays(PeriodDays.OPEN_PERIOD_MAX_DAYS - 1L)
            if (!start.isAfter(oe) && !effEnd.isBefore(os)) {
                return if (o.end == null) PeriodProblem.AlreadyInProgress(os) else PeriodProblem.Overlaps(os)
            }
        }
        return null
    }
}
