package com.twofold.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class DatesTest {
    @Test fun dayPluralisation() {
        assertEquals("0 days", Dates.days(0))
        assertEquals("1 day", Dates.days(1))
        assertEquals("1 day", Dates.days(-1))
        assertEquals("2 days", Dates.days(2))
        assertEquals("14 days", Dates.days(-14))
    }

    @Test fun formattersFollowTheGivenLocale() {
        val d = LocalDate.of(2026, 3, 5)
        assertEquals("5 Mar 2026", d.format(Dates.medium(Locale.ENGLISH)))
        assertEquals("5 Mar", d.format(Dates.dayMonth(Locale.ENGLISH)))
        assertEquals("March 2026", d.format(Dates.monthYear(Locale.ENGLISH)))
        assertEquals("March", Dates.monthName(3, Locale.ENGLISH))
    }

    @Test fun parsingIsStrict() {
        assertEquals(LocalDate.of(2026, 3, 5), Dates.parse("2026-03-05"))
        assertEquals(null, Dates.parseOrNull("5 March"))
        assertEquals(null, Dates.parseOrNull(null))
    }
}
