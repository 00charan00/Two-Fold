package com.twofold.app.data.reminders

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.data.local.ReminderDao
import com.twofold.app.data.local.ReminderEntity
import com.twofold.app.domain.model.Recurrence
import com.twofold.app.domain.model.RecurrenceUnit
import com.twofold.app.domain.model.ReminderDraft
import com.twofold.app.domain.model.ReminderEdit
import com.twofold.app.domain.model.ReminderException
import com.twofold.app.domain.model.ReminderScope
import com.twofold.app.domain.model.ReminderValidationError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ReminderRepositoryImplTest {

    private class FakeDao : ReminderDao {
        val rows = MutableStateFlow<Map<String, ReminderEntity>>(emptyMap())
        override fun observeAll(coupleId: String): Flow<List<ReminderEntity>> =
            rows.map { m -> m.values.filter { it.coupleId == coupleId }.sortedBy { it.dueAtMs } }
        override fun observeEverything(): Flow<List<ReminderEntity>> = rows.map { it.values.toList() }
        override suspend fun getEverything(): List<ReminderEntity> = rows.value.values.toList()
        override fun observe(id: String): Flow<ReminderEntity?> = rows.map { it[id] }
        override suspend fun get(id: String): ReminderEntity? = rows.value[id]
        override suspend fun upsert(entity: ReminderEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<ReminderEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String, scope: String): List<String> =
            rows.value.values.filter { it.coupleId == coupleId && it.scope == scope && !it.pendingSync }.map { it.id }
        override suspend fun confirmedIdsAll(coupleId: String): List<String> =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.id }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    private class FakeRemote : ReminderRemote {
        val creates = mutableListOf<ReminderEntity>()
        val updates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val deletes = mutableListOf<String>()
        var failure: Exception? = null
        private fun write() = RemoteWrite { failure?.let { throw it } }
        override fun create(space: ActiveSpace, entity: ReminderEntity): RemoteWrite = write().also { creates += entity }
        override fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite =
            write().also { updates += id to changes }
        override fun delete(space: ActiveSpace, id: String): RemoteWrite = write().also { deletes += id }
    }

    private class FakeReporter : SyncReporter {
        val writeFailures = mutableListOf<Throwable>()
        override fun reportWriteFailure(error: Throwable) {
            writeFailures += error
        }
        override fun reportListenerFailure(error: Throwable) = Unit
        override fun reportUnreadable(count: Int) = Unit
        override fun listenerRecovered() = Unit
    }

    private val now = Instant.parse("2027-01-01T08:00:00Z")
    private val due = Instant.parse("2027-01-02T09:00:00Z")
    private val dao = FakeDao()
    private val remote = FakeRemote()
    private val reporter = FakeReporter()
    private val holder = ActiveSpaceHolder().also { it.set(ActiveSpace("couple1", "alice")) }

    private fun TestScope.repo() = ReminderRepositoryImpl(
        dao, remote, holder, com.twofold.app.data.approvals.PassThroughGate, reporter, Clock.fixed(now, ZoneOffset.UTC), backgroundScope,
    )

    private fun edit(title: String = "Pay rent") = ReminderEdit(title, "", due, Recurrence.NONE, 0)

    @Test
    fun create_savesLocallyAsPending_andSendsExactlyOneRemoteWrite() = runTest {
        val repo = repo()
        val id = repo.create(ReminderDraft(ReminderScope.SHARED, edit(" Pay rent "))).getOrThrow()

        val saved = dao.rows.value.getValue(id)
        assertEquals("Pay rent", saved.title)
        assertEquals("shared", saved.scope)
        assertEquals("alice", saved.ownerUid)
        assertEquals("alice", saved.createdBy)
        assertEquals(due.toEpochMilli(), saved.anchorAtMs)
        assertTrue("must be pending until the server confirms", saved.pendingSync)
        assertEquals(listOf(saved), remote.creates)
    }

    @Test
    fun create_withInvalidTitle_writesNothing() = runTest {
        val result = repo().create(ReminderDraft(ReminderScope.PERSONAL, edit("  ")))
        val error = result.exceptionOrNull() as ReminderException.Invalid
        assertEquals(ReminderValidationError.TitleEmpty, error.error)
        assertTrue(dao.rows.value.isEmpty())
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun create_withoutAnActiveSpace_fails() = runTest {
        holder.set(null)
        val result = repo().create(ReminderDraft(ReminderScope.SHARED, edit()))
        assertTrue(result.exceptionOrNull() is ReminderException.NoActiveSpace)
    }

    @Test
    fun update_sendsOnlyChangedFields() = runTest {
        val repo = repo()
        val id = repo.create(ReminderDraft(ReminderScope.SHARED, edit())).getOrThrow()
        repo.update(id, edit().copy(title = "Pay rent now", remindBeforeMinutes = 15)).getOrThrow()

        val (updatedId, changes) = remote.updates.single()
        assertEquals(id, updatedId)
        assertEquals(setOf(ReminderFields.TITLE, ReminderFields.REMIND_BEFORE), changes.keys)
        assertEquals("Pay rent now", dao.rows.value.getValue(id).title)
    }

    @Test
    fun update_withNoRealChange_performsNoWrite() = runTest {
        val repo = repo()
        val id = repo.create(ReminderDraft(ReminderScope.SHARED, edit())).getOrThrow()
        repo.update(id, edit()).getOrThrow()
        assertTrue(remote.updates.isEmpty())
    }

    @Test
    fun thePartnersJustMeReminderCanBeSeenButNotChanged() = runTest {
        val repo = repo()
        val id = repo.create(ReminderDraft(ReminderScope.PERSONAL, edit())).getOrThrow()
        remote.updates.clear()

        // Now the other partner is signed in on this phone's database.
        holder.set(ActiveSpace("couple1", "bob"))
        assertTrue(repo.update(id, edit().copy(title = "Changed")).exceptionOrNull() is ReminderException.NotYours)
        assertTrue(repo.setCompleted(id, true).exceptionOrNull() is ReminderException.NotYours)
        assertTrue(repo.delete(id).exceptionOrNull() is ReminderException.NotYours)
        assertEquals("Pay rent", dao.rows.value.getValue(id).title)
        assertTrue("nothing may be sent to the server", remote.updates.isEmpty() && remote.deletes.isEmpty())

        // Shared reminders stay editable by both, and the owner can still change their own.
        val shared = repo.create(ReminderDraft(ReminderScope.SHARED, edit("Shared one"))).getOrThrow()
        assertTrue(repo.setCompleted(shared, true).isSuccess)
        holder.set(ActiveSpace("couple1", "alice"))
        assertTrue(repo.update(id, edit().copy(title = "Changed")).isSuccess)
    }

    @Test
    fun update_movingTheDueDate_rebasesTheRecurrenceAnchor() = runTest {
        val repo = repo()
        val id = repo.create(
            ReminderDraft(ReminderScope.SHARED, edit().copy(recurrence = Recurrence(RecurrenceUnit.MONTH, 1))),
        ).getOrThrow()
        val newDue = due.plusSeconds(86_400)
        repo.update(id, edit().copy(dueAt = newDue, recurrence = Recurrence(RecurrenceUnit.MONTH, 1))).getOrThrow()

        val row = dao.rows.value.getValue(id)
        assertEquals(newDue.toEpochMilli(), row.dueAtMs)
        assertEquals(newDue.toEpochMilli(), row.anchorAtMs)
    }

    @Test
    fun update_ofUnknownId_isNotFound() = runTest {
        val result = repo().update("missing", edit())
        assertTrue(result.exceptionOrNull() is ReminderException.NotFound)
    }

    @Test
    fun setCompleted_togglesWithTimestamp_andRepeatingTheSameStateWritesNothing() = runTest {
        val repo = repo()
        val id = repo.create(ReminderDraft(ReminderScope.SHARED, edit())).getOrThrow()

        repo.setCompleted(id, true).getOrThrow()
        assertEquals(now.toEpochMilli(), dao.rows.value.getValue(id).completedAtMs)
        assertEquals(1, remote.updates.size)

        repo.setCompleted(id, true).getOrThrow()
        assertEquals("no change, no write", 1, remote.updates.size)

        repo.setCompleted(id, false).getOrThrow()
        assertNull(dao.rows.value.getValue(id).completedAtMs)
        assertEquals(2, remote.updates.size)
    }

    @Test
    fun completingARepeatingReminder_rollsItForward_andKeepsItOpen() = runTest {
        val repo = repo()
        val id = repo.create(
            ReminderDraft(ReminderScope.SHARED, edit().copy(recurrence = Recurrence.DAILY)),
        ).getOrThrow()

        repo.setCompleted(id, true).getOrThrow()

        val row = dao.rows.value.getValue(id)
        assertEquals("still open", false, row.completed)
        assertNull(row.completedAtMs)
        assertEquals("next day, same time", due.plusSeconds(86_400).toEpochMilli(), row.dueAtMs)
        assertEquals("series anchor is unchanged", due.toEpochMilli(), row.anchorAtMs)
        assertEquals(setOf(ReminderFields.DUE_AT), remote.updates.single().second.keys)
    }

    @Test
    fun completingALateRepeatingReminder_skipsMissedOccurrences() = runTest {
        val repo = repo()
        // Due 5 days before "now" and repeating daily: completing it must land after now, not on yesterday.
        val longOverdue = now.minusSeconds(5 * 86_400).plusSeconds(3600)
        val id = repo.create(
            ReminderDraft(ReminderScope.SHARED, edit().copy(dueAt = longOverdue, recurrence = Recurrence.DAILY)),
        ).getOrThrow()

        repo.setCompleted(id, true).getOrThrow()

        val newDue = Instant.ofEpochMilli(dao.rows.value.getValue(id).dueAtMs)
        assertTrue("next occurrence must be in the future", newDue.isAfter(now))
        assertTrue("and within one period", newDue.isBefore(now.plusSeconds(86_400 + 1)))
    }

    @Test
    fun restoreDueDate_undoesARollForward_withoutTouchingTheSeriesAnchor() = runTest {
        val repo = repo()
        val id = repo.create(
            ReminderDraft(ReminderScope.SHARED, edit().copy(recurrence = Recurrence.DAILY)),
        ).getOrThrow()
        repo.setCompleted(id, true).getOrThrow()
        assertEquals(due.plusSeconds(86_400).toEpochMilli(), dao.rows.value.getValue(id).dueAtMs)

        repo.restoreDueDate(id, due).getOrThrow()

        val row = dao.rows.value.getValue(id)
        assertEquals(due.toEpochMilli(), row.dueAtMs)
        assertEquals(due.toEpochMilli(), row.anchorAtMs)
        assertEquals(false, row.completed)
    }

    @Test
    fun finishSeries_stopsRepeatingAndCompletes() = runTest {
        val repo = repo()
        val id = repo.create(
            ReminderDraft(ReminderScope.SHARED, edit().copy(recurrence = Recurrence.MONTHLY)),
        ).getOrThrow()

        repo.finishSeries(id).getOrThrow()

        val row = dao.rows.value.getValue(id)
        assertEquals(true, row.completed)
        assertEquals(now.toEpochMilli(), row.completedAtMs)
        assertEquals("NONE", row.recurrenceUnit)
        assertEquals(1, row.recurrenceInterval)
        assertEquals(
            setOf(
                ReminderFields.COMPLETED, ReminderFields.COMPLETED_AT,
                ReminderFields.RECURRENCE_UNIT, // interval is already 1, so it is not re-sent
            ),
            remote.updates.single().second.keys,
        )
    }

    @Test
    fun restoreAndFinish_onUnknownId_areNotFound() = runTest {
        val repo = repo()
        assertTrue(repo.restoreDueDate("nope", due).exceptionOrNull() is ReminderException.NotFound)
        assertTrue(repo.finishSeries("nope").exceptionOrNull() is ReminderException.NotFound)
    }

    @Test
    fun completingANonRepeatingReminder_marksItCompleted() = runTest {
        val repo = repo()
        val id = repo.create(ReminderDraft(ReminderScope.PERSONAL, edit())).getOrThrow()
        repo.setCompleted(id, true).getOrThrow()
        val row = dao.rows.value.getValue(id)
        assertEquals(true, row.completed)
        assertEquals(due.toEpochMilli(), row.dueAtMs)
    }

    @Test
    fun delete_removesLocallyAndSendsDelete() = runTest {
        val repo = repo()
        val id = repo.create(ReminderDraft(ReminderScope.SHARED, edit())).getOrThrow()
        repo.delete(id).getOrThrow()
        assertTrue(dao.rows.value.isEmpty())
        assertEquals(listOf(id), remote.deletes)
    }

    @Test
    fun aRejectedWrite_isReportedToTheSyncStatus() = runTest {
        remote.failure = IllegalStateException("denied")
        repo().create(ReminderDraft(ReminderScope.SHARED, edit())).getOrThrow()
        runCurrent()
        assertEquals(1, reporter.writeFailures.size)
    }

    @Test
    fun aSuccessfulWrite_reportsNoFailure() = runTest {
        repo().create(ReminderDraft(ReminderScope.SHARED, edit())).getOrThrow()
        runCurrent()
        assertTrue(reporter.writeFailures.isEmpty())
    }

    @Test
    fun observeAll_isEmptyWithoutASpace_andOrderedByDueDateWithOne() = runTest {
        val repo = repo()
        holder.set(null)
        assertTrue(repo.observeAll().first().isEmpty())

        holder.set(ActiveSpace("couple1", "alice"))
        val later = repo.create(ReminderDraft(ReminderScope.SHARED, edit("Later").copy(dueAt = due.plusSeconds(3600)))).getOrThrow()
        val sooner = repo.create(ReminderDraft(ReminderScope.SHARED, edit("Sooner"))).getOrThrow()

        assertEquals(listOf(sooner, later), repo.observeAll().first().map { it.id })
        assertNotNull(repo.observe(sooner).first())
    }
}
