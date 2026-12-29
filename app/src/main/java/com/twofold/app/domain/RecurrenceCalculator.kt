package com.twofold.app.domain

import com.twofold.app.domain.model.Recurrence
import com.twofold.app.domain.model.RecurrenceUnit
import java.time.Instant
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Recurring reminders repeat on the *calendar* in the device's time zone, so "every day at 09:00" stays at
 * 09:00 across daylight-saving changes.
 *
 * Every occurrence is computed from the original [anchor] (`anchor + k × interval`), never from the previous
 * occurrence. That prevents month-end drift: a series anchored on 31 January gives 28 Feb, 31 Mar, 30 Apr
 * (and not 28 Feb, 28 Mar, 28 Apr).
 *
 * Known limitation: the anchor's wall-clock time is read in the zone given at call time, so a series keeps
 * its local time in whatever zone the device is in when the next occurrence is computed.
 */
object RecurrenceCalculator {
    private const val MAX_STEPS = 200_000

    /**
     * The first occurrence (the anchor itself counts as occurrence 0) that is strictly after [after],
     * or null if [recurrence] does not repeat.
     */
    fun nextAfter(anchor: Instant, recurrence: Recurrence, after: Instant, zone: ZoneId): Instant? {
        if (!recurrence.isRecurring || recurrence.interval < 1) return null
        val unit = when (recurrence.unit) {
            RecurrenceUnit.DAY -> ChronoUnit.DAYS
            RecurrenceUnit.WEEK -> ChronoUnit.WEEKS
            RecurrenceUnit.MONTH -> ChronoUnit.MONTHS
            RecurrenceUnit.NONE -> return null
        }
        val start = anchor.atZone(zone).toLocalDateTime()
        val afterLocal = after.atZone(zone).toLocalDateTime()
        // Jump close to the answer, then walk forward; the walk makes DST edge cases exact.
        var step = maxOf(0L, unit.between(start, afterLocal) / recurrence.interval - 1)
        repeat(MAX_STEPS) {
            val candidate = start.plus(step * recurrence.interval, unit).atZone(zone).toInstant()
            if (candidate.isAfter(after)) return candidate
            step++
        }
        return null
    }
}
