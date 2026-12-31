package com.twofold.app.data.importantdates

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.approvals.PassThroughGate
import com.twofold.app.data.approvals.RecordingGate
import com.twofold.app.data.local.ImportantDateDao
import com.twofold.app.data.local.ImportantDateEntity
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.domain.model.ImportantDateEdit
import com.twofold.app.domain.model.ImportantDateException
import com.twofold.app.domain.model.ImportantDateKind
import com.twofold.app.domain.model.ImportantDateValidationError
import com.twofold.app.domain.model.ImportantDates
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class ImportantDateRepositoryImplTest {

    private class FakeDao : ImportantDateDao {
        val rows = MutableStateFlow<Map<String, ImportantDateEntity>>(emptyMap())
        override fun observeAll(coupleId: String): Flow<List<ImportantDateEntity>> =
            rows.map { m -> m.values.filter { it.coupleId == coupleId } }
        override suspend fun getEverything(): List<ImportantDateEntity> = rows.value.values.toList()
        override fun observeEverything(): Flow<List<ImportantDateEntity>> = rows.map { it.values.toList() }
        override suspend fun get(id: String): ImportantDateEntity? = rows.value[id]
        override suspend fun upsert(entity: ImportantDateEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<ImportantDateEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIdsAll(coupleId: String): List<String> =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.id }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    private class FakeRemote : ImportantDateRemote {
        val creates = mutableListOf<ImportantDateEntity>()
        val updates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val deletes = mutableListOf<String>()
        var failure: Exception? = null
        private fun write() = RemoteWrite { failure?.let { throw it } }
        override fun create(space: ActiveSpace, entity: ImportantDateEntity): RemoteWrite = write().also { creates += entity }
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

    private val now = Instant.parse("2027-03-10T08:00:00Z")
    private val dao = FakeDao()
    private val remote = FakeRemote()
    private val reporter = FakeReporter()
    private val holder = ActiveSpaceHolder().also { it.set(ActiveSpace("couple1", "alice")) }

    private fun TestScope.repo(gate: com.twofold.app.data.approvals.DeleteGate = PassThroughGate) = ImportantDateRepositoryImpl(
        dao, remote, holder, gate, WriteTracker(reporter, backgroundScope), Clock.fixed(now, ZoneId.of("UTC")),
    )

    private fun edit(
        title: String = "Our anniversary",
        on: String = "2024-02-14",
        kind: ImportantDateKind = ImportantDateKind.ANNIVERSARY,
        yearly: Boolean = false,
    ) = ImportantDateEdit(kind, title, LocalDate.parse(on), yearly)

    @Test
    fun create_savesLocallyAsPending_andSendsOneRemoteWrite() = runTest {
        val id = repo().create(edit(title = "  Our day  ")).getOrThrow()

        val saved = dao.rows.value.getValue(id)
        assertEquals("Our day", saved.title)
        assertEquals("2024-02-14", saved.date)
        assertEquals("couple1", saved.coupleId)
        assertEquals("alice", saved.createdBy)
        assertTrue(saved.pendingSync)
        assertEquals(listOf(saved), remote.creates)
    }

    @Test
    fun anniversariesAndBirthdaysAlwaysRepeat_customFollowsTheChoice() = runTest {
        val repo = repo()
        val anniversary = repo.create(edit(yearly = false)).getOrThrow()
        val custom = repo.create(edit(kind = ImportantDateKind.CUSTOM, yearly = false)).getOrThrow()
        assertTrue(dao.rows.value.getValue(anniversary).yearly)
        assertFalse(dao.rows.value.getValue(custom).yearly)
    }

    @Test
    fun create_withInvalidInput_orNoSpace_writesNothing() = runTest {
        val repo = repo()
        val empty = repo.create(edit(title = "  "))
        assertEquals(ImportantDateValidationError.TitleEmpty, (empty.exceptionOrNull() as ImportantDateException.Invalid).error)
        val long = repo.create(edit(title = "x".repeat(61)))
        assertEquals(ImportantDateValidationError.TitleTooLong, (long.exceptionOrNull() as ImportantDateException.Invalid).error)
        holder.set(null)
        assertTrue(repo.create(edit()).exceptionOrNull() is ImportantDateException.NoActiveSpace)

        assertTrue(dao.rows.value.isEmpty())
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun update_sendsOnlyTheChangedFields_andNoChangeWritesNothing() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        remote.creates.clear()

        repo.update(id, edit(title = "Day we met")).getOrThrow()
        assertEquals(listOf(id to mapOf("title" to "Day we met")), remote.updates)

        remote.updates.clear()
        repo.update(id, edit(title = "Day we met")).getOrThrow()
        assertTrue(remote.updates.isEmpty())
    }

    @Test
    fun update_neverChangesTheKind_andUnknownIdIsNotFound() = runTest {
        val repo = repo()
        val id = repo.create(edit(kind = ImportantDateKind.BIRTHDAY)).getOrThrow()
        repo.update(id, edit(kind = ImportantDateKind.CUSTOM, title = "Renamed")).getOrThrow()

        assertEquals("birthday", dao.rows.value.getValue(id).kind)
        assertFalse(remote.updates.single().second.containsKey("kind"))
        assertTrue(repo.update("nope", edit()).exceptionOrNull() is ImportantDateException.NotFound)
    }

    @Test
    fun togetherSince_isOneRecordWithAFixedId_createdOnceThenUpdated() = runTest {
        val repo = repo()
        repo.setTogetherSince(LocalDate.of(2024, 12, 5)).getOrThrow()
        val saved = dao.rows.value.getValue(ImportantDates.TOGETHER_ID)
        assertEquals("together", saved.kind)
        assertFalse(saved.yearly)
        assertEquals(1, remote.creates.size)

        repo.setTogetherSince(LocalDate.of(2024, 12, 6)).getOrThrow()
        assertEquals(1, dao.rows.value.size)
        assertEquals(1, remote.creates.size)
        assertEquals(listOf(ImportantDates.TOGETHER_ID to mapOf("date" to "2024-12-06")), remote.updates)

        remote.updates.clear()
        repo.setTogetherSince(LocalDate.of(2024, 12, 6)).getOrThrow()
        assertTrue(remote.updates.isEmpty())
    }

    @Test
    fun togetherSince_cannotBeInTheFuture_andCreateRoutesTogetherToTheSameRecord() = runTest {
        val repo = repo()
        val future = repo.setTogetherSince(LocalDate.of(2027, 3, 11))
        assertEquals(ImportantDateValidationError.TogetherInFuture, (future.exceptionOrNull() as ImportantDateException.Invalid).error)
        assertTrue(dao.rows.value.isEmpty())

        val id = repo.create(edit(kind = ImportantDateKind.TOGETHER, on = "2024-01-01")).getOrThrow()
        assertEquals(ImportantDates.TOGETHER_ID, id)
        assertEquals(1, dao.rows.value.size)
    }

    @Test
    fun delete_asksTheGate_asASharedItem_andRemovesOnlyWhenItLetsItThrough() = runTest {
        val gate = RecordingGate()
        val repo = repo(gate)
        val id = repo.create(edit()).getOrThrow()

        repo.delete(id).getOrThrow()
        assertEquals(listOf(RecordingGate.Call(DeletableKind.IMPORTANT_DATE, id, "Our anniversary", shared = true)), gate.calls)
        assertTrue(dao.rows.value.containsKey(id)) // asked, not deleted
        assertTrue(remote.deletes.isEmpty())

        val open = repo()
        open.delete(id).getOrThrow()
        assertFalse(dao.rows.value.containsKey(id))
        assertEquals(listOf(id), remote.deletes)
        assertTrue(open.delete(id).exceptionOrNull() is ImportantDateException.NotFound)
    }

    @Test
    fun aRejectedWrite_isReportedToTheSyncStatus() = runTest {
        remote.failure = IllegalStateException("denied")
        repo().create(edit()).getOrThrow()
        runCurrent()
        assertEquals(1, reporter.writeFailures.size)
    }

    @Test
    fun observeAll_isEmptyWithoutASpace_andSkipsUnreadableRows() = runTest {
        val repo = repo()
        holder.set(null)
        assertTrue(repo.observeAll().first().isEmpty())
        holder.set(ActiveSpace("couple1", "alice"))
        repo.create(edit()).getOrThrow()
        dao.upsert(ImportantDateEntity("bad", "couple1", "party", "x", "2024-01-01", false, "alice", 0, 0, false))
        dao.upsert(ImportantDateEntity("bad2", "couple1", "custom", "x", "not-a-date", false, "alice", 0, 0, false))

        val shown = repo.observeAll().first()
        assertEquals(1, shown.size)
        assertEquals("Our anniversary", shown.single().title)
        assertNull(repo.get("bad"))
    }
}
