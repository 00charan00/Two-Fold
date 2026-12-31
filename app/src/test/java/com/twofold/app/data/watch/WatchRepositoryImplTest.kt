package com.twofold.app.data.watch

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.WatchItemDao
import com.twofold.app.data.local.WatchItemEntity
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.WatchDraft
import com.twofold.app.domain.model.WatchEdit
import com.twofold.app.domain.model.WatchException
import com.twofold.app.domain.model.WatchStatus
import com.twofold.app.domain.model.WatchType
import com.twofold.app.domain.model.WatchValidationError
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
class WatchRepositoryImplTest {

    private class FakeDao : WatchItemDao {
        val rows = MutableStateFlow<Map<String, WatchItemEntity>>(emptyMap())
        override fun observeAll(coupleId: String): Flow<List<WatchItemEntity>> =
            rows.map { m -> m.values.filter { it.coupleId == coupleId } }
        override suspend fun get(id: String): WatchItemEntity? = rows.value[id]
        override suspend fun upsert(entity: WatchItemEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<WatchItemEntity>) = entities.forEach { upsert(it) }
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

    private class FakeRemote : WatchRemote {
        val creates = mutableListOf<WatchItemEntity>()
        val updates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val deletes = mutableListOf<String>()
        var failure: Exception? = null
        private fun write() = RemoteWrite { failure?.let { throw it } }
        override fun create(space: ActiveSpace, entity: WatchItemEntity): RemoteWrite = write().also { creates += entity }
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

    private fun TestScope.repo() = WatchRepositoryImpl(
        dao, remote, holder, com.twofold.app.data.approvals.PassThroughGate, WriteTracker(reporter, backgroundScope), Clock.fixed(now, ZoneId.of("UTC")),
    )

    private suspend fun WatchRepositoryImpl.create(edit: WatchEdit): Result<String> = create(WatchDraft(ItemScope.SHARED, edit))

    private fun edit(
        title: String = "Dune",
        status: WatchStatus = WatchStatus.WANT,
        rating: Int = 0,
        watchedOn: LocalDate? = null,
    ) = WatchEdit(
        title = title,
        type = WatchType.MOVIE,
        genre = "Sci-fi",
        language = "English",
        platform = "Prime",
        releaseYear = 2021,
        status = status,
        rating = rating,
        watchedOn = watchedOn,
    )

    private val may4 = LocalDate.of(2027, 5, 4)

    @Test
    fun create_savesLocallyAsPending_andSendsOneRemoteWrite() = runTest {
        val id = repo().create(edit(" Dune ")).getOrThrow()

        val saved = dao.rows.value.getValue(id)
        assertEquals("Dune", saved.title)
        assertEquals("movie", saved.type)
        assertEquals("want", saved.status)
        assertEquals(2021, saved.releaseYear)
        assertEquals("alice", saved.createdBy)
        assertEquals("couple1", saved.coupleId)
        assertTrue("pending until the server confirms", saved.pendingSync)
        assertEquals(listOf(saved), remote.creates)
    }

    @Test
    fun create_recordsTheChosenScope_andTheOwner() = runTest {
        val repo = repo()
        val shared = repo.create(WatchDraft(ItemScope.SHARED, edit())).getOrThrow()
        val mine = repo.create(WatchDraft(ItemScope.PERSONAL, edit(title = "Secret"))).getOrThrow()

        assertEquals("shared", dao.rows.value.getValue(shared).scope)
        assertEquals("personal", dao.rows.value.getValue(mine).scope)
        assertEquals("alice", dao.rows.value.getValue(mine).ownerUid)
    }

    @Test
    fun create_dropsARatingAndDateThatDoNotApplyToWantToWatch() = runTest {
        val id = repo().create(edit(status = WatchStatus.WANT, rating = 4, watchedOn = may4)).getOrThrow()
        val saved = dao.rows.value.getValue(id)
        assertEquals(0, saved.rating)
        assertNull(saved.watchedOn)
    }

    @Test
    fun create_keepsTheRatingAndDateOfAWatchedTitle() = runTest {
        val id = repo().create(edit(status = WatchStatus.WATCHED, rating = 4, watchedOn = may4)).getOrThrow()
        val saved = dao.rows.value.getValue(id)
        assertEquals(4, saved.rating)
        assertEquals("2027-05-04", saved.watchedOn)
    }

    @Test
    fun create_rejectsInvalidInput_withoutWritingAnything() = runTest {
        val result = repo().create(edit(title = "  "))
        val error = result.exceptionOrNull() as WatchException.Invalid
        assertEquals(WatchValidationError.TitleEmpty, error.error)
        assertTrue(dao.rows.value.isEmpty())
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun create_withoutAnActiveSpace_fails() = runTest {
        holder.set(null)
        assertTrue(repo().create(edit()).exceptionOrNull() is WatchException.NoActiveSpace)
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun update_sendsOnlyTheChangedFields() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.update(id, edit().copy(platform = "Netflix", notes = "Great")).getOrThrow()

        val (sentId, changes) = remote.updates.single()
        assertEquals(id, sentId)
        assertEquals(setOf("platform", "notes"), changes.keys)
        assertEquals("Netflix", changes["platform"])
    }

    @Test
    fun update_neverSendsScopeOwnerOrCreator() = runTest {
        val repo = repo()
        val id = repo.create(WatchDraft(ItemScope.PERSONAL, edit())).getOrThrow()
        repo.update(id, edit(title = "Dune: Part Two")).getOrThrow()
        val keys = remote.updates.single().second.keys
        assertFalse("scope" in keys || "ownerUid" in keys || "createdBy" in keys || "createdAt" in keys)
    }

    @Test
    fun update_withNothingChanged_writesNothing() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.update(id, edit()).getOrThrow()
        assertTrue(remote.updates.isEmpty())
    }

    @Test
    fun update_canClearTheReleaseYear() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.update(id, edit().copy(releaseYear = null)).getOrThrow()
        assertNull(dao.rows.value.getValue(id).releaseYear)
        assertTrue(remote.updates.single().second.containsKey("releaseYear"))
        assertNull(remote.updates.single().second["releaseYear"])
    }

    @Test
    fun update_ofAMissingEntry_failsWithNotFound() = runTest {
        assertTrue(repo().update("nope", edit()).exceptionOrNull() is WatchException.NotFound)
    }

    @Test
    fun update_movingBackToWantToWatch_clearsRatingAndDate() = runTest {
        val repo = repo()
        val id = repo.create(edit(status = WatchStatus.WATCHED, rating = 5, watchedOn = may4)).getOrThrow()
        repo.update(id, edit(status = WatchStatus.WANT, rating = 5, watchedOn = may4)).getOrThrow()
        val saved = dao.rows.value.getValue(id)
        assertEquals(0, saved.rating)
        assertNull(saved.watchedOn)
        assertEquals(setOf("status", "rating", "watchedOn"), remote.updates.single().second.keys)
    }

    @Test
    fun changeStatus_toWatched_setsTheDate_andKeepsTheRating() = runTest {
        val repo = repo()
        val id = repo.create(edit(status = WatchStatus.WATCHING, rating = 3)).getOrThrow()
        repo.changeStatus(id, WatchStatus.WATCHED, may4, 3).getOrThrow()

        val saved = dao.rows.value.getValue(id)
        assertEquals("watched", saved.status)
        assertEquals("2027-05-04", saved.watchedOn)
        assertEquals(3, saved.rating)
        assertEquals(setOf("status", "watchedOn"), remote.updates.single().second.keys)
    }

    @Test
    fun changeStatus_toWant_clearsRatingAndDate_andUndoRestoresThem() = runTest {
        val repo = repo()
        val id = repo.create(edit(status = WatchStatus.WATCHED, rating = 4, watchedOn = may4)).getOrThrow()
        repo.changeStatus(id, WatchStatus.WANT, null, 4).getOrThrow()
        assertEquals(0, dao.rows.value.getValue(id).rating)
        assertNull(dao.rows.value.getValue(id).watchedOn)

        repo.changeStatus(id, WatchStatus.WATCHED, may4, 4).getOrThrow()
        val restored = dao.rows.value.getValue(id)
        assertEquals("watched", restored.status)
        assertEquals(4, restored.rating)
        assertEquals("2027-05-04", restored.watchedOn)
    }

    @Test
    fun changeStatus_toAnInProgressStatus_dropsTheWatchedDate() = runTest {
        val repo = repo()
        val id = repo.create(edit(status = WatchStatus.WATCHED, rating = 4, watchedOn = may4)).getOrThrow()
        repo.changeStatus(id, WatchStatus.DROPPED, may4, 4).getOrThrow()
        val saved = dao.rows.value.getValue(id)
        assertEquals("dropped", saved.status)
        assertNull(saved.watchedOn)
        assertEquals(4, saved.rating)
    }

    @Test
    fun changeStatus_toTheSameStatus_writesNothing() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.changeStatus(id, WatchStatus.WANT, null, 0).getOrThrow()
        assertTrue(remote.updates.isEmpty())
    }

    @Test
    fun changeStatus_ofAMissingEntry_failsWithNotFound() = runTest {
        assertTrue(repo().changeStatus("nope", WatchStatus.WATCHED, may4, 0).exceptionOrNull() is WatchException.NotFound)
    }

    @Test
    fun delete_removesLocallyAndSendsOneRemoteDelete() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.delete(id).getOrThrow()
        assertTrue(dao.rows.value.isEmpty())
        assertEquals(listOf(id), remote.deletes)
        assertTrue(repo.delete(id).exceptionOrNull() is WatchException.NotFound)
    }

    @Test
    fun observeAll_showsOnlyTheActiveSpaceAndSkipsUnreadableRows() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        dao.upsert(dao.rows.value.getValue(id).copy(id = "other", coupleId = "couple2"))
        dao.upsert(dao.rows.value.getValue(id).copy(id = "broken", type = "hologram"))
        assertEquals(listOf(id), repo.observeAll().first().map { it.id })
    }

    @Test
    fun aRefusedWrite_isReported_andTheLocalCopyStaysPending() = runTest {
        val repo = repo()
        remote.failure = IllegalStateException("denied")
        val id = repo.create(edit()).getOrThrow()
        runCurrent()
        assertEquals(1, reporter.writeFailures.size)
        assertTrue(dao.rows.value.getValue(id).pendingSync)
    }
}
