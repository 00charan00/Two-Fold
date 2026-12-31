package com.twofold.app.domain

import com.twofold.app.domain.model.ImportantDate
import com.twofold.app.domain.model.ImportantDateKind
import com.twofold.app.domain.model.ImportantDates
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * This phone's choice about reminders for special days (stored on the phone, not synced, so each partner decides for
 * themselves). [daysBefore] is how many days before the day the reminder is shown, at [FIRE_TIME]; 0 means on the day.
 */
data class DateReminderSettings(val enabled: Boolean = true, val daysBefore: Int = DEFAULT_DAYS_BEFORE) {
    fun normalized(): DateReminderSettings = copy(daysBefore = daysBefore.coerceIn(0, MAX_DAYS_BEFORE))

    companion object {
        const val DEFAULT_DAYS_BEFORE = 1
        const val MAX_DAYS_BEFORE = 30

        /** The choices offered on screen. */
        val OPTIONS = listOf(0, 1, 3, 7, 14)

        val FIRE_TIME: LocalTime = LocalTime.of(9, 0)
    }
}

/** One reminder to show. [daysLeft] counts from today to [day] (0 = today); [years] is how many years the day marks (null for a one-off). */
data class DateNotice(
    val key: String,
    val dateId: String,
    val title: String,
    val kind: ImportantDateKind,
    val day: LocalDate,
    val daysLeft: Int,
    val years: Int?,
)

data class DateReminderPlan(val due: List<DateNotice>, val nextWakeUp: Instant?)

/**
 * Decides which special-day reminders are due now and when to wake up next. Pure: no clock, no storage. A reminder for a
 * day is shown once (its key is remembered by the caller), from [DateReminderSettings.daysBefore] days before at 09:00
 * until the end of that day; a phone that stays off past the day skips it. "Together since" is not reminded here.
 * After a day's reminder was shown, the same day next year is looked at too, so a yearly date keeps a wake-up.
 */
object DateReminderPlanner {
    fun plan(
        items: List<ImportantDate>,
        settings: DateReminderSettings,
        now: Instant,
        zone: ZoneId,
        alreadyShown: Set<String>,
    ): DateReminderPlan {
        if (!settings.enabled) return DateReminderPlan(emptyList(), null)
        val today = now.atZone(zone).toLocalDate()
        val due = mutableListOf<DateNotice>()
        var next: Instant? = null

        for (item in items) {
            if (item.kind == ImportantDateKind.TOGETHER) continue
            var occurrence = ImportantDates.nextOccurrence(item, today)
            repeat(2) {
                val day = occurrence ?: return@repeat
                occurrence = if (item.yearly) ImportantDates.nextOccurrence(item, day.plusDays(1)) else null
                val key = keyFor(item.id, day, settings.daysBefore)
                if (key in alreadyShown) return@repeat
                val trigger = day.minusDays(settings.daysBefore.toLong()).atTime(DateReminderSettings.FIRE_TIME).atZone(zone).toInstant()
                val expires = day.plusDays(1).atStartOfDay(zone).toInstant()
                when {
                    !now.isBefore(expires) -> Unit
                    !now.isBefore(trigger) -> due += DateNotice(
                        key = key,
                        dateId = item.id,
                        title = item.title,
                        kind = item.kind,
                        day = day,
                        daysLeft = ChronoUnit.DAYS.between(today, day).toInt().coerceAtLeast(0),
                        years = if (item.yearly) day.year - item.date.year else null,
                    )
                    else -> if (next == null || trigger.isBefore(next)) next = trigger
                }
            }
        }
        return DateReminderPlan(due.sortedWith(compareBy({ it.day }, { it.title.lowercase() })), next)
    }

    fun keyFor(dateId: String, day: LocalDate, daysBefore: Int): String = "date:$dateId:$day:$daysBefore"
}
