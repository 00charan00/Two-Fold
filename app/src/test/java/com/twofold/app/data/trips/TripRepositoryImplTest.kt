package com.twofold.app.data.trips

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.TripDao
import com.twofold.app.data.local.TripEntity
import com.twofold.app.domain.model.TripEdit
import com.twofold.app.domain.model.TripException
import com.twofold.app.domain.model.TripValidationError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class TripRepositoryImplTest {

    private class FakeDao : TripDao {
        val rows = MutableStateFlow<Map<String, TripEntity>>(emptyMap())
        override fun observeAll(coupleId: String): Flow<List<TripEntity>> =
            rows.map { m -> m.values.filter { it.coupleId == coupleId } }
        override fun observe(id: String): Flow<TripEntity?> = rows.map { it[id] }
        override suspend fun get(id: String): TripEntity? = rows.value[id]
        override suspend fun upsert(entity: TripEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<TripEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String): List<String> =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.id }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    private class FakeRemote : TripRemote {
        val creates = mutableListOf<TripEntity>()
        val updates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val deletes = mutableListOf<String>()
        var failure: Exception? = null
        private fun write() = RemoteWrite { failure?.let { throw it } }
        override fun create(space: ActiveSpace, entity: TripEntity): RemoteWrite = write().also { creates += entity }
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
    private val dao = FakeDao()
    private val remote = FakeRemote()
    private val reporter = FakeReporter()
    private val holder = ActiveSpaceHolder().also { it.set(ActiveSpace("couple1", "alice")) }

    /** Records the trips a cascade was asked to clean up, and whether the trip still existed at that moment. */
    private val cascadeCalls = mutableListOf<Pair<String, Boolean>>()
    private val cascade = TripCascade { _, tripId -> cascadeCalls += tripId to (dao.get(tripId) != null) }

    private fun TestScope.repo(zone: ZoneId = ZoneId.of("UTC")) = TripRepositoryImpl(
        dao, remote, holder, com.twofold.app.data.approvals.PassThroughGate, WriteTracker(reporter, backgroundScope), Clock.fixed(now, zone), setOf(cascade),
    )

    private fun edit(
        name: String = "Summer in Lisbon",
        start: LocalDate = LocalDate.of(2027, 7, 1),
        end: LocalDate = LocalDate.of(2027, 7, 8),
    ) = TripEdit(name = name, destination = "Lisbon", startDate = start, endDate = end)

    @Test
    fun create_savesLocallyAsPending_andSendsOneRemoteWrite() = runTest {
        val id = repo().create(edit(" Summer in Lisbon ")).getOrThrow()

        val saved = dao.rows.value.getValue(id)
        assertEquals("Summer in Lisbon", saved.name)
        assertEquals("Lisbon", saved.destination)
        assertEquals("alice", saved.createdBy)
        assertEquals("couple1", saved.coupleId)
        assertTrue("pending until the server confirms", saved.pendingSync)
        assertEquals(listOf(saved), remote.creates)
    }

    @Test
    fun dates_areStoredAsDateOnlyStrings_whateverTheTimeZone() = runTest {
        listOf("Pacific/Kiritimati", "Pacific/Pago_Pago", "UTC").forEach { zone ->
            val id = repo(ZoneId.of(zone)).create(edit()).getOrThrow()
            val saved = dao.rows.value.getValue(id)
            assertEquals("2027-07-01", saved.startDate)
            assertEquals("2027-07-08", saved.endDate)
        }
    }

    @Test
    fun create_withInvalidInput_writesNothing() = runTest {
        val blank = repo().create(edit(name = "  "))
        assertEquals(TripValidationError.NameEmpty, (blank.exceptionOrNull() as TripException.Invalid).error)

        val backwards = repo().create(edit(start = LocalDate.of(2027, 7, 8), end = LocalDate.of(2027, 7, 1)))
        assertEquals(TripValidationError.EndBeforeStart, (backwards.exceptionOrNull() as TripException.Invalid).error)

        assertTrue(dao.rows.value.isEmpty())
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun create_withoutAnActiveSpace_fails() = runTest {
        holder.set(null)
        assertTrue(repo().create(edit()).exceptionOrNull() is TripException.NoActiveSpace)
    }

    @Test
    fun update_sendsOnlyTheChangedFields() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.update(id, edit(end = LocalDate.of(2027, 7, 10))).getOrThrow()

        val (updatedId, changes) = remote.updates.single()
        assertEquals(id, updatedId)
        assertEquals(setOf(TripFields.END_DATE), changes.keys)
        assertEquals("2027-07-10", dao.rows.value.getValue(id).endDate)
    }

    @Test
    fun update_withNoRealChange_performsNoWrite() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.update(id, edit()).getOrThrow()
        assertTrue(remote.updates.isEmpty())
    }

    @Test
    fun update_withInvalidInput_changesNothing() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        val result = repo.update(id, edit(start = LocalDate.of(2027, 8, 1)))
        assertTrue(result.exceptionOrNull() is TripException.Invalid)
        assertEquals("2027-07-01", dao.rows.value.getValue(id).startDate)
        assertTrue(remote.updates.isEmpty())
    }

    @Test
    fun update_ofUnknownId_isNotFound() = runTest {
        assertTrue(repo().update("missing", edit()).exceptionOrNull() is TripException.NotFound)
    }

    @Test
    fun delete_removesLocallyAndSendsDelete() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.delete(id).getOrThrow()
        assertTrue(dao.rows.value.isEmpty())
        assertEquals(listOf(id), remote.deletes)
    }

    @Test
    fun delete_letsEveryCascadeCleanUpFirst_whileTheTripStillExists() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.delete(id).getOrThrow()
        assertEquals(listOf(id to true), cascadeCalls)
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun delete_ofUnknownId_runsNoCascade() = runTest {
        repo().delete("missing")
        assertTrue(cascadeCalls.isEmpty())
    }

    @Test
    fun delete_ofUnknownId_isNotFound_andSendsNothing() = runTest {
        assertTrue(repo().delete("missing").exceptionOrNull() is TripException.NotFound)
        assertTrue(remote.deletes.isEmpty())
    }

    @Test
    fun aRejectedWrite_isReportedToTheSyncStatus() = runTest {
        remote.failure = IllegalStateException("denied")
        repo().create(edit()).getOrThrow()
        runCurrent()
        assertEquals(1, reporter.writeFailures.size)
    }

    @Test
    fun observeAll_isEmptyWithoutASpace_andDomainMappedWithOne() = runTest {
        val repo = repo()
        holder.set(null)
        assertTrue(repo.observeAll().first().isEmpty())

        holder.set(ActiveSpace("couple1", "alice"))
        val id = repo.create(edit()).getOrThrow()
        val trip = repo.observeAll().first().single()
        assertEquals(id, trip.id)
        assertEquals(LocalDate.of(2027, 7, 1), trip.startDate)
        assertEquals(8, trip.durationDays)
    }

    @Test
    fun observe_emitsTheTripThenNullWhenItIsDeleted() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        assertEquals(id, repo.observe(id).first()?.id)
        repo.delete(id).getOrThrow()
        assertNull(repo.observe(id).first())
    }

    @Test
    fun aRowWithUnreadableDates_isSkippedInsteadOfCrashingTheList() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        dao.upsert(dao.rows.value.getValue(id).copy(id = "bad", startDate = "not-a-date"))
        assertEquals(listOf(id), repo.observeAll().first().map { it.id })
    }
}
