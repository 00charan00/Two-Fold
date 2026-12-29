package com.twofold.app.domain

import com.twofold.app.domain.model.Recurrence
import com.twofold.app.domain.model.Reminder
import com.twofold.app.domain.model.ReminderScope
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

class ReminderQueriesTest {
    private val zone = ZoneId.of("Asia/Kolkata")
    private fun at(text: String): Instant = LocalDateTime.parse(text).atZone(zone).toInstant()
    private val now = at("2027-01-10T12:00")

    private fun reminder(
        id: String,
        due: String,
        scope: ReminderScope = ReminderScope.SHARED,
        completed: Boolean = false,
        completedAt: String? = null,
    ) = Reminder(
        id = id, scope = scope, ownerUid = "alice", title = id, description = "", dueAt = at(due), anchorAt = at(due),
        recurrence = Recurrence.NONE, remindBeforeMinutes = 0, completed = completed,
        completedAt = completedAt?.let(::at), createdBy = "alice", createdAt = at("2027-01-01T00:00"),
        updatedAt = at("2027-01-01T00:00"), pendingSync = false,
    )

    @Test
    fun filter_bySharedAndMine() {
        val all = listOf(reminder("s", "2027-01-11T09:00"), reminder("p", "2027-01-11T09:00", ReminderScope.PERSONAL))
        assertEquals(listOf("s", "p"), ReminderQueries.filter(all, ReminderScopeFilter.ALL).map { it.id })
        assertEquals(listOf("s"), ReminderQueries.filter(all, ReminderScopeFilter.SHARED).map { it.id })
        assertEquals(listOf("p"), ReminderQueries.filter(all, ReminderScopeFilter.MINE).map { it.id })
    }

    @Test
    fun sections_splitOverdueTodayAndLater_inChronologicalOrder() {
        val sections = ReminderQueries.sections(
            listOf(
                reminder("later-b", "2027-01-12T09:00"),
                reminder("today-evening", "2027-01-10T20:00"),
                reminder("overdue-old", "2027-01-08T09:00"),
                reminder("later-a", "2027-01-11T00:00"),
                reminder("overdue-recent", "2027-01-10T08:00"),
                reminder("today-late-night", "2027-01-10T23:59"),
            ),
            now, zone,
        )
        assertEquals(listOf("overdue-old", "overdue-recent"), sections.overdue.map { it.id })
        assertEquals(listOf("today-evening", "today-late-night"), sections.today.map { it.id })
        assertEquals(listOf("later-a", "later-b"), sections.later.map { it.id })
    }

    @Test
    fun sections_ignoreCompletedReminders() {
        val sections = ReminderQueries.sections(listOf(reminder("done", "2027-01-11T09:00", completed = true)), now, zone)
        assertTrue(sections.isEmpty)
    }

    @Test
    fun sections_useTheCallersTimeZoneForWhatTodayMeans() {
        // 22:00 on the 10th in Kolkata is still the 10th there but already the 11th in Tokyo-style zones east of it.
        val tokyo = ZoneId.of("Asia/Tokyo")
        val item = reminder("x", "2027-01-10T22:00")
        val inKolkata = ReminderQueries.sections(listOf(item), now, zone)
        val inTokyo = ReminderQueries.sections(listOf(item), now, tokyo)
        assertEquals(listOf("x"), inKolkata.today.map { it.id })
        assertEquals(listOf("x"), inTokyo.later.map { it.id })
    }

    @Test
    fun completed_isNewestFirst_usingCompletionTime() {
        val done = ReminderQueries.completed(
            listOf(
                reminder("a", "2027-01-01T09:00", completed = true, completedAt = "2027-01-02T09:00"),
                reminder("b", "2027-01-01T09:00", completed = true, completedAt = "2027-01-05T09:00"),
                reminder("open", "2027-01-11T09:00"),
            ),
        )
        assertEquals(listOf("b", "a"), done.map { it.id })
    }
}
