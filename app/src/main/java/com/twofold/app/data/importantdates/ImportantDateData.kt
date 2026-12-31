package com.twofold.app.data.importantdates

import androidx.room.withTransaction
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.QuerySnapshot
import com.twofold.app.core.firestore.FirestorePaths
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncModule
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.core.sync.retryWithBackoff
import com.twofold.app.core.sync.snapshotFlow
import com.twofold.app.data.local.ImportantDateDao
import com.twofold.app.data.local.ImportantDateEntity
import com.twofold.app.data.local.TwoFoldDatabase
import com.twofold.app.domain.model.ImportantDate
import com.twofold.app.domain.model.ImportantDateKind
import kotlinx.coroutines.tasks.await
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeParseException
import javax.inject.Inject
import javax.inject.Singleton

/** Firestore field names for `couples/{id}/importantDates/{id}`. Keep in sync with `firestore.rules`. */
internal object ImportantDateFields {
    const val KIND = "kind"
    const val TITLE = "title"
    const val DATE = "date"
    const val YEARLY = "yearly"
    const val CREATED_BY = "createdBy"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"
}

/** Returns null if the stored values are unreadable, so one bad row never crashes the list. */
internal fun ImportantDateEntity.toDomain(): ImportantDate? {
    val kind = ImportantDateKind.fromKey(kind) ?: return null
    val day = parseDate(date) ?: return null
    return ImportantDate(
        id = id,
        kind = kind,
        title = title,
        date = day,
        yearly = yearly,
        createdBy = createdBy,
        createdAt = Instant.ofEpochMilli(createdAtMs),
        updatedAt = Instant.ofEpochMilli(updatedAtMs),
        pendingSync = pendingSync,
    )
}

/** The fields that differ; only these are sent on update. The kind and creator never change. */
internal fun importantDateChanges(old: ImportantDateEntity, new: ImportantDateEntity): Map<String, Any?> = buildMap {
    if (old.title != new.title) put(ImportantDateFields.TITLE, new.title)
    if (old.date != new.date) put(ImportantDateFields.DATE, new.date)
    if (old.yearly != new.yearly) put(ImportantDateFields.YEARLY, new.yearly)
}

internal fun ImportantDateEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    ImportantDateFields.KIND to kind,
    ImportantDateFields.TITLE to title,
    ImportantDateFields.DATE to date,
    ImportantDateFields.YEARLY to yearly,
    ImportantDateFields.CREATED_BY to createdBy,
    ImportantDateFields.CREATED_AT to FieldValue.serverTimestamp(),
    ImportantDateFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

/** Returns null if a required field is missing or malformed so the caller can count and report the record. */
internal fun DocumentSnapshot.toImportantDateEntity(coupleId: String, pending: Boolean): ImportantDateEntity? {
    val estimate = ServerTimestampBehavior.ESTIMATE
    fun millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

    val kind = getString(ImportantDateFields.KIND)?.takeIf { ImportantDateKind.fromKey(it) != null } ?: return null
    val title = getString(ImportantDateFields.TITLE)?.takeIf { it.isNotBlank() } ?: return null
    val date = getString(ImportantDateFields.DATE)?.takeIf { parseDate(it) != null } ?: return null
    val now = System.currentTimeMillis()
    return ImportantDateEntity(
        id = id,
        coupleId = coupleId,
        kind = kind,
        title = title,
        date = date,
        yearly = getBoolean(ImportantDateFields.YEARLY) ?: false,
        createdBy = getString(ImportantDateFields.CREATED_BY).orEmpty(),
        createdAtMs = millis(ImportantDateFields.CREATED_AT) ?: now,
        updatedAtMs = millis(ImportantDateFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

private fun parseDate(text: String): LocalDate? = try {
    LocalDate.parse(text)
} catch (_: DateTimeParseException) {
    null
}

/** Remote side of important-date writes. An interface so repository logic can be tested without Firebase. */
interface ImportantDateRemote {
    fun create(space: ActiveSpace, entity: ImportantDateEntity): RemoteWrite

    /** [changes] holds only the fields that changed (see [importantDateChanges]). */
    fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite

    fun delete(space: ActiveSpace, id: String): RemoteWrite
}

/** Writes are issued without waiting for the server; the SDK queues them durably and retries. Edits send only changed fields. */
@Singleton
class FirestoreImportantDateRemote @Inject constructor(
    private val paths: FirestorePaths,
) : ImportantDateRemote {

    override fun create(space: ActiveSpace, entity: ImportantDateEntity): RemoteWrite {
        val task = paths.importantDate(space.coupleId, entity.id).set(entity.toFirestoreCreate())
        return RemoteWrite { task.await() }
    }

    override fun update(space: ActiveSpace, id: String, changes: Map<String, Any?>): RemoteWrite {
        val task = paths.importantDate(space.coupleId, id).update(changes + (ImportantDateFields.UPDATED_AT to FieldValue.serverTimestamp()))
        return RemoteWrite { task.await() }
    }

    override fun delete(space: ActiveSpace, id: String): RemoteWrite {
        val task = paths.importantDate(space.coupleId, id).delete()
        return RemoteWrite { task.await() }
    }
}

/** Keeps the local `important_dates` table in step with Firestore for one [ActiveSpace] (one live query on the collection). */
@Singleton
class FirestoreImportantDateSync @Inject constructor(
    private val paths: FirestorePaths,
    private val db: TwoFoldDatabase,
    private val dao: ImportantDateDao,
    private val status: SyncReporter,
) : SyncModule {

    override suspend fun run(space: ActiveSpace) {
        paths.importantDates(space.coupleId)
            .snapshotFlow()
            .retryWithBackoff(status)
            .collect { snapshot ->
                status.listenerRecovered()
                apply(space, snapshot)
            }
    }

    private suspend fun apply(space: ActiveSpace, snapshot: QuerySnapshot) {
        val upserts = mutableListOf<ImportantDateEntity>()
        val removed = mutableListOf<String>()
        var unreadable = 0
        for (change in snapshot.getDocumentChanges(MetadataChanges.INCLUDE)) {
            when (change.type) {
                DocumentChange.Type.REMOVED -> removed += change.document.id
                DocumentChange.Type.ADDED, DocumentChange.Type.MODIFIED -> {
                    val doc = change.document
                    val entity = doc.toImportantDateEntity(space.coupleId, pending = doc.metadata.hasPendingWrites())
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
