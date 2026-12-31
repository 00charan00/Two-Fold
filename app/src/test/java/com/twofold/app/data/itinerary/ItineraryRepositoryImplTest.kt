package com.twofold.app.data.itinerary

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.ItineraryItemDao
import com.twofold.app.data.local.ItineraryItemEntity
import com.twofold.app.data.local.TripDao
import com.twofold.app.data.local.TripEntity
import com.twofold.app.domain.model.ItineraryEdit
import com.twofold.app.domain.model.ItineraryException
import com.twofold.app.domain.model.ItineraryValidationError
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
import java.time.LocalTime
import java.time.ZoneId

@OptIn(ExperimentalCoroutinesApi::class)
class ItineraryRepositoryImplTest {

    private class FakeDao : ItineraryItemDao {
        val rows = MutableStateFlow<Map<String, ItineraryItemEntity>>(emptyMap())
        override fun observeForTrip(tripId: String): Flow<List<ItineraryItemEntity>> =
            rows.map { m -> m.values.filter { it.tripId == tripId } }
        override suspend fun get(id: String): ItineraryItemEntity? = rows.value[id]
        override suspend fun listForDay(tripId: String, date: String): List<ItineraryItemEntity> =
            rows.value.values.filter { it.tripId == tripId && it.date == date }
        override suspend fun idsForTrip(tripId: String): List<String> =
            rows.value.values.filter { it.tripId == tripId }.map { it.id }
        override suspend fun upsert(entity: ItineraryItemEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<ItineraryItemEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String): List<String> =
            rows.value.values.filter { it.coupleId == coupleId && !it.pendingSync }.map { it.id }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    /** Only [get] is used by the itinerary repository. */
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

    private class FakeRemote : ItineraryRemote {
        val creates = mutableListOf<ItineraryItemEntity>()
        val updates = mutableListOf<Pair<String, Map<String, Any?>>>()
        val deletes = mutableListOf<String>()
        val bulkDeletes = mutableListOf<List<String>>()
        var failure: Exception? = null
        private fun write() = RemoteWrite { failure?.let { throw it } }
        override fun create(space: ActiveSpace, entity: ItineraryItemEntity): RemoteWrite = write().also { creates += entity }
        override fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite =
            write().also { updates += id to changes }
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
        id = "trip1", coupleId = "couple1", name = "Lisbon", destination = "Lisbon",
        startDate = "2027-07-01", endDate = "2027-07-03", notes = "", status = "upcoming", createdBy = "alice",
        createdAtMs = 0, updatedAtMs = 0, pendingSync = false,
    )
    private val dao = FakeDao()
    private val tripDao = FakeTripDao(trip)
    private val remote = FakeRemote()
    private val reporter = FakeReporter()
    private val holder = ActiveSpaceHolder().also { it.set(space) }

    private fun TestScope.repo(zone: ZoneId = ZoneId.of("UTC")) = ItineraryRepositoryImpl(
        dao, tripDao, remote, holder, com.twofold.app.data.approvals.PassThroughGate, WriteTracker(reporter, backgroundScope), Clock.fixed(now, zone),
    )

    private fun edit(
        title: String = "Dinner",
        date: LocalDate = LocalDate.of(2027, 7, 2),
        time: LocalTime? = LocalTime.of(19, 30),
        endTime: LocalTime? = null,
    ) = ItineraryEdit(date = date, time = time, title = title, place = "Alfama", endTime = endTime)

    @Test
    fun create_savesLocallyAsPending_andSendsOneRemoteWrite() = runTest {
        val id = repo().create("trip1", edit(" Dinner ")).getOrThrow()

        val saved = dao.rows.value.getValue(id)
        assertEquals("Dinner", saved.title)
        assertEquals("trip1", saved.tripId)
        assertEquals("couple1", saved.coupleId)
        assertEquals("2027-07-02", saved.date)
        assertEquals("19:30", saved.time)
        assertEquals("alice", saved.createdBy)
        assertTrue("pending until the server confirms", saved.pendingSync)
        assertEquals(listOf(saved), remote.creates)
    }

    @Test
    fun create_withNoTime_storesNull() = runTest {
        val id = repo().create("trip1", edit(time = null)).getOrThrow()
        assertNull(dao.rows.value.getValue(id).time)
    }

    @Test
    fun dateAndTime_areStoredAsPlainText_whateverTheTimeZone() = runTest {
        listOf("Pacific/Kiritimati", "Pacific/Pago_Pago", "UTC").forEach { zone ->
            val id = repo(ZoneId.of(zone)).create("trip1", edit()).getOrThrow()
            val saved = dao.rows.value.getValue(id)
            assertEquals("2027-07-02", saved.date)
            assertEquals("19:30", saved.time)
        }
    }

    @Test
    fun create_forAMissingTrip_fails() = runTest {
        val result = repo().create("nope", edit())
        assertTrue(result.exceptionOrNull() is ItineraryException.TripNotFound)
        assertTrue(dao.rows.value.isEmpty())
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun create_withInvalidInput_writesNothing() = runTest {
        val blank = repo().create("trip1", edit(title = " "))
        assertEquals(ItineraryValidationError.TitleEmpty, (blank.exceptionOrNull() as ItineraryException.Invalid).error)

        val outside = repo().create("trip1", edit(date = LocalDate.of(2027, 7, 4)))
        assertEquals(ItineraryValidationError.DateOutsideTrip, (outside.exceptionOrNull() as ItineraryException.Invalid).error)

        assertTrue(dao.rows.value.isEmpty())
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun create_withoutAnActiveSpace_fails() = runTest {
        holder.set(null)
        assertTrue(repo().create("trip1", edit()).exceptionOrNull() is ItineraryException.NoActiveSpace)
    }

    @Test
    fun update_sendsOnlyTheChangedFields() = runTest {
        val repo = repo()
        val id = repo.create("trip1", edit()).getOrThrow()
        repo.update(id, edit(date = LocalDate.of(2027, 7, 3))).getOrThrow()

        val (updatedId, changes) = remote.updates.single()
        assertEquals(id, updatedId)
        assertEquals(setOf(ItineraryFields.DATE), changes.keys)
    }

    @Test
    fun update_canClearTheTime() = runTest {
        val repo = repo()
        val id = repo.create("trip1", edit()).getOrThrow()
        repo.update(id, edit(time = null)).getOrThrow()
        assertNull(dao.rows.value.getValue(id).time)
        assertTrue(remote.updates.single().second.containsKey(ItineraryFields.TIME))
    }

    @Test
    fun update_withNoRealChange_performsNoWrite() = runTest {
        val repo = repo()
        val id = repo.create("trip1", edit()).getOrThrow()
        repo.update(id, edit()).getOrThrow()
        assertTrue(remote.updates.isEmpty())
    }

    @Test
    fun update_toADayOutsideTheTrip_changesNothing() = runTest {
        val repo = repo()
        val id = repo.create("trip1", edit()).getOrThrow()
        val result = repo.update(id, edit(date = LocalDate.of(2027, 8, 1)))
        assertTrue(result.exceptionOrNull() is ItineraryException.Invalid)
        assertEquals("2027-07-02", dao.rows.value.getValue(id).date)
        assertTrue(remote.updates.isEmpty())
    }

    @Test
    fun update_ofUnknownId_isNotFound() = runTest {
        assertTrue(repo().update("missing", edit()).exceptionOrNull() is ItineraryException.NotFound)
    }

    @Test
    fun delete_removesLocallyAndSendsDelete() = runTest {
        val repo = repo()
        val id = repo.create("trip1", edit()).getOrThrow()
        repo.delete(id).getOrThrow()
        assertTrue(dao.rows.value.isEmpty())
        assertEquals(listOf(id), remote.deletes)
    }

    @Test
    fun delete_ofUnknownId_isNotFound_andSendsNothing() = runTest {
        assertTrue(repo().delete("missing").exceptionOrNull() is ItineraryException.NotFound)
        assertTrue(remote.deletes.isEmpty())
    }

    @Test
    fun deleteForTrip_removesOnlyThatTripsItems_inOneBulkWrite() = runTest {
        val repo = repo()
        val a = repo.create("trip1", edit("A")).getOrThrow()
        val b = repo.create("trip1", edit("B")).getOrThrow()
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
        repo().create("trip1", edit()).getOrThrow()
        runCurrent()
        assertEquals(1, reporter.writeFailures.size)
    }

    @Test
    fun create_storesTheEndTimeAsText() = runTest {
        val id = repo().create("trip1", edit(endTime = LocalTime.of(21, 5))).getOrThrow()
        assertEquals("21:05", dao.rows.value.getValue(id).endTime)
        assertEquals(LocalTime.of(21, 5), repo().observeForTrip("trip1").first().single().endTime)
    }

    @Test
    fun create_rejectsAnEndTimeThatIsNotAfterTheStart_orHasNoStart() = runTest {
        val notAfter = repo().create("trip1", edit(endTime = LocalTime.of(19, 30)))
        assertEquals(ItineraryValidationError.EndNotAfterStart, (notAfter.exceptionOrNull() as ItineraryException.Invalid).error)
        val noStart = repo().create("trip1", edit(time = null, endTime = LocalTime.of(20, 0)))
        assertEquals(ItineraryValidationError.EndWithoutStart, (noStart.exceptionOrNull() as ItineraryException.Invalid).error)
        assertTrue(dao.rows.value.isEmpty())
    }

    @Test
    fun update_sendsTheEndTimeOnlyWhenItChanges() = runTest {
        val repo = repo()
        val id = repo.create("trip1", edit()).getOrThrow()
        repo.update(id, edit(endTime = LocalTime.of(22, 0))).getOrThrow()
        assertEquals(setOf(ItineraryFields.END_TIME), remote.updates.single().second.keys)
    }

    @Test
    fun newItems_goLastOnTheirDay_eachDayCountingOnItsOwn() = runTest {
        val repo = repo()
        val a = repo.create("trip1", edit("A", time = null)).getOrThrow()
        val b = repo.create("trip1", edit("B", time = null)).getOrThrow()
        val otherDay = repo.create("trip1", edit("C", date = LocalDate.of(2027, 7, 3), time = null)).getOrThrow()
        assertEquals(0, dao.rows.value.getValue(a).position)
        assertEquals(1, dao.rows.value.getValue(b).position)
        assertEquals(0, dao.rows.value.getValue(otherDay).position)
    }

    @Test
    fun movingAnItemToAnotherDay_putsItLastThere() = runTest {
        val repo = repo()
        val a = repo.create("trip1", edit("A", time = null)).getOrThrow()
        repo.create("trip1", edit("B", date = LocalDate.of(2027, 7, 3), time = null)).getOrThrow()
        repo.update(a, edit("A", date = LocalDate.of(2027, 7, 3), time = null)).getOrThrow()
        assertEquals(1, dao.rows.value.getValue(a).position)
        assertTrue(ItineraryFields.POSITION in remote.updates.last().second.keys)
    }

    @Test
    fun move_swapsTwoItemsAtTheSameTime_andWritesBoth() = runTest {
        val repo = repo()
        val a = repo.create("trip1", edit("A", time = null)).getOrThrow()
        val b = repo.create("trip1", edit("B", time = null)).getOrThrow()
        remote.updates.clear()

        repo.move(b, up = true).getOrThrow()

        assertEquals(1, dao.rows.value.getValue(a).position)
        assertEquals(0, dao.rows.value.getValue(b).position)
        assertEquals(setOf(a, b), remote.updates.map { it.first }.toSet())
        assertTrue(remote.updates.all { it.second.keys == setOf(ItineraryFields.POSITION) })
        val ordered = com.twofold.app.domain.model.ItineraryLogic.ordered(repo.observeForTrip("trip1").first())
        assertEquals(listOf(b, a), ordered.map { it.id })
    }

    @Test
    fun move_atTheEndOfItsGroup_writesNothing() = runTest {
        val repo = repo()
        val a = repo.create("trip1", edit("A", time = null)).getOrThrow()
        repo.create("trip1", edit("B", time = null)).getOrThrow()
        remote.updates.clear()
        repo.move(a, up = true).getOrThrow()
        assertTrue(remote.updates.isEmpty())
    }

    @Test
    fun move_ofAnUnknownItem_isNotFound() = runTest {
        assertTrue(repo().move("missing", up = true).exceptionOrNull() is ItineraryException.NotFound)
    }

    @Test
    fun observeForTrip_mapsToDomain_andSkipsUnreadableRows() = runTest {
        val repo = repo()
        val id = repo.create("trip1", edit()).getOrThrow()
        dao.upsert(dao.rows.value.getValue(id).copy(id = "bad", time = "not-a-time"))
        dao.upsert(dao.rows.value.getValue(id).copy(id = "bad2", date = "not-a-date"))

        val items = repo.observeForTrip("trip1").first()

        assertEquals(listOf(id), items.map { it.id })
        assertEquals(LocalTime.of(19, 30), items.single().time)
        assertEquals(LocalDate.of(2027, 7, 2), items.single().date)
    }
}
