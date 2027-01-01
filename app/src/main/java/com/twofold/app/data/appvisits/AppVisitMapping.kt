package com.twofold.app.data.appvisits

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.data.local.AppVisitEntity
import com.twofold.app.domain.model.AppVisit
import java.time.Instant

/** Firestore field names for `couples/{id}/appVisits/{id}`. Keep in sync with `firestore.rules`. */
internal object AppVisitFields {
    const val OWNER_UID = "ownerUid"
    const val VISITED_AT = "visitedAt"
}

internal fun AppVisitEntity.toDomain(): AppVisit = AppVisit(
    id = id,
    ownerUid = ownerUid,
    visitedAt = Instant.ofEpochMilli(visitedAtMs),
)

internal fun AppVisitEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    AppVisitFields.OWNER_UID to ownerUid,
    AppVisitFields.VISITED_AT to FieldValue.serverTimestamp(),
)

/** Returns null if a required field is missing or unreadable, so one bad document is counted, not crashed on. */
internal fun DocumentSnapshot.toAppVisitEntity(coupleId: String, pending: Boolean): AppVisitEntity? {
    val ownerUid = getString(AppVisitFields.OWNER_UID)?.takeIf { it.isNotBlank() } ?: return null
    val visitedAtMs = getTimestamp(AppVisitFields.VISITED_AT, ServerTimestampBehavior.ESTIMATE)?.toDate()?.time
        ?: System.currentTimeMillis()
    return AppVisitEntity(
        id = id,
        coupleId = coupleId,
        ownerUid = ownerUid,
        visitedAtMs = visitedAtMs,
        pendingSync = pending,
    )
}
