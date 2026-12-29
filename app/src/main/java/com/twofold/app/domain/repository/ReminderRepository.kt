package com.twofold.app.domain.repository

import com.twofold.app.domain.model.Reminder
import com.twofold.app.domain.model.ReminderDraft
import com.twofold.app.domain.model.ReminderEdit
import kotlinx.coroutines.flow.Flow

/**
 * Reminders for the active couple space. Reads come from the local database and update live; writes are
 * saved locally at once (marked `pendingSync`) and synchronised in the background. Failures carry a
 * [com.twofold.app.domain.model.ReminderException].
 */
interface ReminderRepository {
    /** All reminders visible to the current user (shared ones and their own personal ones), soonest due first. */
    fun observeAll(): Flow<List<Reminder>>

    fun observe(id: String): Flow<Reminder?>

    suspend fun get(id: String): Reminder?

    /** Returns the new reminder's ID. */
    suspend fun create(draft: ReminderDraft): Result<String>

    /** Writes only the fields that actually changed; a no-op edit performs no write. */
    suspend fun update(id: String, edit: ReminderEdit): Result<Unit>

    /**
     * Completing a repeating reminder does not complete it: it rolls forward to its next occurrence and stays open.
     * Compare the reminder before and after to tell which happened.
     */
    suspend fun setCompleted(id: String, completed: Boolean): Result<Unit>

    /** Puts a reminder back on [dueAt] (used to undo a roll-forward). The repeat series itself is untouched. */
    suspend fun restoreDueDate(id: String, dueAt: java.time.Instant): Result<Unit>

    /** Completes a repeating reminder for good: it stops repeating and moves to Completed. */
    suspend fun finishSeries(id: String): Result<Unit>

    suspend fun delete(id: String): Result<Unit>
}
