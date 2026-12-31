package com.twofold.app.data.approvals

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.core.sync.mirrorCollection
import com.twofold.app.data.local.DeleteRequestDao
import com.twofold.app.data.local.DeleteRequestEntity
import com.twofold.app.data.local.TwoFoldDatabase
import com.twofold.app.domain.model.DeleteOutcome
import com.twofold.app.domain.model.DeleteRequest
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.repository.SessionRepository
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/** What a repository calls instead of deleting a shared item directly. An interface so repository tests can pass straight through. */
interface DeleteGate {
    /**
     * [delete] performs the real deletion (local and remote) and is only called when the deletion is allowed.
     * [shared] is false for a "just me" item, which never needs approval.
     */
    suspend fun guard(kind: DeletableKind, itemId: String, title: String, shared: Boolean, delete: suspend () -> Unit): DeleteOutcome
}

/** Said once to the person who asked, so the screen can tell them what happened. */
data class DeleteNotice(val title: String, val alreadyAsked: Boolean)

@Singleton
class DeleteNotices @Inject constructor() {
    private val _notices = MutableSharedFlow<DeleteNotice>(extraBufferCapacity = 8)
    val notices: SharedFlow<DeleteNotice> = _notices.asSharedFlow()

    fun say(notice: DeleteNotice) {
        _notices.tryEmit(notice)
    }
}

/** Remote side of delete requests. An interface so the gate can be tested without Firebase. */
interface DeleteRequestRemote {
    fun create(space: ActiveSpace, entity: DeleteRequestEntity): RemoteWrite

    fun delete(space: ActiveSpace, id: String): RemoteWrite
}

@Singleton
class FirestoreDeleteRequestRemote @Inject constructor(
    private val paths: FirestorePaths,
) : DeleteRequestRemote {
    override fun create(space: ActiveSpace, entity: DeleteRequestEntity): RemoteWrite {
        val task = paths.deleteRequest(space.coupleId, entity.id).set(
            mapOf(
                "kind" to entity.kind,
                "itemId" to entity.itemId,
                "title" to entity.title,
                "requestedBy" to entity.requestedBy,
                "createdAt" to FieldValue.serverTimestamp(),
            ),
        )
        return RemoteWrite { task.await() }
    }

    override fun delete(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.deleteRequest(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }
}

internal fun DocumentSnapshot.toDeleteRequestEntity(coupleId: String, pending: Boolean): DeleteRequestEntity? {
    val kind = getString("kind") ?: return null
    if (DeletableKind.fromCollection(kind) == null) return null
    val itemId = getString("itemId") ?: return null
    val requestedBy = getString("requestedBy") ?: return null
    val createdAt = getTimestamp("createdAt", ServerTimestampBehavior.ESTIMATE)?.toDate()?.time ?: return null
    return DeleteRequestEntity(
        id = id,
        coupleId = coupleId,
        kind = kind,
        itemId = itemId,
        title = getString("title").orEmpty(),
        requestedBy = requestedBy,
        createdAtMs = createdAt,
        pendingSync = pending,
    )
}

internal fun DeleteRequestEntity.toDomain(): DeleteRequest? {
    val deletable = DeletableKind.fromCollection(kind) ?: return null
    return DeleteRequest(
        id = id,
        kind = deletable,
        itemId = itemId,
        title = title,
        requestedBy = requestedBy,
        createdAt = java.time.Instant.ofEpochMilli(createdAtMs),
        pendingSync = pendingSync,
    )
}

@Singleton
class FirestoreDeleteRequestSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: DeleteRequestDao,
    private val status: SyncReporter,
) : SyncModule {
    override suspend fun run(space: ActiveSpace) = mirrorCollection(
        query = paths.deleteRequests(space.coupleId),
        db = db,
        status = status,
        parse = { doc, pending -> doc.toDeleteRequestEntity(space.coupleId, pending) },
        upsertAll = dao::upsertAll,
        deleteAll = dao::deleteAll,
        confirmedIds = { dao.confirmedIds(space.coupleId) },
    )
}

/**
 * The one gate every shared delete goes through. Deleting something both partners own needs the other partner's
 * agreement, so [guard]:
 *  - deletes at once when the item is "just me", when the person has nobody to ask, or when the partner has already
 *    asked to delete it (that is the approval), and then removes the request;
 *  - otherwise sends a request and leaves the item alone until the partner approves.
 * The security rules enforce the same thing on the server, so a modified app cannot skip it.
 */
@Singleton
class DeleteApprovals @Inject constructor(
    private val dao: DeleteRequestDao,
    private val remote: DeleteRequestRemote,
    private val holder: ActiveSpaceHolder,
    private val tracker: WriteTracker,
    private val session: SessionRepository,
    private val notices: DeleteNotices,
    private val clock: Clock,
) : DeleteGate {
    override suspend fun guard(
        kind: DeletableKind,
        itemId: String,
        title: String,
        shared: Boolean,
        delete: suspend () -> Unit,
    ): DeleteOutcome {
        val space = holder.space.value
        if (space == null || !shared || !hasPartner()) {
            delete()
            return DeleteOutcome.DELETED
        }
        val id = DeleteRequest.idFor(kind, itemId)
        val existing = dao.get(id)
        if (existing != null && existing.requestedBy != space.uid) {
            // The partner already asked, so this is the approval. The request goes last: the rules need it to exist.
            delete()
            dao.delete(id)
            tracker.track(remote.delete(space, id))
            return DeleteOutcome.DELETED
        }
        if (existing != null) {
            notices.say(DeleteNotice(existing.title, alreadyAsked = true))
            return DeleteOutcome.ALREADY_ASKED
        }
        val entity = DeleteRequestEntity(
            id = id,
            coupleId = space.coupleId,
            kind = kind.collection,
            itemId = itemId,
            title = title.take(MAX_TITLE),
            requestedBy = space.uid,
            createdAtMs = clock.millis(),
            pendingSync = true,
        )
        dao.upsert(entity)
        tracker.track(remote.create(space, entity))
        notices.say(DeleteNotice(entity.title, alreadyAsked = false))
        return DeleteOutcome.ASKED
    }

    /** Takes a request back (cancel or decline) or tidies it up after approval. */
    suspend fun remove(request: DeleteRequest) {
        val space = holder.space.value ?: return
        dao.delete(request.id)
        tracker.track(remote.delete(space, request.id))
    }

    private suspend fun hasPartner(): Boolean {
        // The session starts as Loading, which says nothing about a partner, so wait for a real answer. If none comes
        // quickly, ask: the server rules decide in the end.
        val state = withTimeoutOrNull(PARTNER_LOOKUP_MS) { session.session.first { it !is SessionState.Loading } } ?: return true
        return state is SessionState.Paired
    }

    private companion object {
        const val MAX_TITLE = 120
        const val PARTNER_LOOKUP_MS = 3_000L
    }
}
