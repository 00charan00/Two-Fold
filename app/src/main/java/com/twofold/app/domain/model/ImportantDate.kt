package com.twofold.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.Period
import java.time.temporal.ChronoUnit

/** What an important date is. The key is what is stored; never rename a key. */
enum class ImportantDateKind(val key: String) {
    /** The day the couple got together. There is at most one, and it has the fixed id [ImportantDates.TOGETHER_ID]. */
    TOGETHER("together"),
    ANNIVERSARY("anniversary"),
    BIRTHDAY("birthday"),
    CUSTOM("custom"),
    ;

    companion object {
        fun fromKey(key: String?): ImportantDateKind? = entries.firstOrNull { it.key == key }
    }
}

/**
 * A day that matters to the couple. Shared by both partners. [date] is the original day (for example the wedding or the
 * birth date) as a calendar date, never a timestamp. A [yearly] date comes round every year; others happen once.
 */
data class ImportantDate(
    val id: String,
    val kind: ImportantDateKind,
    val title: String,
    val date: LocalDate,
    val yearly: Boolean,
    val createdBy: String,
    val createdAt: Instant,
    val updatedAt: Instant,
    val pendingSync: Boolean,
)

/** What a person can edit. The kind is chosen when the date is created and never changes. */
data class ImportantDateEdit(
    val kind: ImportantDateKind,
    val title: String,
    val date: LocalDate,
    val yearly: Boolean,
)

enum class ImportantDateValidationError { TitleEmpty, TitleTooLong, TogetherInFuture }

sealed class ImportantDateException(message: String) : Exception(message) {
    class NoActiveSpace : ImportantDateException("No active couple space")
    class NotFound : ImportantDateException("Date not found")
    class Invalid(val error: ImportantDateValidationError) : ImportantDateException("Invalid date: $error")
}

/** One entry of the upcoming list: [daysAway] is 0 for today. [turning] is the number of years the day marks (null if one-off). */
data class UpcomingDate(val item: ImportantDate, val next: LocalDate, val daysAway: Int, val turning: Int?)

/** How long the couple has been together, as years/months/days and as a plain day count. */
data class TogetherFor(val years: Int, val months: Int, val days: Int, val totalDays: Long)

object ImportantDates {
    const val TOGETHER_ID = "together_since"
    const val MAX_TITLE = 60

    fun validate(edit: ImportantDateEdit, today: LocalDate): ImportantDateValidationError? = when {
        edit.title.trim().isEmpty() -> ImportantDateValidationError.TitleEmpty
        edit.title.trim().length > MAX_TITLE -> ImportantDateValidationError.TitleTooLong
        edit.kind == ImportantDateKind.TOGETHER && edit.date.isAfter(today) -> ImportantDateValidationError.TogetherInFuture
        else -> null
    }

    /** Trims the title; anniversaries and birthdays always come round yearly, "together since" never repeats. */
    fun normalize(edit: ImportantDateEdit): ImportantDateEdit = edit.copy(
        title = edit.title.trim(),
        yearly = when (edit.kind) {
            ImportantDateKind.ANNIVERSARY, ImportantDateKind.BIRTHDAY -> true
            ImportantDateKind.TOGETHER -> false
            ImportantDateKind.CUSTOM -> edit.yearly
        },
    )

    /** The same day in [year]; 29 February falls on 28 February in a year without one. */
    private fun inYear(date: LocalDate, year: Int): LocalDate =
        if (date.monthValue == 2 && date.dayOfMonth == 29 && !java.time.Year.isLeap(year.toLong())) {
            LocalDate.of(year, 2, 28)
        } else {
            LocalDate.of(year, date.month, date.dayOfMonth)
        }

    /** The next time the day happens on or after [today], or null for a one-off date already past. */
    fun nextOccurrence(item: ImportantDate, today: LocalDate): LocalDate? {
        if (!item.yearly) return item.date.takeUnless { it.isBefore(today) }
        if (item.date.isAfter(today)) return item.date // a yearly date that has not started yet
        val thisYear = inYear(item.date, today.year)
        return if (thisYear.isBefore(today)) inYear(item.date, today.year + 1) else thisYear
    }

    /**
     * Dates coming up within [withinDays] (today counts), soonest first, ties by title. "Together since" is a counter, not an
     * upcoming event, so it is left out here (its yearly milestone is not shown).
     */
    fun upcoming(items: List<ImportantDate>, today: LocalDate, withinDays: Int = 366): List<UpcomingDate> =
        items.asSequence()
            .filter { it.kind != ImportantDateKind.TOGETHER }
            .mapNotNull { item ->
                val next = nextOccurrence(item, today) ?: return@mapNotNull null
                val days = ChronoUnit.DAYS.between(today, next).toInt()
                if (days > withinDays) return@mapNotNull null
                UpcomingDate(item, next, days, if (item.yearly) next.year - item.date.year else null)
            }
            .sortedWith(compareBy<UpcomingDate> { it.daysAway }.thenBy { it.item.title.lowercase() })
            .toList()

    /** "Together for 2 years, 3 months, 5 days"; null when the date is in the future. */
    fun togetherFor(since: LocalDate, today: LocalDate): TogetherFor? {
        if (since.isAfter(today)) return null
        val period = Period.between(since, today)
        return TogetherFor(period.years, period.months, period.days, ChronoUnit.DAYS.between(since, today))
    }

    /** True when [today] is the day the couple got together, in a later year (their anniversary). */
    fun isTogetherAnniversary(since: LocalDate, today: LocalDate): Boolean =
        today.year > since.year && inYear(since, today.year) == today

    /** Every date that falls inside [from]..[to] (inclusive), for the calendar. One entry per occurrence. */
    fun occurrencesBetween(items: List<ImportantDate>, from: LocalDate, to: LocalDate): List<Pair<ImportantDate, LocalDate>> =
        buildList {
            for (item in items) {
                if (item.kind == ImportantDateKind.TOGETHER) continue
                if (!item.yearly) {
                    if (item.date in from..to) add(item to item.date)
                } else {
                    for (year in from.year..to.year) {
                        val day = inYear(item.date, year)
                        if (day in from..to && year >= item.date.year) add(item to day)
                    }
                }
            }
        }
}
