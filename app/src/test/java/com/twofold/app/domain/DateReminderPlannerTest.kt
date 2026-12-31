package com.twofold.app.domain

import com.twofold.app.domain.model.ImportantDate
import com.twofold.app.domain.model.ImportantDateKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class DateReminderPlannerTest {
    private val zone = ZoneId.of("UTC")

    private fun item(
        id: String,
        on: String,
        kind: ImportantDateKind = ImportantDateKind.BIRTHDAY,
        yearly: Boolean = true,
    ) = ImportantDate(id, kind, id, LocalDate.parse(on), yearly, "me", Instant.EPOCH, Instant.EPOCH, false)

    private fun plan(
        items: List<ImportantDate>,
        now: String,
        daysBefore: Int = 1,
        shown: Set<String> = emptySet(),
        enabled: Boolean = true,
    ) = DateReminderPlanner.plan(items, DateReminderSettings(enabled, daysBefore), Instant.parse(now), zone, shown)

    @Test
    fun dueFromNineTheDayBefore_notEarlier() {
        val b = item("b", "2000-06-10")
        assertTrue(plan(listOf(b), "2027-06-09T08:59:00Z").due.isEmpty())
        assertEquals(Instant.parse("2027-06-09T09:00:00Z"), plan(listOf(b), "2027-06-09T08:59:00Z").nextWakeUp)
        val due = plan(listOf(b), "2027-06-09T09:00:00Z").due
        assertEquals(1, due.size)
        assertEquals(1, due.single().daysLeft)
        assertEquals(27, due.single().years)
    }

    @Test
    fun onTheDayOption_firesAtNineOnTheDay_andLateStartersStillGetIt() {
        val b = item("b", "2000-06-10")
        assertEquals(Instant.parse("2027-06-10T09:00:00Z"), plan(listOf(b), "2027-06-09T12:00:00Z", daysBefore = 0).nextWakeUp)
        assertEquals(0, plan(listOf(b), "2027-06-10T22:00:00Z", daysBefore = 0).due.single().daysLeft)
    }

    @Test
    fun shownOnce_thenNextYearGetsAWakeUp() {
        val b = item("b", "2000-06-10")
        val key = DateReminderPlanner.keyFor("b", LocalDate.of(2027, 6, 10), 1)
        val after = plan(listOf(b), "2027-06-09T10:00:00Z", shown = setOf(key))
        assertTrue(after.due.isEmpty())
        assertEquals(Instant.parse("2028-06-09T09:00:00Z"), after.nextWakeUp)
    }

    @Test
    fun skipsPastDayAndDisabledAndTogetherSince() {
        val once = item("o", "2027-06-01", yearly = false)
        assertTrue(plan(listOf(once), "2027-06-02T10:00:00Z").due.isEmpty())
        assertNull(plan(listOf(once), "2027-06-02T10:00:00Z").nextWakeUp)
        assertNull(plan(listOf(item("b", "2000-06-10")), "2027-06-09T10:00:00Z", enabled = false).nextWakeUp)
        val together = item("together_since", "2020-06-10", kind = ImportantDateKind.TOGETHER, yearly = false)
        assertTrue(plan(listOf(together), "2027-06-09T10:00:00Z").due.isEmpty())
        assertNull(plan(listOf(together), "2027-06-09T10:00:00Z").nextWakeUp)
    }

    @Test
    fun oneOffHasNoYears_andDueAreOrderedByDay() {
        val once = item("once", "2027-06-10", kind = ImportantDateKind.CUSTOM, yearly = false)
        val b = item("b", "2000-06-11")
        val result = plan(listOf(b, once), "2027-06-10T10:00:00Z", daysBefore = 1)
        assertEquals(listOf("once", "b"), result.due.map { it.dateId })
        assertNull(result.due.first().years)
        assertNotNull(result.due.last().years)
    }
}
