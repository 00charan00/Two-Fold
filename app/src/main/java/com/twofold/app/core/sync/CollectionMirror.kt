package com.twofold.app.core.sync

import androidx.room.RoomDatabase
import androidx.room.withTransaction
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.QuerySnapshot

/**
 * Keeps one local Room table in step with one whole Firestore collection (no scope filter: every document belongs to
 * both partners). Runs until cancelled. Shared by every "always shared" module so they cannot drift apart:
 *  - `pendingSync` mirrors `metadata.hasPendingWrites`, so only the server can clear it;
 *  - a document that cannot be parsed is counted and reported, never silently dropped;
 *  - rows deleted elsewhere are removed when a server-confirmed snapshot no longer contains them (rows with a
 *    pending local change are left alone).
 *
 * [parse] turns a document into a row (or null if it is malformed). [confirmedIds] lists the ids of rows that have no
 * pending change, which is the set that is allowed to be removed.
 */
suspend fun <E> mirrorCollection(
    query: Query,
    db: RoomDatabase,
    status: SyncReporter,
    parse: (document: DocumentSnapshot, pending: Boolean) -> E?,
    upsertAll: suspend (List<E>) -> Unit,
    deleteAll: suspend (List<String>) -> Unit,
    confirmedIds: suspend () -> List<String>,
) {
    query.snapshotFlow()
        .retryWithBackoff(status)
        .collect { snapshot ->
            status.listenerRecovered()
            applySnapshot(snapshot, db, status, parse, upsertAll, deleteAll, confirmedIds)
        }
}

private suspend fun <E> applySnapshot(
    snapshot: QuerySnapshot,
    db: RoomDatabase,
    status: SyncReporter,
    parse: (DocumentSnapshot, Boolean) -> E?,
    upsertAll: suspend (List<E>) -> Unit,
    deleteAll: suspend (List<String>) -> Unit,
    confirmedIds: suspend () -> List<String>,
) {
    val upserts = mutableListOf<E>()
    val removed = mutableListOf<String>()
    var unreadable = 0
    for (change in snapshot.getDocumentChanges(MetadataChanges.INCLUDE)) {
        when (change.type) {
            DocumentChange.Type.REMOVED -> removed += change.document.id
            DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                val doc = change.document
                val row = parse(doc, doc.metadata.hasPendingWrites())
                if (row != null) upserts += row else unreadable++
            }
        }
    }
    val serverConfirmed = !snapshot.metadata.isFromCache
    db.withTransaction {
        if (upserts.isNotEmpty()) upsertAll(upserts)
        if (removed.isNotEmpty()) deleteAll(removed)
        if (serverConfirmed) {
            val present = snapshot.documents.mapTo(HashSet()) { it.id }
            val gone = confirmedIds().filterNot { it in present }
            if (gone.isNotEmpty()) deleteAll(gone)
        }
    }
    if (unreadable > 0) status.reportUnreadable(unreadable)
}
