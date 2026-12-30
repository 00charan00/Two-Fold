package com.twofold.app.data.packing

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.PackingTemplateDao
import com.twofold.app.data.local.PackingTemplateEntity
import com.twofold.app.domain.model.TemplateException
import com.twofold.app.domain.model.TemplateValidationError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class PackingTemplateRepositoryImplTest {

    private class FakeDao : PackingTemplateDao {
        val rows = MutableStateFlow<Map<String, PackingTemplateEntity>>(emptyMap())
        override fun observeAll(coupleId: String): Flow<List<PackingTemplateEntity>> =
            rows.map { m -> m.values.filter { it.coupleId == coupleId } }
        override suspend fun get(id: String): PackingTemplateEntity? = rows.value[id]
        override suspend fun upsert(entity: PackingTemplateEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<PackingTemplateEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String): List<String> =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.id }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    private class FakeRemote : PackingTemplateRemote {
        val creates = mutableListOf<PackingTemplateEntity>()
        val deletes = mutableListOf<String>()
        var failure: Exception? = null
        private fun write() = RemoteWrite { failure?.let { throw it } }
        override fun create(space: ActiveSpace, entity: PackingTemplateEntity): RemoteWrite = write().also { creates += entity }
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

    private fun TestScope.repo() = PackingTemplateRepositoryImpl(
        dao, remote, holder, WriteTracker(reporter, backgroundScope), Clock.fixed(now, ZoneId.of("UTC")),
    )

    @Test
    fun create_cleansTheItems_savesLocallyAsPending_andSendsOneRemoteWrite() = runTest {
        val id = repo().create(" Beach weekend ", listOf(" Sunscreen ", "Towel", "sunscreen", " ")).getOrThrow()

        val saved = dao.rows.value.getValue(id)
        assertEquals("Beach weekend", saved.name)
        assertEquals("Sunscreen\nTowel", saved.itemsText)
        assertEquals("couple1", saved.coupleId)
        assertEquals("alice", saved.createdBy)
        assertTrue(saved.pendingSync)
        assertEquals(listOf(saved), remote.creates)
    }

    @Test
    fun create_withInvalidInput_orNoSpace_writesNothing() = runTest {
        val repo = repo()
        val noName = repo.create("  ", listOf("a"))
        assertEquals(TemplateValidationError.NameEmpty, (noName.exceptionOrNull() as TemplateException.Invalid).error)
        val noItems = repo.create("Beach", listOf(" "))
        assertEquals(TemplateValidationError.NoItems, (noItems.exceptionOrNull() as TemplateException.Invalid).error)
        holder.set(null)
        assertTrue(repo.create("Beach", listOf("a")).exceptionOrNull() is TemplateException.NoActiveSpace)

        assertTrue(dao.rows.value.isEmpty())
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun observeAll_isEmptyWithoutASpace_andMapsItemsBackToAList() = runTest {
        val repo = repo()
        holder.set(null)
        assertTrue(repo.observeAll().first().isEmpty())

        holder.set(ActiveSpace("couple1", "alice"))
        repo.create("Beach", listOf("Sunscreen", "Towel")).getOrThrow()
        val template = repo.observeAll().first().single()
        assertEquals("Beach", template.name)
        assertEquals(listOf("Sunscreen", "Towel"), template.items)
    }

    @Test
    fun delete_removesLocallyAndSendsDelete_andUnknownIdIsNotFound() = runTest {
        val repo = repo()
        val id = repo.create("Beach", listOf("Towel")).getOrThrow()
        repo.delete(id).getOrThrow()
        assertTrue(dao.rows.value.isEmpty())
        assertEquals(listOf(id), remote.deletes)

        assertTrue(repo.delete("missing").exceptionOrNull() is TemplateException.NotFound)
        assertEquals(1, remote.deletes.size)
    }

    @Test
    fun aRejectedWrite_isReportedToTheSyncStatus() = runTest {
        remote.failure = IllegalStateException("denied")
        repo().create("Beach", listOf("Towel")).getOrThrow()
        runCurrent()
        assertEquals(1, reporter.writeFailures.size)
    }
}
