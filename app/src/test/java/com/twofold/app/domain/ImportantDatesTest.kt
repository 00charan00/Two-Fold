package com.twofold.app.domain

import com.twofold.app.domain.model.ImportantDate
import com.twofold.app.domain.model.ImportantDateEdit
import com.twofold.app.domain.model.ImportantDateKind
import com.twofold.app.domain.model.ImportantDateValidationError
import com.twofold.app.domain.model.ImportantDates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ImportantDatesTest {
    private fun date(
        id: String,
        on: String,
        kind: ImportantDateKind = ImportantDateKind.ANNIVERSARY,
        yearly: Boolean = true,
        title: String = id,
    ) = ImportantDate(id, kind, title, LocalDate.parse(on), yearly, "me", Instant.EPOCH, Instant.EPOCH, false)

    private fun edit(
        title: String = "Us",
        on: String = "2024-02-14",
        kind: ImportantDateKind = ImportantDateKind.ANNIVERSARY,
        yearly: Boolean = false,
    ) = ImportantDateEdit(kind, title, LocalDate.parse(on), yearly)

    private val today = LocalDate.of(2027, 3, 10)

    @Test
    fun nextOccurrence_yearlyThisYearOrNextYear() {
        assertEquals(LocalDate.of(2027, 3, 10), ImportantDates.nextOccurrence(date("a", "2020-03-10"), today))
        assertEquals(LocalDate.of(2027, 5, 1), ImportantDates.nextOccurrence(date("a", "2020-05-01"), today))
        assertEquals(LocalDate.of(2028, 1, 2), ImportantDates.nextOccurrence(date("a", "2020-01-02"), today))
    }

    @Test
    fun nextOccurrence_leapDayFallsOnTheTwentyEighthInOtherYears() {
        val leap = date("l", "2024-02-29")
        assertEquals(LocalDate.of(2028, 2, 29), ImportantDates.nextOccurrence(leap, LocalDate.of(2027, 3, 1)))
        assertEquals(LocalDate.of(2027, 2, 28), ImportantDates.nextOccurrence(leap, LocalDate.of(2027, 2, 1)))
    }

    @Test
    fun nextOccurrence_oneOffIsNullOncePast_andYearlyNotStartedYetIsItsOwnDate() {
        assertNull(ImportantDates.nextOccurrence(date("o", "2027-03-09", yearly = false), today))
        assertEquals(today, ImportantDates.nextOccurrence(date("o", "2027-03-10", yearly = false), today))
        assertEquals(LocalDate.of(2030, 1, 1), ImportantDates.nextOccurrence(date("f", "2030-01-01"), today))
    }

    @Test
    fun upcoming_isSortedLimitedAndSkipsTogetherSince() {
        val items = listOf(
            date("far", "2020-12-25"),
            date("soon", "2020-03-12"),
            date("today", "2020-03-10"),
            date("together_since", "2020-03-11", kind = ImportantDateKind.TOGETHER, yearly = false),
        )
        val result = ImportantDates.upcoming(items, today, withinDays = 60)
        assertEquals(listOf("today", "soon"), result.map { it.item.id })
        assertEquals(listOf(0, 2), result.map { it.daysAway })
        assertEquals(listOf(7, 7), result.map { it.turning })
    }

    @Test
    fun togetherFor_countsYearsMonthsDaysAndTotal() {
        val t = ImportantDates.togetherFor(LocalDate.of(2024, 12, 5), LocalDate.of(2027, 3, 10))!!
        assertEquals(2, t.years)
        assertEquals(3, t.months)
        assertEquals(5, t.days)
        assertEquals(positiveDays("2024-12-05", "2027-03-10"), t.totalDays)
        assertNull(ImportantDates.togetherFor(LocalDate.of(2027, 3, 11), today))
        assertEquals(0L, ImportantDates.togetherFor(today, today)!!.totalDays)
    }

    private fun positiveDays(from: String, to: String): Long = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.parse(from), LocalDate.parse(to))

    @Test
    fun togetherAnniversary_onlyOnTheDayInALaterYear() {
        assertTrue(ImportantDates.isTogetherAnniversary(LocalDate.of(2024, 3, 10), today))
        assertFalse(ImportantDates.isTogetherAnniversary(LocalDate.of(2027, 3, 10), today)) // the day itself, not an anniversary
        assertFalse(ImportantDates.isTogetherAnniversary(LocalDate.of(2024, 3, 11), today))
    }

    @Test
    fun occurrencesBetween_yearlyAcrossYearsAndOneOffs_withoutTogether() {
        val items = listOf(
            date("y", "2020-01-05"),
            date("once", "2027-01-20", yearly = false),
            date("together_since", "2020-01-06", kind = ImportantDateKind.TOGETHER, yearly = false),
        )
        val found = ImportantDates.occurrencesBetween(items, LocalDate.of(2026, 12, 20), LocalDate.of(2027, 1, 31))
        assertEquals(listOf("y" to LocalDate.of(2027, 1, 5), "once" to LocalDate.of(2027, 1, 20)), found.map { it.first.id to it.second })
    }

    @Test
    fun validate_titleAndTogetherInTheFuture() {
        assertNull(ImportantDates.validate(edit(), today))
        assertEquals(ImportantDateValidationError.TitleEmpty, ImportantDates.validate(edit(title = "  "), today))
        assertEquals(ImportantDateValidationError.TitleTooLong, ImportantDates.validate(edit(title = "x".repeat(61)), today))
        val future = edit(kind = ImportantDateKind.TOGETHER, on = "2027-03-11")
        assertEquals(ImportantDateValidationError.TogetherInFuture, ImportantDates.validate(future, today))
        assertNull(ImportantDates.validate(edit(on = "2030-01-01"), today)) // an anniversary may be planned ahead
    }

    @Test
    fun normalize_forcesYearlyForAnniversariesAndBirthdays_neverForTogether() {
        assertTrue(ImportantDates.normalize(edit(kind = ImportantDateKind.BIRTHDAY, yearly = false)).yearly)
        assertTrue(ImportantDates.normalize(edit(kind = ImportantDateKind.ANNIVERSARY, yearly = false)).yearly)
        assertFalse(ImportantDates.normalize(edit(kind = ImportantDateKind.TOGETHER, yearly = true)).yearly)
        assertTrue(ImportantDates.normalize(edit(kind = ImportantDateKind.CUSTOM, yearly = true)).yearly)
        assertFalse(ImportantDates.normalize(edit(kind = ImportantDateKind.CUSTOM, yearly = false)).yearly)
        assertEquals("Us", ImportantDates.normalize(edit(title = "  Us  ")).title)
    }
}
