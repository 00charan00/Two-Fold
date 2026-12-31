package com.twofold.app.data.bucket

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.BucketItemDao
import com.twofold.app.data.local.BucketItemEntity
import com.twofold.app.domain.model.BucketCategory
import com.twofold.app.domain.model.BucketDraft
import com.twofold.app.domain.model.BucketEdit
import com.twofold.app.domain.model.BucketException
import com.twofold.app.domain.model.BucketKind
import com.twofold.app.domain.model.BucketPriority
import com.twofold.app.domain.model.BucketValidationError
import com.twofold.app.domain.model.BuiltInCategory
import com.twofold.app.domain.model.ItemScope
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
class BucketRepositoryImplTest {

    private class FakeDao : BucketItemDao {
        val rows = MutableStateFlow<Map<String, BucketItemEntity>>(emptyMap())
        override fun observeAll(coupleId: String): Flow<List<BucketItemEntity>> =
            rows.map { m -> m.values.filter { it.coupleId == coupleId } }
        override suspend fun get(id: String): BucketItemEntity? = rows.value[id]
        override suspend fun upsert(entity: BucketItemEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<BucketItemEntity>) = entities.forEach { upsert(it) }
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

    private class FakeRemote : BucketRemote {
        val creates = mutableListOf<BucketItemEntity>()
        val updates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val deletes = mutableListOf<String>()
        var failure: Exception? = null
        private fun write() = RemoteWrite { failure?.let { throw it } }
        override fun create(space: ActiveSpace, entity: BucketItemEntity): RemoteWrite = write().also { creates += entity }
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

    private fun TestScope.repo(zone: ZoneId = ZoneId.of("UTC")) = BucketRepositoryImpl(
        dao, remote, holder, com.twofold.app.data.approvals.PassThroughGate, WriteTracker(reporter, backgroundScope), Clock.fixed(now, zone),
    )

    private fun edit(title: String = "See the northern lights") = BucketEdit(
        kind = BucketKind.BUCKET,
        title = title,
        category = BucketCategory.BuiltIn(BuiltInCategory.TRAVEL),
        priority = BucketPriority.HIGH,
    )

    @Test
    fun create_savesLocallyAsPending_andSendsOneRemoteWrite() = runTest {
        val id = repo().create(BucketDraft(ItemScope.SHARED, edit(" See the lights "))).getOrThrow()

        val saved = dao.rows.value.getValue(id)
        assertEquals("See the lights", saved.title)
        assertEquals("shared", saved.scope)
        assertEquals("bucket", saved.kind)
        assertEquals("travel", saved.category)
        assertEquals("high", saved.priority)
        assertEquals("alice", saved.createdBy)
        assertTrue("pending until the server confirms", saved.pendingSync)
        assertEquals(listOf(saved), remote.creates)
    }

    @Test
    fun create_storesACustomCategoryAsItsName_andABuiltInLookalikeAsTheBuiltIn() = runTest {
        val repo = repo()
        val custom = repo.create(
            BucketDraft(ItemScope.SHARED, edit().copy(category = BucketCategory.Custom("  Date nights "))),
        ).getOrThrow()
        val lookalike = repo.create(
            BucketDraft(ItemScope.SHARED, edit().copy(category = BucketCategory.Custom("Travel"))),
        ).getOrThrow()
        assertEquals("Date nights", dao.rows.value.getValue(custom).category)
        assertEquals("travel", dao.rows.value.getValue(lookalike).category)
    }

    @Test
    fun targetDate_isStoredAsADateOnlyString_whateverTheTimeZone() = runTest {
        val date = LocalDate.of(2027, 3, 15)
        listOf("Pacific/Kiritimati", "Pacific/Pago_Pago", "UTC").forEach { zone ->
            val id = repo(ZoneId.of(zone)).create(
                BucketDraft(ItemScope.SHARED, edit().copy(targetDate = date)),
            ).getOrThrow()
            assertEquals("2027-03-15", dao.rows.value.getValue(id).targetDate)
        }
    }

    @Test
    fun create_withInvalidInput_writesNothing() = runTest {
        val result = repo().create(BucketDraft(ItemScope.PERSONAL, edit("   ")))
        assertEquals(BucketValidationError.TitleEmpty, (result.exceptionOrNull() as BucketException.Invalid).error)
        assertTrue(dao.rows.value.isEmpty())
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun create_withoutAnActiveSpace_fails() = runTest {
        holder.set(null)
        assertTrue(repo().create(BucketDraft(ItemScope.SHARED, edit())).exceptionOrNull() is BucketException.NoActiveSpace)
    }

    @Test
    fun update_sendsOnlyTheChangedFields() = runTest {
        val repo = repo()
        val id = repo.create(BucketDraft(ItemScope.SHARED, edit())).getOrThrow()
        repo.update(id, edit().copy(priority = BucketPriority.LOW, notes = "ask for the week off")).getOrThrow()

        val (updatedId, changes) = remote.updates.single()
        assertEquals(id, updatedId)
        assertEquals(setOf(BucketFields.PRIORITY, BucketFields.NOTES), changes.keys)
    }

    @Test
    fun update_withNoRealChange_performsNoWrite() = runTest {
        val repo = repo()
        val id = repo.create(BucketDraft(ItemScope.SHARED, edit())).getOrThrow()
        repo.update(id, edit()).getOrThrow()
        assertTrue(remote.updates.isEmpty())
    }

    @Test
    fun update_canSetAndClearTheTargetDate() = runTest {
        val repo = repo()
        val id = repo.create(BucketDraft(ItemScope.SHARED, edit())).getOrThrow()
        repo.update(id, edit().copy(targetDate = LocalDate.of(2027, 6, 1))).getOrThrow()
        assertEquals("2027-06-01", dao.rows.value.getValue(id).targetDate)
        repo.update(id, edit()).getOrThrow()
        assertNull(dao.rows.value.getValue(id).targetDate)
        assertEquals(2, remote.updates.size)
    }

    @Test
    fun update_ofUnknownId_isNotFound() = runTest {
        assertTrue(repo().update("missing", edit()).exceptionOrNull() is BucketException.NotFound)
    }

    @Test
    fun setCompleted_togglesWithTimestamp_andRepeatingTheSameStateWritesNothing() = runTest {
        val repo = repo()
        val id = repo.create(BucketDraft(ItemScope.SHARED, edit())).getOrThrow()

        repo.setCompleted(id, true).getOrThrow()
        assertEquals(now.toEpochMilli(), dao.rows.value.getValue(id).completedAtMs)
        assertEquals(true, dao.rows.value.getValue(id).completed)
        assertEquals(1, remote.updates.size)

        repo.setCompleted(id, true).getOrThrow()
        assertEquals("no change, no write", 1, remote.updates.size)

        repo.setCompleted(id, false).getOrThrow()
        assertNull(dao.rows.value.getValue(id).completedAtMs)
        assertEquals(2, remote.updates.size)
    }

    @Test
    fun delete_removesLocallyAndSendsDelete() = runTest {
        val repo = repo()
        val id = repo.create(BucketDraft(ItemScope.SHARED, edit())).getOrThrow()
        repo.delete(id).getOrThrow()
        assertTrue(dao.rows.value.isEmpty())
        assertEquals(listOf(id), remote.deletes)
    }

    @Test
    fun aRejectedWrite_isReportedToTheSyncStatus() = runTest {
        remote.failure = IllegalStateException("denied")
        repo().create(BucketDraft(ItemScope.SHARED, edit())).getOrThrow()
        runCurrent()
        assertEquals(1, reporter.writeFailures.size)
    }

    @Test
    fun observeAll_isEmptyWithoutASpace_andDomainMappedWithOne() = runTest {
        val repo = repo()
        holder.set(null)
        assertTrue(repo.observeAll().first().isEmpty())

        holder.set(ActiveSpace("couple1", "alice"))
        val id = repo.create(
            BucketDraft(ItemScope.PERSONAL, edit().copy(targetDate = LocalDate.of(2027, 3, 15))),
        ).getOrThrow()
        val item = repo.observeAll().first().single()
        assertEquals(id, item.id)
        assertEquals(ItemScope.PERSONAL, item.scope)
        assertEquals(LocalDate.of(2027, 3, 15), item.targetDate)
        assertEquals(BucketCategory.BuiltIn(BuiltInCategory.TRAVEL), item.category)
    }
}
