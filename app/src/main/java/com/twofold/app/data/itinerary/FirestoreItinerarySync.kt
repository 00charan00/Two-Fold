package com.twofold.app.data.itinerary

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
import com.twofold.app.data.local.ItineraryItemDao
import com.twofold.app.data.local.ItineraryItemEntity
import com.twofold.app.data.local.TwoFoldDatabase
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the local `itinerary_items` table in step with Firestore for one [ActiveSpace]. Itinerary items are always
 * shared, so there is one live query over the whole collection. `pendingSync` mirrors `metadata.hasPendingWrites`,
 * and items deleted elsewhere are removed when a server-confirmed snapshot no longer contains them.
 */
@Singleton
class FirestoreItinerarySync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: ItineraryItemDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) {
        paths.itineraryItems(space.coupleId)
            .snapshotFlow()
            .retryWithBackoff(status)
            .collect { snapshot ->
                status.listenerRecovered()
                apply(space, snapshot)
            }
    }

    private suspend fun apply(space: ActiveSpace, snapshot: QuerySnapshot) {
        val upserts = mutableListOf<ItineraryItemEntity>()
        val removed = mutableListOf<String>()
        var unreadable = 0
        for (change in snapshot.getDocumentChanges(MetadataChanges.INCLUDE)) {
            when (change.type) {
                DocumentChange.Type.REMOVED -> removed += change.document.id
                DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                    val doc = change.document
                    val entity = doc.toItineraryEntity(space.coupleId, pending = doc.metadata.hasPendingWrites())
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
                val gone = dao.confirmedIds(space.coupleId).filterNot { it in present }
                if (gone.isNotEmpty()) dao.deleteAll(gone)
            }
        }
        if (unreadable > 0) status.reportUnreadable(unreadable)
    }
}
