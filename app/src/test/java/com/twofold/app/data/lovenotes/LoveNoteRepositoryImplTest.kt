package com.twofold.app.data.lovenotes

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.LoveNoteDao
import com.twofold.app.data.local.LoveNoteEntity
import com.twofold.app.domain.model.LoveNoteException
import com.twofold.app.domain.model.LoveNoteValidationError
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class LoveNoteRepositoryImplTest {

    private class FakeDao : LoveNoteDao {
        val rows = MutableStateFlow<Map<String, LoveNoteEntity>>(emptyMap())
        override fun observeAll(coupleId: String): Flow<List<LoveNoteEntity>> =
            rows.map { m -> m.values.filter { it.coupleId == coupleId } }
        override suspend fun get(authorUid: String): LoveNoteEntity? = rows.value[authorUid]
        override suspend fun upsert(entity: LoveNoteEntity) {
            rows.value = rows.value + (entity.authorUid to entity)
        }
        override suspend fun upsertAll(entities: List<LoveNoteEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(authorUid: String) {
            rows.value = rows.value - authorUid
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIdsAll(coupleId: String): List<String> =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.authorUid }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    private class FakeRemote : LoveNoteRemote {
        val creates = mutableListOf<LoveNoteEntity>()
        val rewrites = mutableListOf<Pair<String, String>>()
        val hearts = mutableListOf<String>()
        val deletes = mutableListOf<String>()
        private fun write() = RemoteWrite { }
        override fun create(space: ActiveSpace, entity: LoveNoteEntity): RemoteWrite = write().also { creates += entity }
        override fun rewrite(space: ActiveSpace, authorUid: String, text: String): RemoteWrite =
            write().also { rewrites += authorUid to text }
        override fun heart(space: ActiveSpace, authorUid: String): RemoteWrite = write().also { hearts += authorUid }
        override fun delete(space: ActiveSpace, authorUid: String): RemoteWrite = write().also { deletes += authorUid }
    }

    private class FakeReporter : SyncReporter {
        override fun reportWriteFailure(error: Throwable) = Unit
        override fun reportListenerFailure(error: Throwable) = Unit
        override fun reportUnreadable(count: Int) = Unit
        override fun listenerRecovered() = Unit
    }

    private val now = Instant.parse("2027-03-10T08:00:00Z")
    private val dao = FakeDao()
    private val remote = FakeRemote()
    private val holder = ActiveSpaceHolder().also { it.set(ActiveSpace("couple1", "alice")) }

    private fun TestScope.repo() = LoveNoteRepositoryImpl(
        dao, remote, holder, WriteTracker(FakeReporter(), backgroundScope), Clock.fixed(now, ZoneId.of("UTC")),
    )

    private fun partnersNote(hearted: Boolean = false) = LoveNoteEntity(
        "bob", "couple1", "Miss you", 1, 1, if (hearted) 5L else null, pendingSync = false,
    )

    @Test
    fun theFirstNote_isCreatedUnderMyOwnUid_asPending() = runTest {
        repo().saveMine("  Good morning  ").getOrThrow()

        val saved = dao.rows.value.getValue("alice")
        assertEquals("Good morning", saved.text)
        assertNull(saved.heartedAtMs)
        assertTrue(saved.pendingSync)
        assertEquals(listOf(saved), remote.creates)
    }

    @Test
    fun rewritingMyNote_clearsTheHeart_andSendsTheRewrite() = runTest {
        val repo = repo()
        repo.saveMine("Hello").getOrThrow()
        dao.upsert(dao.rows.value.getValue("alice").copy(heartedAtMs = 9L, pendingSync = false))

        repo.saveMine("Hello again").getOrThrow()

        assertNull(dao.rows.value.getValue("alice").heartedAtMs)
        assertEquals("Hello again", dao.rows.value.getValue("alice").text)
        assertEquals(listOf("alice" to "Hello again"), remote.rewrites)
        assertEquals(1, remote.creates.size)
    }

    @Test
    fun savingTheSameTextAgain_writesNothing_andKeepsTheHeart() = runTest {
        val repo = repo()
        repo.saveMine("Hello").getOrThrow()
        dao.upsert(dao.rows.value.getValue("alice").copy(heartedAtMs = 9L, pendingSync = false))

        repo.saveMine("  Hello ").getOrThrow()

        assertTrue(remote.rewrites.isEmpty())
        assertEquals(9L, dao.rows.value.getValue("alice").heartedAtMs)
    }

    @Test
    fun invalidText_orNoSpace_writesNothing() = runTest {
        val repo = repo()
        val empty = repo.saveMine("   ")
        assertEquals(LoveNoteValidationError.Empty, (empty.exceptionOrNull() as LoveNoteException.Invalid).error)
        val long = repo.saveMine("x".repeat(281))
        assertEquals(LoveNoteValidationError.TooLong, (long.exceptionOrNull() as LoveNoteException.Invalid).error)
        holder.set(null)
        assertTrue(repo.saveMine("Hi").exceptionOrNull() is LoveNoteException.NoActiveSpace)

        assertTrue(dao.rows.value.isEmpty())
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun heart_marksThePartnersNote_once() = runTest {
        val repo = repo()
        dao.upsert(partnersNote())

        repo.heart("bob").getOrThrow()
        assertNotNull(dao.rows.value.getValue("bob").heartedAtMs)
        assertTrue(dao.rows.value.getValue("bob").pendingSync)
        assertEquals(listOf("bob"), remote.hearts)

        repo.heart("bob").getOrThrow() // already hearted: nothing more is sent
        assertEquals(1, remote.hearts.size)
    }

    @Test
    fun heart_cannotBeSentOnMyOwnNote_orOnANoteThatIsNotThere() = runTest {
        val repo = repo()
        repo.saveMine("Hi").getOrThrow()
        assertTrue(repo.heart("alice").exceptionOrNull() is LoveNoteException.NotPartners)
        assertTrue(repo.heart("bob").exceptionOrNull() is LoveNoteException.NotFound)
        assertTrue(remote.hearts.isEmpty())
    }

    @Test
    fun aNoteFromAnEarlierDay_isDeletedByItsWriter_butTodaysNoteStays() = runTest {
        val repo = repo()
        val yesterday = Instant.parse("2027-03-09T23:30:00Z").toEpochMilli()
        dao.upsert(LoveNoteEntity("alice", "couple1", "Old", yesterday, yesterday, null, pendingSync = false))

        assertEquals(true, repo.deleteMineIfFromEarlierDay().getOrThrow())
        assertTrue(dao.rows.value.isEmpty())
        assertEquals(listOf("alice"), remote.deletes)

        val today = Instant.parse("2027-03-10T00:10:00Z").toEpochMilli()
        dao.upsert(LoveNoteEntity("alice", "couple1", "New", today, today, null, pendingSync = false))
        assertEquals(false, repo.deleteMineIfFromEarlierDay().getOrThrow())
        assertNotNull(dao.rows.value["alice"])
        assertEquals(1, remote.deletes.size)
    }

    @Test
    fun cleanUpNeverTouchesMyPartnersNote() = runTest {
        val old = Instant.parse("2027-03-01T08:00:00Z").toEpochMilli()
        dao.upsert(LoveNoteEntity("bob", "couple1", "Old", old, old, null, pendingSync = false))

        assertEquals(false, repo().deleteMineIfFromEarlierDay().getOrThrow())
        assertNotNull(dao.rows.value["bob"])
        assertTrue(remote.deletes.isEmpty())
    }

    @Test
    fun deleteMine_removesItLocallyAndRemotely_noApprovalNeeded() = runTest {
        val repo = repo()
        repo.saveMine("Hi").getOrThrow()

        repo.deleteMine().getOrThrow()

        assertTrue(dao.rows.value.isEmpty())
        assertEquals(listOf("alice"), remote.deletes)
        assertTrue(repo.deleteMine().exceptionOrNull() is LoveNoteException.NotFound)
    }

    @Test
    fun observeAll_isEmptyWithoutASpace_andListsBothNotes() = runTest {
        val repo = repo()
        repo.saveMine("Hi").getOrThrow()
        dao.upsert(partnersNote())
        assertEquals(setOf("alice", "bob"), repo.observeAll().first().map { it.authorUid }.toSet())
        holder.set(null)
        assertTrue(repo.observeAll().first().isEmpty())
    }
}
