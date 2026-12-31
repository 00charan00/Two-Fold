package com.twofold.app.data.approvals

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.DeleteRequestDao
import com.twofold.app.data.local.DeleteRequestEntity
import com.twofold.app.domain.model.Couple
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.domain.model.DeleteOutcome
import com.twofold.app.domain.model.Member
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.model.UserProfile
import com.twofold.app.domain.repository.SessionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class DeleteApprovalsTest {
    private class FakeDao : DeleteRequestDao {
        val rows = MutableStateFlow<Map<String, DeleteRequestEntity>>(emptyMap())
        override fun observeAll(coupleId: String): Flow<List<DeleteRequestEntity>> = rows.map { it.values.toList() }
        override suspend fun get(id: String) = rows.value[id]
        override suspend fun upsert(entity: DeleteRequestEntity) {
            rows.value = rows.value + (entity.id to entity)
        }
        override suspend fun upsertAll(entities: List<DeleteRequestEntity>) = entities.forEach { upsert(it) }
        override suspend fun delete(id: String) {
            rows.value = rows.value - id
        }
        override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
        override suspend fun confirmedIds(coupleId: String) = rows.value.values.filter { !it.pendingSync }.map { it.id }
        override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
    }

    private class FakeRemote : DeleteRequestRemote {
        val creates = mutableListOf<DeleteRequestEntity>()
        val deletes = mutableListOf<String>()
        override fun create(space: ActiveSpace, entity: DeleteRequestEntity) = RemoteWrite { }.also { creates += entity }
        override fun delete(space: ActiveSpace, id: String) = RemoteWrite { }.also { deletes += id }
    }

    private class FakeReporter : SyncReporter {
        override fun reportWriteFailure(error: Throwable) = Unit
        override fun reportListenerFailure(error: Throwable) = Unit
        override fun reportUnreadable(count: Int) = Unit
        override fun listenerRecovered() = Unit
    }

    private val dao = FakeDao()
    private val remote = FakeRemote()
    private val notices = DeleteNotices()
    private val holder = ActiveSpaceHolder().also { it.set(ActiveSpace("couple1", "alice")) }
    private val alice = Member("alice", "Alice")
    private val bob = Member("bob", "Bob")
    private val profile = UserProfile("alice", "Alice", "couple1")
    private val couple = Couple("couple1", "alice", listOf("alice", "bob"))

    private fun TestScope.gate(
        state: SessionState = SessionState.Paired(profile, couple, alice, bob),
        session: Flow<SessionState> = MutableStateFlow(state),
    ) = DeleteApprovals(
        dao, remote, holder, WriteTracker(FakeReporter(), backgroundScope),
        object : SessionRepository {
            override val session: Flow<SessionState> = session
        },
        notices, Clock.fixed(Instant.parse("2027-01-01T08:00:00Z"), ZoneOffset.UTC),
    )

    private fun partnersRequest(kind: DeletableKind = DeletableKind.TRIP, itemId: String = "t1") = DeleteRequestEntity(
        id = "${kind.collection}_$itemId", coupleId = "couple1", kind = kind.collection, itemId = itemId,
        title = "Goa", requestedBy = "bob", createdAtMs = 1L, pendingSync = false,
    )

    @Test
    fun aSharedItem_isNotDeleted_butAsksThePartner() = runTest {
        var deleted = false
        val outcome = gate().guard(DeletableKind.TRIP, "t1", "Goa", shared = true) { deleted = true }

        assertEquals(DeleteOutcome.ASKED, outcome)
        assertFalse(deleted)
        val request = remote.creates.single()
        assertEquals("trips_t1", request.id)
        assertEquals("trips", request.kind)
        assertEquals("t1", request.itemId)
        assertEquals("alice", request.requestedBy)
        assertTrue(request.pendingSync)
        assertEquals(request, dao.rows.value["trips_t1"])
    }

    @Test
    fun aSessionThatStartsAsLoading_isWaitedForNotTreatedAsNoPartner() = runTest {
        var deleted = false
        val startsLoading = flow {
            emit(SessionState.Loading)
            emit(SessionState.Paired(profile, couple, alice, bob))
        }
        val outcome = gate(session = startsLoading).guard(DeletableKind.TRIP, "t1", "Goa", shared = true) { deleted = true }

        assertEquals(DeleteOutcome.ASKED, outcome)
        assertFalse(deleted)
    }

    @Test
    fun askingTwice_doesNotSendASecondRequest() = runTest {
        val gate = gate()
        gate.guard(DeletableKind.TRIP, "t1", "Goa", shared = true) { }
        val second = gate.guard(DeletableKind.TRIP, "t1", "Goa", shared = true) { error("must not delete") }

        assertEquals(DeleteOutcome.ALREADY_ASKED, second)
        assertEquals(1, remote.creates.size)
    }

    @Test
    fun aJustMeItem_isDeletedAtOnce_withoutAskingAnyone() = runTest {
        var deleted = false
        val outcome = gate().guard(DeletableKind.REMINDER, "r1", "Mine", shared = false) { deleted = true }

        assertEquals(DeleteOutcome.DELETED, outcome)
        assertTrue(deleted)
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun withNoPartnerYet_aSharedItemIsDeletedAtOnce() = runTest {
        var deleted = false
        val me = SessionState.AwaitingPartner(profile, couple, alice)
        val outcome = gate(me).guard(DeletableKind.TRIP, "t1", "Goa", shared = true) { deleted = true }

        assertEquals(DeleteOutcome.DELETED, outcome)
        assertTrue(deleted)
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun whenThePartnerAlreadyAsked_deletingIsTheApproval_andTheRequestGoesAfterTheItem() = runTest {
        dao.upsert(partnersRequest())
        val order = mutableListOf<String>()
        val outcome = gate().guard(DeletableKind.TRIP, "t1", "Goa", shared = true) { order += "item" }

        assertEquals(DeleteOutcome.DELETED, outcome)
        assertEquals(listOf("item"), order)
        assertNull(dao.rows.value["trips_t1"])
        assertEquals(listOf("trips_t1"), remote.deletes)
        assertTrue(remote.creates.isEmpty())
    }

    @Test
    fun aRequestForOneKind_isNotAnApprovalForAnotherKindWithTheSameId() = runTest {
        dao.upsert(partnersRequest(DeletableKind.BUCKET, "x1"))
        val outcome = gate().guard(DeletableKind.PLACE, "x1", "Cafe", shared = true) { error("must not delete") }

        assertEquals(DeleteOutcome.ASKED, outcome)
    }

    @Test
    fun removingARequest_deletesItLocallyAndRemotely() = runTest {
        dao.upsert(partnersRequest())
        val request = dao.rows.value.getValue("trips_t1").toDomain()!!
        gate().remove(request)

        assertNull(dao.rows.value["trips_t1"])
        assertEquals(listOf("trips_t1"), remote.deletes)
    }
}
