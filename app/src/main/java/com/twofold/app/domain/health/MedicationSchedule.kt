package com.twofold.app.domain.health

import com.twofold.app.domain.model.MedicationRepeat
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** When a medication reminder next rings. Pure, so the alarm code in a later step only has to schedule the result. */
object MedicationSchedule {
    /**
     * The next time after [now] that a medication taken at [time] ("HH:mm") is due, or null when it never is again
     * (it ended, a one-off already passed, or the dates cannot be read). DAILY rings every day from [start]; WEEKLY on the
     * same weekday as [start]; ONCE only on [start]. [end] (inclusive) stops the reminders.
     */
    fun next(start: String, end: String?, mode: MedicationRepeat, time: String, now: LocalDateTime): LocalDateTime? {
        val startDate = runCatching { LocalDate.parse(start) }.getOrNull() ?: return null
        val endDate = end?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
        val t = parseTime(time)
        var day = maxOf(startDate, now.toLocalDate())
        repeat(8) {
            val candidate = day.atTime(t)
            val matches = when (mode) {
                MedicationRepeat.WEEKLY -> day.dayOfWeek == startDate.dayOfWeek
                MedicationRepeat.ONCE -> day == startDate
                MedicationRepeat.DAILY -> true
            }
            if (matches && candidate.isAfter(now) && (endDate == null || !day.isAfter(endDate))) return candidate
            if (endDate != null && day.isAfter(endDate)) return null
            day = day.plusDays(1)
        }
        return null
    }

    /** "HH:mm" to a time; anything unreadable becomes 08:00. */
    fun parseTime(s: String): LocalTime =
        runCatching { LocalTime.parse(s) }.getOrDefault(LocalTime.of(8, 0))
}
