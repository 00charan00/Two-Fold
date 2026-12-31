package com.twofold.app.data.places

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.PlaceDao
import com.twofold.app.data.local.PlaceEntity
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.domain.model.PlaceCategory
import com.twofold.app.domain.model.PlaceDraft
import com.twofold.app.domain.model.PlaceEdit
import com.twofold.app.domain.model.PlaceException
import com.twofold.app.domain.model.PlaceStatus
import com.twofold.app.domain.model.PlaceValidationError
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
class PlaceRepositoryImplTest {

    private class FakeDao : PlaceDao {
        val rows = MutableStateFlow<Map<String, PlaceEntity>>(emptyMap())
        override fun observeAll(coupleId: String): Flow<List<PlaceEntity>> =
            rows.map { m -> m.values.filter { it.coupleId == coupleId } }
        override suspend fun get(id: String): PlaceEntity? = rows.value[id]
        override suspend fun upsert(entity: PlaceEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<PlaceEntity>) = entities.forEach { upsert(it) }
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

    private class FakeRemote : PlaceRemote {
        val creates = mutableListOf<PlaceEntity>()
        val updates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val deletes = mutableListOf<String>()
        var failure: Exception? = null
        private fun write() = RemoteWrite { failure?.let { throw it } }
        override fun create(space: ActiveSpace, entity: PlaceEntity): RemoteWrite = write().also { creates += entity }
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

    private fun TestScope.repo() = PlaceRepositoryImpl(
        dao, remote, holder, com.twofold.app.data.approvals.PassThroughGate, WriteTracker(reporter, backgroundScope), Clock.fixed(now, ZoneId.of("UTC")),
    )

    /** Most tests only care about the content, so they add shared places. */
    private suspend fun PlaceRepositoryImpl.create(edit: PlaceEdit): Result<String> = create(PlaceDraft(ItemScope.SHARED, edit))

    private fun edit(
        name: String = "Blue Door Cafe",
        status: PlaceStatus = PlaceStatus.WANT,
        plannedOn: LocalDate? = null,
        visitedOn: LocalDate? = null,
        rating: Int = 0,
        favourite: Boolean = false,
    ) = PlaceEdit(
        name = name,
        category = PlaceCategory.CAFE,
        area = "Old Town",
        address = "12 Market Street",
        status = status,
        plannedOn = plannedOn,
        visitedOn = visitedOn,
        rating = rating,
        favourite = favourite,
    )

    private val may4 = LocalDate.of(2027, 5, 4)

    @Test
    fun create_savesLocallyAsPending_andSendsOneRemoteWrite() = runTest {
        val id = repo().create(edit(" Blue Door Cafe ")).getOrThrow()

        val saved = dao.rows.value.getValue(id)
        assertEquals("Blue Door Cafe", saved.name)
        assertEquals("cafe", saved.category)
        assertEquals("want", saved.status)
        assertEquals("alice", saved.createdBy)
        assertEquals("couple1", saved.coupleId)
        assertTrue("pending until the server confirms", saved.pendingSync)
        assertEquals(listOf(saved), remote.creates)
    }

    @Test
    fun create_recordsTheChosenScope_andTheOwner() = runTest {
        val repo = repo()
        val shared = repo.create(PlaceDraft(ItemScope.SHARED, edit())).getOrThrow()
        val mine = repo.create(PlaceDraft(ItemScope.PERSONAL, edit(name = "Secret spot"))).getOrThrow()

        assertEquals("shared", dao.rows.value.getValue(shared).scope)
        assertEquals("personal", dao.rows.value.getValue(mine).scope)
        assertEquals("alice", dao.rows.value.getValue(mine).ownerUid)
        assertTrue(remote.creates.last().ownerUid == "alice" && remote.creates.last().scope == "personal")
    }

    @Test
    fun scope_isNeverSentOnUpdate_soItCannotChange() = runTest {
        val repo = repo()
        val id = repo.create(PlaceDraft(ItemScope.PERSONAL, edit())).getOrThrow()
        repo.update(id, edit(favourite = true, name = "Renamed")).getOrThrow()
        val keys = remote.updates.single().second.keys
        assertFalse(PlaceFields.SCOPE in keys)
        assertFalse(PlaceFields.OWNER_UID in keys)
        assertEquals("personal", dao.rows.value.getValue(id).scope)
    }

    @Test
    fun create_storesJustTheLinkFromPastedText() = runTest {
        val id = repo().create(edit().copy(mapLink = "Blue Door Cafe\nhttps://maps.app.goo.gl/AbC123")).getOrThrow()
        assertEquals("https://maps.app.goo.gl/AbC123", dao.rows.value.getValue(id).mapLink)
        assertEquals("https://maps.app.goo.gl/AbC123", repo().observeAll().first().single().mapLink)
    }

    @Test
    fun create_withoutALink_storesAnEmptyOne() = runTest {
        val id = repo().create(edit()).getOrThrow()
        assertEquals("", dao.rows.value.getValue(id).mapLink)
    }

    @Test
    fun create_withALinkThatIsNotHttps_isRejected_andWritesNothing() = runTest {
        val result = repo().create(edit().copy(mapLink = "javascript:alert(1)"))
        assertEquals(PlaceValidationError.MapLinkInvalid, (result.exceptionOrNull() as PlaceException.Invalid).error)
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun update_sendsTheLinkOnlyWhenItChanges_andClearingItSendsAnEmptyText() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.update(id, edit().copy(mapLink = "https://maps.app.goo.gl/x")).getOrThrow()
        assertEquals(setOf(PlaceFields.MAP_LINK), remote.updates.single().second.keys)
        repo.update(id, edit().copy(mapLink = "https://maps.app.goo.gl/x")).getOrThrow() // same link: no write
        assertEquals(1, remote.updates.size)
        repo.update(id, edit().copy(mapLink = "")).getOrThrow()
        assertEquals("", remote.updates.last().second[PlaceFields.MAP_LINK])
        assertEquals("", dao.rows.value.getValue(id).mapLink)
    }

    @Test
    fun create_keepsAPlannedDateOnAWantPlace_asDateOnlyText() = runTest {
        val id = repo().create(edit(plannedOn = LocalDate.of(2027, 8, 15))).getOrThrow()
        assertEquals("2027-08-15", dao.rows.value.getValue(id).plannedOn)
    }

    @Test
    fun create_ofAVisitedPlace_dropsThePlannedDate() = runTest {
        val id = repo().create(edit(status = PlaceStatus.VISITED, plannedOn = may4, visitedOn = may4)).getOrThrow()
        assertNull(dao.rows.value.getValue(id).plannedOn)
    }

    @Test
    fun update_sendsThePlannedDateWhenItChanges() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.update(id, edit(plannedOn = may4)).getOrThrow()
        val changes = remote.updates.single().second
        assertEquals(setOf(PlaceFields.PLANNED_ON), changes.keys)
        assertEquals("2027-05-04", changes[PlaceFields.PLANNED_ON])
    }

    @Test
    fun create_ofAWantPlace_dropsAnyVisitDateAndRating() = runTest {
        val id = repo().create(edit(status = PlaceStatus.WANT, visitedOn = may4, rating = 5)).getOrThrow()
        val saved = dao.rows.value.getValue(id)
        assertNull(saved.visitedOn)
        assertEquals(0, saved.rating)
    }

    @Test
    fun create_ofAVisitedPlace_keepsTheDateAsDateOnlyText() = runTest {
        val id = repo().create(edit(status = PlaceStatus.VISITED, visitedOn = may4, rating = 4)).getOrThrow()
        val saved = dao.rows.value.getValue(id)
        assertEquals("2027-05-04", saved.visitedOn)
        assertEquals(4, saved.rating)
    }

    @Test
    fun create_withInvalidInput_writesNothing() = runTest {
        val blank = repo().create(edit(name = "  "))
        assertEquals(PlaceValidationError.NameEmpty, (blank.exceptionOrNull() as PlaceException.Invalid).error)
        val badRating = repo().create(edit(status = PlaceStatus.VISITED, rating = 9))
        assertEquals(PlaceValidationError.RatingOutOfRange, (badRating.exceptionOrNull() as PlaceException.Invalid).error)
        assertTrue(dao.rows.value.isEmpty())
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun create_withoutAnActiveSpace_fails() = runTest {
        holder.set(null)
        assertTrue(repo().create(edit()).exceptionOrNull() is PlaceException.NoActiveSpace)
    }

    @Test
    fun update_sendsOnlyTheChangedFields() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.update(id, edit(favourite = true)).getOrThrow()

        val (updatedId, changes) = remote.updates.single()
        assertEquals(id, updatedId)
        assertEquals(setOf(PlaceFields.FAVOURITE), changes.keys)
        assertTrue(dao.rows.value.getValue(id).favourite)
    }

    @Test
    fun update_toVisited_sendsStatusDateAndRating() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.update(id, edit(status = PlaceStatus.VISITED, visitedOn = may4, rating = 5)).getOrThrow()

        val changes = remote.updates.single().second
        assertEquals(setOf(PlaceFields.STATUS, PlaceFields.VISITED_ON, PlaceFields.RATING), changes.keys)
        assertEquals("visited", changes[PlaceFields.STATUS])
        assertEquals("2027-05-04", changes[PlaceFields.VISITED_ON])
        assertEquals(5, changes[PlaceFields.RATING])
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
        assertTrue(repo.update(id, edit(name = "")).exceptionOrNull() is PlaceException.Invalid)
        assertEquals("Blue Door Cafe", dao.rows.value.getValue(id).name)
        assertTrue(remote.updates.isEmpty())
    }

    @Test
    fun update_ofUnknownId_isNotFound() = runTest {
        assertTrue(repo().update("missing", edit()).exceptionOrNull() is PlaceException.NotFound)
    }

    @Test
    fun setFavourite_togglesAndSendsOnlyThatField() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        repo.setFavourite(id, true).getOrThrow()
        assertEquals(setOf(PlaceFields.FAVOURITE), remote.updates.single().second.keys)
        repo.setFavourite(id, true).getOrThrow() // already true: no second write
        assertEquals(1, remote.updates.size)
        assertTrue(repo.setFavourite("missing", true).exceptionOrNull() is PlaceException.NotFound)
    }

    @Test
    fun markVisited_setsStatusAndDate_andKeepsFavourite() = runTest {
        val repo = repo()
        val id = repo.create(edit(favourite = true)).getOrThrow()
        repo.markVisited(id, may4).getOrThrow()

        val saved = dao.rows.value.getValue(id)
        assertEquals("visited", saved.status)
        assertEquals("2027-05-04", saved.visitedOn)
        assertTrue(saved.favourite)
        assertEquals(setOf(PlaceFields.STATUS, PlaceFields.VISITED_ON), remote.updates.single().second.keys)
    }

    @Test
    fun markVisited_clearsThePlannedDate_andMarkWantedRestoresIt() = runTest {
        val repo = repo()
        val planned = LocalDate.of(2027, 5, 1)
        val id = repo.create(edit(plannedOn = planned)).getOrThrow()

        repo.markVisited(id, may4).getOrThrow()
        assertNull(dao.rows.value.getValue(id).plannedOn)
        assertTrue(PlaceFields.PLANNED_ON in remote.updates.last().second.keys)

        repo.markWanted(id, planned).getOrThrow()
        val back = dao.rows.value.getValue(id)
        assertEquals("want", back.status)
        assertEquals("2027-05-01", back.plannedOn)
        assertNull(back.visitedOn)
    }

    @Test
    fun markWanted_undoesAVisit_andClearsDateAndRating() = runTest {
        val repo = repo()
        val id = repo.create(edit(status = PlaceStatus.VISITED, visitedOn = may4, rating = 4)).getOrThrow()
        repo.markWanted(id).getOrThrow()

        val saved = dao.rows.value.getValue(id)
        assertEquals("want", saved.status)
        assertNull(saved.visitedOn)
        assertEquals(0, saved.rating)
        val changes = remote.updates.single().second
        assertEquals(setOf(PlaceFields.STATUS, PlaceFields.VISITED_ON, PlaceFields.RATING), changes.keys)
        assertNull(changes[PlaceFields.VISITED_ON])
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
    fun delete_ofUnknownId_isNotFound_andSendsNothing() = runTest {
        assertTrue(repo().delete("missing").exceptionOrNull() is PlaceException.NotFound)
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
        val id = repo.create(edit(status = PlaceStatus.VISITED, visitedOn = may4, rating = 3)).getOrThrow()
        val place = repo.observeAll().first().single()
        assertEquals(id, place.id)
        assertEquals(PlaceCategory.CAFE, place.category)
        assertEquals(may4, place.visitedOn)
        assertEquals(3, place.rating)
        assertFalse(place.favourite)
    }

    @Test
    fun rowsWithUnreadableValues_areSkippedInsteadOfCrashingTheList() = runTest {
        val repo = repo()
        val id = repo.create(edit()).getOrThrow()
        val good = dao.rows.value.getValue(id)
        dao.upsert(good.copy(id = "bad-category", category = "spaceport"))
        dao.upsert(good.copy(id = "bad-status", status = "maybe"))
        dao.upsert(good.copy(id = "bad-date", status = "visited", visitedOn = "not-a-date"))
        dao.upsert(good.copy(id = "bad-planned", plannedOn = "not-a-date"))
        dao.upsert(good.copy(id = "bad-scope", scope = "friends"))
        assertEquals(listOf(id), repo.observeAll().first().map { it.id })
    }
}
