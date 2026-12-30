package com.twofold.app.domain

import com.twofold.app.domain.model.Recurrence
import com.twofold.app.domain.model.Reminder
import com.twofold.app.domain.model.ReminderScope
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/** A partner's "just me" reminders are visible but must never ring on this phone. */
class JustMeVisibilityTest {
    private fun reminder(id: String, scope: ReminderScope, owner: String) = Reminder(
        id = id, scope = scope, ownerUid = owner, title = id, description = "", dueAt = Instant.EPOCH, anchorAt = Instant.EPOCH,
        recurrence = Recurrence.NONE, remindBeforeMinutes = 0, completed = false, completedAt = null, createdBy = owner,
        createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH, pendingSync = false,
    )

    private val all = listOf(
        reminder("shared-by-me", ReminderScope.SHARED, "alice"),
        reminder("shared-by-partner", ReminderScope.SHARED, "bob"),
        reminder("mine", ReminderScope.PERSONAL, "alice"),
        reminder("partners", ReminderScope.PERSONAL, "bob"),
    )

    @Test
    fun onlySharedAndMyOwnReminderRing() {
        assertEquals(listOf("shared-by-me", "shared-by-partner", "mine"), ReminderQueries.alertable(all, "alice").map { it.id })
        assertEquals(listOf("shared-by-me", "shared-by-partner", "partners"), ReminderQueries.alertable(all, "bob").map { it.id })
    }

    @Test
    fun withNoKnownPersonOnlySharedRing() {
        assertEquals(listOf("shared-by-me", "shared-by-partner"), ReminderQueries.alertable(all, null).map { it.id })
    }
}
