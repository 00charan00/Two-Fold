package com.twofold.app.data.bucket

import androidx.room.withTransaction
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.retryWithBackoff
import com.twofold.app.core.sync.snapshotFlow
import com.twofold.app.data.local.BucketItemDao
import com.twofold.app.data.local.BucketItemEntity
import com.twofold.app.data.local.TwoFoldDatabase
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the local `bucket_items` table in step with Firestore for one [ActiveSpace]. Same design as reminders:
 * one live query on the whole collection (a partner's "just me" items are readable, only their owner can change them),
 * `pendingSync` mirrors `metadata.hasPendingWrites`, and records deleted elsewhere are removed when a server-confirmed snapshot
 * no longer contains them.
 */
@Singleton
class FirestoreBucketSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: BucketItemDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) {
        paths.bucketItems(space.coupleId)
            .snapshotFlow()
            .retryWithBackoff(status)
            .collect { snapshot ->
                status.listenerRecovered()
                apply(space, snapshot)
            }
    }

    private suspend fun apply(space: ActiveSpace, snapshot: QuerySnapshot) {
        val upserts = mutableListOf<BucketItemEntity>()
        val removed = mutableListOf<String>()
        var unreadable = 0
        for (change in snapshot.getDocumentChanges(MetadataChanges.INCLUDE)) {
            when (change.type) {
                DocumentChange.Type.REMOVED -> removed += change.document.id
                DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                    val doc = change.document
                    val entity = doc.toBucketEntity(space.coupleId, pending = doc.metadata.hasPendingWrites())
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
