package com.twofold.app.data.lovenotes

import androidx.room.withTransaction
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.core.sync.retryWithBackoff
import com.twofold.app.core.sync.snapshotFlow
import com.twofold.app.data.local.LoveNoteDao
import com.twofold.app.data.local.LoveNoteEntity
import com.twofold.app.data.local.TwoFoldDatabase
import com.twofold.app.domain.model.LoveNote
import com.twofold.app.domain.model.LoveNoteException
import com.twofold.app.domain.model.LoveNoteLogic
import com.twofold.app.domain.repository.LoveNoteRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Firestore field names for `couples/{id}/loveNotes/{authorUid}`. Keep in sync with `firestore.rules`. */
internal object LoveNoteFields {
    const val TEXT = "text"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
    const val HEARTED_AT = "heartedAt"
}

internal fun LoveNoteEntity.toDomain(): LoveNote = LoveNote(
    authorUid = authorUid,
    text = text,
    createdAt = Instant.ofEpochMilli(createdAtMs),
    updatedAt = Instant.ofEpochMilli(updatedAtMs),
    heartedAt = heartedAtMs?.let(Instant::ofEpochMilli),
    pendingSync = pendingSync,
)

internal fun LoveNoteEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    LoveNoteFields.TEXT to text,
    LoveNoteFields.CREATED_AT to FieldValue.serverTimestamp(),
    LoveNoteFields.UPDATED_AT to FieldValue.serverTimestamp(),
    LoveNoteFields.HEARTED_AT to null,
)

/** What a restore writes for a note: the same shape as a new note (the heart is not restored). */
internal fun loveNoteCreateFields(entity: LoveNoteEntity): Map<String, Any?> = entity.toFirestoreCreate()

/** Returns null if the text is missing, so one bad document is counted and reported instead of crashing. */
internal fun DocumentSnapshot.toLoveNoteEntity(coupleId: String, pending: Boolean): LoveNoteEntity? {
    val estimate = ServerTimestampBehavior.ESTIMATE
    fun millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

    val text = getString(LoveNoteFields.TEXT)?.takeIf { it.isNotBlank() } ?: return null
    val now = System.currentTimeMillis()
    return LoveNoteEntity(
        authorUid = id,
        coupleId = coupleId,
        text = text,
        createdAtMs = millis(LoveNoteFields.CREATED_AT) ?: now,
        updatedAtMs = millis(LoveNoteFields.UPDATED_AT) ?: now,
        heartedAtMs = millis(LoveNoteFields.HEARTED_AT),
        pendingSync = pending,
    )
}

/** Remote side of love-note writes. An interface so repository logic can be tested without Firebase. */
interface LoveNoteRemote {
    fun create(space: ActiveSpace, entity: LoveNoteEntity): RemoteWrite

    /** Rewrites the text; the heart is cleared in the same write, as the rules require. */
    fun rewrite(space: ActiveSpace, authorUid: String, text: String): RemoteWrite

    fun heart(space: ActiveSpace, authorUid: String): RemoteWrite

    fun delete(space: ActiveSpace, authorUid: String): RemoteWrite
}

@Singleton
class FirestoreLoveNoteRemote @Inject constructor(
    private val paths: FirestorePaths,
) : LoveNoteRemote {

    override fun create(space: ActiveSpace, entity: LoveNoteEntity): RemoteWrite {
        val task = paths.loveNote(space.coupleId, entity.authorUid).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun rewrite(space: ActiveSpace, authorUid: String, text: String): RemoteWrite {
        val task = paths.loveNote(space.coupleId, authorUid).update(
            mapOf(
                LoveNoteFields.TEXT to text,
                LoveNoteFields.UPDATED_AT to FieldValue.serverTimestamp(),
                LoveNoteFields.HEARTED_AT to null,
            ),
        )
        return RemoteWrite { task.await() }
    }

    override fun heart(space: ActiveSpace, authorUid: String): RemoteWrite {
        val task = paths.loveNote(space.coupleId, authorUid).update(LoveNoteFields.HEARTED_AT, FieldValue.serverTimestamp())
        return RemoteWrite { task.await() }
    }

    override fun delete(space: ActiveSpace, authorUid: String): RemoteWrite {
        val task = paths.loveNote(space.coupleId, authorUid).delete()
        return RemoteWrite { task.await() }
    }
}

/** Keeps the local `love_notes` table in step with Firestore for one [ActiveSpace] (one live query on the collection). */
@Singleton
class FirestoreLoveNoteSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: LoveNoteDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) {
        paths.loveNotes(space.coupleId)
            .snapshotFlow()
            .retryWithBackoff(status)
            .collect { snapshot ->
                status.listenerRecovered()
                apply(space, snapshot)
            }
    }

    private suspend fun apply(space: ActiveSpace, snapshot: QuerySnapshot) {
        val upserts = mutableListOf<LoveNoteEntity>()
        val removed = mutableListOf<String>()
        var unreadable = 0
        for (change in snapshot.getDocumentChanges(MetadataChanges.INCLUDE)) {
            when (change.type) {
                DocumentChange.Type.REMOVED -> removed += change.document.id
                DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                    val doc = change.document
                    val entity = doc.toLoveNoteEntity(space.coupleId, pending = doc.metadata.hasPendingWrites())
                    if (entity != null) upserts += entity else unreadable++
                }
            }
        }
        val serverConfirmed = !snapshot.metadata.isFromCache
        db.withTransaction {
            if (upserts.isNotEmpty()) dao.upsertAll(upserts)
            if (removed.isNotEmpty()) dao.deleteAll(removed)
            if (serverConfirmed) {
                val present = snapshot.documents.mapTo(HashSet()) { it.id }
                val gone = dao.confirmedIdsAll(space.coupleId).filterNot { it in present }
                if (gone.isNotEmpty()) dao.deleteAll(gone)
            }
        }
        if (unreadable > 0) status.reportUnreadable(unreadable)
    }
}

/**
 * Offline-first love notes: each write updates Room at once with `pendingSync = true` and hands the same change to
 * Firestore; only the sync listener clears `pendingSync`. A note is personal (it belongs to its writer), so removing it
 * needs no approval.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class LoveNoteRepositoryImpl @Inject constructor(
    private val dao: LoveNoteDao,
    private val remote: LoveNoteRemote,
    private val holder: ActiveSpaceHolder,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : LoveNoteRepository {

    override fun observeAll(): Flow<List<LoveNote>> = holder.space.flatMapLatest { space ->
        if (space == null) flowOf(emptyList()) else dao.observeAll(space.coupleId).map { rows -> rows.map { it.toDomain() } }
    }

    override suspend fun saveMine(text: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(LoveNoteException.NoActiveSpace())
        LoveNoteLogic.validate(text)?.let { return Result.failure(LoveNoteException.Invalid(it)) }
        val clean = text.trim()
        val now = clock.millis()
        val existing = dao.get(space.uid)
        if (existing == null) {
            val entity = LoveNoteEntity(space.uid, space.coupleId, clean, now, now, null, pendingSync = true)
            dao.upsert(entity)
            tracker.track(remote.create(space, entity))
        } else {
            if (existing.text == clean) return Result.success(Unit)
            dao.upsert(existing.copy(text = clean, updatedAtMs = now, heartedAtMs = null, pendingSync = true))
            tracker.track(remote.rewrite(space, space.uid, clean))
        }
        return Result.success(Unit)
    }

    override suspend fun deleteMine(): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(LoveNoteException.NoActiveSpace())
        dao.get(space.uid) ?: return Result.failure(LoveNoteException.NotFound())
        dao.delete(space.uid)
        tracker.track(remote.delete(space, space.uid))
        return Result.success(Unit)
    }

    override suspend fun deleteMineIfFromEarlierDay(): Result<Boolean> {
        val space = holder.space.value ?: return Result.failure(LoveNoteException.NoActiveSpace())
        val mine = dao.get(space.uid) ?: return Result.success(false)
        val written = java.time.Instant.ofEpochMilli(mine.updatedAtMs).atZone(clock.zone).toLocalDate()
        if (!written.isBefore(java.time.LocalDate.now(clock))) return Result.success(false)
        dao.delete(space.uid)
        tracker.track(remote.delete(space, space.uid))
        return Result.success(true)
    }

    override suspend fun heart(authorUid: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(LoveNoteException.NoActiveSpace())
        if (authorUid == space.uid) return Result.failure(LoveNoteException.NotPartners())
        val existing = dao.get(authorUid) ?: return Result.failure(LoveNoteException.NotFound())
        if (existing.heartedAtMs != null) return Result.success(Unit)
        dao.upsert(existing.copy(heartedAtMs = clock.millis(), pendingSync = true))
        tracker.track(remote.heart(space, authorUid))
        return Result.success(Unit)
    }
}
