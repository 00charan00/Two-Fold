package com.twofold.app.data.reminders

import androidx.room.withTransaction
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot
import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.data.local.ReminderDao
import com.twofold.app.data.local.ReminderEntity
import com.twofold.app.data.local.TwoFoldDatabase
import com.twofold.app.domain.model.ReminderScope
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Keeps the local `reminders` table in step with Firestore for one [ActiveSpace].
 *
 * Two live queries are used because personal reminders must only ever be requested by their owner
 * (the security rules reject a query that could return someone else's personal records):
 *  - shared:   `scope == "shared"`
 *  - personal: `scope == "personal" && ownerUid == me`
 *
 * Each document is written to Room with `pendingSync = metadata.hasPendingWrites`, so a record only stops
 * being "pending" once the server has confirmed it. Records deleted elsewhere are removed locally when a
 * server-confirmed snapshot no longer contains them.
 */
@Singleton
class FirestoreReminderSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: ReminderDao,
    private val status: SyncReporter,
) : SyncModule {
    /** Runs until cancelled (when the space changes or the user signs out). */
    override suspend fun run(space: ActiveSpace): Unit = coroutineScope {
        for (scope in ReminderScope.entries) {
            launch {
                snapshots(space, scope)
                    .retryWhen { cause, attempt ->
                        status.reportListenerFailure(cause)
                        delay(minOf(60_000L, 1_000L shl minOf(attempt, 6L).toInt()))
                        true
                    }
                    .collect { snapshot ->
                        status.listenerRecovered()
                        apply(space, scope, snapshot)
                    }
            }
        }
    }

    private fun query(space: ActiveSpace, scope: ReminderScope): Query {
        val reminders = paths.reminders(space.coupleId)
        return when (scope) {
            ReminderScope.SHARED -> reminders.whereEqualTo(ReminderFields.SCOPE, ReminderScope.SHARED.key)
            ReminderScope.PERSONAL -> reminders
                .whereEqualTo(ReminderFields.SCOPE, ReminderScope.PERSONAL.key)
                .whereEqualTo(ReminderFields.OWNER_UID, space.uid)
        }
    }

    private fun snapshots(space: ActiveSpace, scope: ReminderScope): Flow<QuerySnapshot> = callbackFlow {
        val registration = query(space, scope).addSnapshotListener(MetadataChanges.INCLUDE) { snapshot, error ->
            if (error != null) close(error) else if (snapshot != null) trySend(snapshot)
        }
        awaitClose { registration.remove() }
    }

    private suspend fun apply(space: ActiveSpace, scope: ReminderScope, snapshot: QuerySnapshot) {
        val upserts = mutableListOf<ReminderEntity>()
        val removed = mutableListOf<String>()
        var unreadable = 0
        for (change in snapshot.getDocumentChanges(MetadataChanges.INCLUDE)) {
            when (change.type) {
                DocumentChange.Type.REMOVED -> removed += change.document.id
                DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                    val doc = change.document
                    val entity = doc.toReminderEntity(space.coupleId, pending = doc.metadata.hasPendingWrites())
                    if (entity != null) upserts += entity else unreadable++
                }
            }
        }
        val serverConfirmed = !snapshot.metadata.isFromCache
        db.withTransaction {
            if (upserts.isNotEmpty()) dao.upsertAll(upserts)
            if (removed.isNotEmpty()) dao.deleteAll(removed)
            if (serverConfirmed) {
                // Anything we hold as confirmed that the server no longer returns was deleted elsewhere.
                val present = snapshot.documents.mapTo(HashSet()) { it.id }
                val gone = dao.confirmedIds(space.coupleId, scope.key).filterNot { it in present }
                if (gone.isNotEmpty()) dao.deleteAll(gone)
            }
        }
        if (unreadable > 0) status.reportUnreadable(unreadable)
    }
}
