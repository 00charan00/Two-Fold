package com.twofold.app.domain

import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/**
 * Small date helpers for the period and health features. Dates shown to people are always formatted, never raw ISO.
 * Pluralise day counts with [days] (or a plural resource); never write "1 days".
 */
object Dates {
    // Functions, not fields: a formatter built once would keep the language the phone had at start-up.
    fun dayMonth(locale: Locale = Locale.getDefault()): DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", locale)
    fun full(locale: Locale = Locale.getDefault()): DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", locale)
    fun medium(locale: Locale = Locale.getDefault()): DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM yyyy", locale)
    fun monthYear(locale: Locale = Locale.getDefault()): DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", locale)

    fun today(): LocalDate = LocalDate.now()
    fun nowTime(): String = LocalTime.now().let { "%02d:%02d".format(it.hour, it.minute) }
    fun parse(s: String): LocalDate = LocalDate.parse(s)
    fun parseOrNull(s: String?): LocalDate? = s?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    fun monthName(m: Int, locale: Locale = Locale.getDefault()): String = java.time.Month.of(m).getDisplayName(TextStyle.FULL, locale)

    /** "1 day" / "3 days" (the sign is dropped). For screens, prefer a plural resource. */
    fun days(n: Int): String = if (n == 1 || n == -1) "${kotlin.math.abs(n)} day" else "${kotlin.math.abs(n)} days"
}
