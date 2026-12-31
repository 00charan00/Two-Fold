package com.twofold.app.data.packing

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.PackingItemDao
import com.twofold.app.data.local.PackingItemEntity
import com.twofold.app.data.local.TripDao
import com.twofold.app.data.local.TripEntity
import com.twofold.app.domain.model.PackingCategory
import com.twofold.app.domain.model.PackingEntry
import com.twofold.app.domain.model.PackingException
import com.twofold.app.domain.model.PackingValidationError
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
class PackingRepositoryImplTest {

    private class FakeDao : PackingItemDao {
        val rows = MutableStateFlow<Map<String, PackingItemEntity>>(emptyMap())
        override fun observeForTrip(tripId: String): Flow<List<PackingItemEntity>> =
            rows.map { m -> m.values.filter { it.tripId == tripId } }
        override suspend fun listForTrip(tripId: String): List<PackingItemEntity> =
            rows.value.values.filter { it.tripId == tripId }
        override suspend fun get(id: String): PackingItemEntity? = rows.value[id]
        override suspend fun idsForTrip(tripId: String): List<String> = listForTrip(tripId).map { it.id }
        override suspend fun upsert(entity: PackingItemEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<PackingItemEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String): List<String> =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.id }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    /** Only [get] is used by the packing repository. */
    private class FakeTripDao(var trip: TripEntity?) : TripDao {
        override fun observeAll(coupleId: String): Flow<List<TripEntity>> = throw UnsupportedOperationException()
        override fun observe(id: String): Flow<TripEntity?> = throw UnsupportedOperationException()
        override suspend fun get(id: String): TripEntity? = trip?.takeIf { it.id == id }
        override suspend fun upsert(entity: TripEntity) = throw UnsupportedOperationException()
        override suspend fun upsertAll(entities: List<TripEntity>) = throw UnsupportedOperationException()
        override suspend fun delete(id: String) = throw UnsupportedOperationException()
        override suspend fun deleteAll(ids: List<String>) = throw UnsupportedOperationException()
        override suspend fun confirmedIds(coupleId: String): List<String> = throw UnsupportedOperationException()
        override fun observePendingCount(): Flow<Int> = throw UnsupportedOperationException()
    }

    private class FakeRemote : PackingRemote {
        val creates = mutableListOf<PackingItemEntity>()
        val bulkCreates = mutableListOf<List<PackingItemEntity>>()
        val updates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val deletes = mutableListOf<String>()
        val bulkDeletes = mutableListOf<List<String>>()
        val bulkUpdates = mutableListOf<Map<String, Map<String, Any?>>>()
        var failure: Exception? = null
        private fun write() = RemoteWrite { failure?.let { throw it } }
        override fun create(space: ActiveSpace, entity: PackingItemEntity): RemoteWrite = write().also { creates += entity }
        override fun createAll(space: ActiveSpace, entities: List<PackingItemEntity>): RemoteWrite =
            write().also { bulkCreates += entities }
        override fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite =
            write().also { updates += id to changes }
        override fun updateAll(space: ActiveSpace, changes: Map<String, Map<String, Any?>>): RemoteWrite =
            write().also { bulkUpdates += changes }
        override fun delete(space: ActiveSpace, id: String): RemoteWrite = write().also { deletes += id }
        override fun deleteAll(space: ActiveSpace, ids: List<String>): RemoteWrite = write().also { bulkDeletes += ids }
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
    private val space = ActiveSpace("couple1", "alice")
    private val trip = TripEntity(
        id = "trip1", coupleId = "couple1", name = "Lisbon", destination = "Lisbon", startDate = "2027-07-01",
        endDate = "2027-07-03", notes = "", status = "upcoming", createdBy = "alice", createdAtMs = 0, updatedAtMs = 0,
        pendingSync = false,
    )
    private val dao = FakeDao()
    private val tripDao = FakeTripDao(trip)
    private val remote = FakeRemote()
    private val reporter = FakeReporter()
    private val holder = ActiveSpaceHolder().also { it.set(space) }

    private fun TestScope.repo() = PackingRepositoryImpl(
        dao, tripDao, remote, holder, com.twofold.app.data.approvals.PassThroughGate, WriteTracker(reporter, backgroundScope), Clock.fixed(now, ZoneId.of("UTC")),
    )

    @Test
    fun add_savesLocallyAsPending_andSendsOneRemoteWrite() = runTest {
        val id = repo().add("trip1", "  Passport ").getOrThrow()

        val saved = dao.rows.value.getValue(id)
        assertEquals("Passport", saved.name)
        assertEquals("trip1", saved.tripId)
        assertEquals("couple1", saved.coupleId)
        assertEquals(false, saved.packed)
        assertEquals("alice", saved.createdBy)
        assertTrue("pending until the server confirms", saved.pendingSync)
        assertEquals(listOf(saved), remote.creates)
    }

    @Test
    fun add_withInvalidInput_orMissingTrip_orNoSpace_writesNothing() = runTest {
        val repo = repo()
        val blank = repo.add("trip1", "   ")
        assertEquals(PackingValidationError.NameEmpty, (blank.exceptionOrNull() as PackingException.Invalid).error)
        val tooLong = repo.add("trip1", "x".repeat(81))
        assertEquals(PackingValidationError.NameTooLong, (tooLong.exceptionOrNull() as PackingException.Invalid).error)
        assertTrue(repo.add("nope", "Hat").exceptionOrNull() is PackingException.TripNotFound)
        holder.set(null)
        assertTrue(repo.add("trip1", "Hat").exceptionOrNull() is PackingException.NoActiveSpace)

        assertTrue(dao.rows.value.isEmpty())
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun addMany_addsOnlyNewNames_inOneBulkWrite_inTheGivenOrder() = runTest {
        val repo = repo()
        repo.add("trip1", "Passport").getOrThrow()

        val added = repo.addMany("trip1", entries("passport", "Sunscreen", " ", "Towel", "sunscreen", "Hat")).getOrThrow()

        assertEquals(3, added)
        assertEquals(listOf("Sunscreen", "Towel", "Hat"), remote.bulkCreates.single().map { it.name })
        // The list keeps the order the names were given in (created a millisecond apart).
        val created = remote.bulkCreates.single().map { it.createdAtMs }
        assertEquals(created.sorted(), created)
        assertEquals(created.distinct(), created)
        assertEquals(4, dao.rows.value.size)
    }

    @Test
    fun addMany_withNothingNew_writesNothing() = runTest {
        val repo = repo()
        repo.add("trip1", "Passport").getOrThrow()
        assertEquals(0, repo.addMany("trip1", entries("PASSPORT", " ")).getOrThrow())
        assertTrue(remote.bulkCreates.isEmpty())
    }

    @Test
    fun addMany_withATooLongName_failsAndAddsNothing() = runTest {
        val result = repo().addMany("trip1", entries("Hat", "x".repeat(81)))
        assertTrue(result.exceptionOrNull() is PackingException.Invalid)
        assertTrue(dao.rows.value.isEmpty())
        assertTrue(remote.bulkCreates.isEmpty())
    }

    @Test
    fun addMany_forAMissingTrip_fails() = runTest {
        assertTrue(repo().addMany("nope", entries("Hat")).exceptionOrNull() is PackingException.TripNotFound)
    }

    private fun entries(vararg names: String) = names.map { PackingEntry(it) }

    @Test
    fun add_keepsTheChosenCategory_andDefaultsToOther() = runTest {
        val repo = repo()
        val withCategory = repo.add("trip1", "Charger", PackingCategory.ELECTRONICS).getOrThrow()
        val plain = repo.add("trip1", "Snacks").getOrThrow()
        assertEquals("electronics", dao.rows.value.getValue(withCategory).category)
        assertEquals("other", dao.rows.value.getValue(plain).category)
    }

    @Test
    fun addMany_keepsEachEntrysCategory() = runTest {
        val repo = repo()
        repo.addMany(
            "trip1",
            listOf(PackingEntry("Swimsuit", PackingCategory.CLOTHING), PackingEntry("Sunscreen", PackingCategory.TOILETRIES), PackingEntry("Towel")),
        ).getOrThrow()
        val byName = remote.bulkCreates.single().associate { it.name to it.category }
        assertEquals(mapOf("Swimsuit" to "clothing", "Sunscreen" to "toiletries", "Towel" to "other"), byName)
    }

    @Test
    fun update_changesTheCategory_sendingOnlyIt() = runTest {
        val repo = repo()
        val id = repo.add("trip1", "Passport").getOrThrow()
        repo.update(id, "Passport", PackingCategory.DOCUMENTS).getOrThrow()
        assertEquals("documents", dao.rows.value.getValue(id).category)
        assertEquals(setOf(PackingFields.CATEGORY), remote.updates.single().second.keys)
    }

    @Test
    fun uncheckAll_unpacksEveryPackedItem_inOneBatchedWrite() = runTest {
        val repo = repo()
        val a = repo.add("trip1", "A").getOrThrow()
        val b = repo.add("trip1", "B").getOrThrow()
        val c = repo.add("trip1", "C").getOrThrow()
        repo.setPacked(a, true).getOrThrow()
        repo.setPacked(b, true).getOrThrow()
        remote.updates.clear()

        val changed = repo.uncheckAll("trip1").getOrThrow()

        assertEquals(2, changed)
        assertTrue(dao.rows.value.values.none { it.packed })
        assertTrue("marked pending until the server confirms", dao.rows.value.getValue(a).pendingSync)
        val batch = remote.bulkUpdates.single()
        assertEquals(setOf(a, b), batch.keys)
        assertTrue(batch.values.all { it == mapOf<String, Any?>(PackingFields.PACKED to false) })
        assertTrue("nothing sent for the item that was never packed", c !in batch.keys)
        assertTrue(remote.updates.isEmpty())
    }

    @Test
    fun uncheckAll_whenNothingIsPacked_writesNothing() = runTest {
        val repo = repo()
        repo.add("trip1", "A").getOrThrow()
        assertEquals(0, repo.uncheckAll("trip1").getOrThrow())
        assertTrue(remote.bulkUpdates.isEmpty())
    }

    @Test
    fun uncheckAll_onlyTouchesThatTrip() = runTest {
        val repo = repo()
        val id = repo.add("trip1", "A").getOrThrow()
        repo.setPacked(id, true).getOrThrow()
        dao.upsert(dao.rows.value.getValue(id).copy(id = "other", tripId = "trip2", packed = true))
        repo.uncheckAll("trip1").getOrThrow()
        assertEquals(true, dao.rows.value.getValue("other").packed)
    }

    @Test
    fun uncheckAll_forAMissingTrip_orNoSpace_fails() = runTest {
        val repo = repo()
        assertTrue(repo.uncheckAll("nope").exceptionOrNull() is PackingException.TripNotFound)
        holder.set(null)
        assertTrue(repo.uncheckAll("trip1").exceptionOrNull() is PackingException.NoActiveSpace)
    }

    @Test
    fun setPacked_togglesAndSendsOnlyThatField_andRepeatingTheSameStateWritesNothing() = runTest {
        val repo = repo()
        val id = repo.add("trip1", "Passport").getOrThrow()

        repo.setPacked(id, true).getOrThrow()
        assertEquals(true, dao.rows.value.getValue(id).packed)
        assertEquals(setOf(PackingFields.PACKED), remote.updates.single().second.keys)

        repo.setPacked(id, true).getOrThrow()
        assertEquals("no change, no write", 1, remote.updates.size)

        repo.setPacked(id, false).getOrThrow()
        assertEquals(2, remote.updates.size)
    }

    @Test
    fun update_sendsOnlyTheName_andValidates() = runTest {
        val repo = repo()
        val id = repo.add("trip1", "Passport").getOrThrow()

        repo.update(id, " Passports ", PackingCategory.OTHER).getOrThrow()
        assertEquals("Passports", dao.rows.value.getValue(id).name)
        assertEquals(setOf(PackingFields.NAME), remote.updates.single().second.keys)

        assertTrue(repo.update(id, "  ", PackingCategory.OTHER).exceptionOrNull() is PackingException.Invalid)
        assertEquals("Passports", dao.rows.value.getValue(id).name)
        assertTrue(repo.update("missing", "x", PackingCategory.OTHER).exceptionOrNull() is PackingException.NotFound)
    }

    @Test
    fun delete_removesLocallyAndSendsDelete() = runTest {
        val repo = repo()
        val id = repo.add("trip1", "Passport").getOrThrow()
        repo.delete(id).getOrThrow()
        assertTrue(dao.rows.value.isEmpty())
        assertEquals(listOf(id), remote.deletes)
        assertTrue(repo.delete("missing").exceptionOrNull() is PackingException.NotFound)
    }

    @Test
    fun deleteForTrip_removesOnlyThatTripsItems_inOneBulkWrite() = runTest {
        val repo = repo()
        val a = repo.add("trip1", "A").getOrThrow()
        val b = repo.add("trip1", "B").getOrThrow()
        dao.upsert(dao.rows.value.getValue(a).copy(id = "other", tripId = "trip2"))

        repo.deleteForTrip(space, "trip1")

        assertEquals(setOf("other"), dao.rows.value.keys)
        assertEquals(setOf(a, b), remote.bulkDeletes.single().toSet())
    }

    @Test
    fun deleteForTrip_withNoItems_writesNothing() = runTest {
        repo().deleteForTrip(space, "trip1")
        assertTrue(remote.bulkDeletes.isEmpty())
    }

    @Test
    fun aRejectedWrite_isReportedToTheSyncStatus() = runTest {
        remote.failure = IllegalStateException("denied")
        repo().add("trip1", "Passport").getOrThrow()
        runCurrent()
        assertEquals(1, reporter.writeFailures.size)
    }

    @Test
    fun observeForTrip_mapsToDomain() = runTest {
        val repo = repo()
        val id = repo.add("trip1", "Passport").getOrThrow()
        val item = repo.observeForTrip("trip1").first().single()
        assertEquals(id, item.id)
        assertEquals("Passport", item.name)
        assertEquals(false, item.packed)
    }
}
