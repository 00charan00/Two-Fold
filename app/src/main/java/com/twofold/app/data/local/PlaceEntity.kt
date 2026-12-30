package com.twofold.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local copy of `couples/{coupleId}/places/{id}`. Instants are epoch milliseconds (UTC). [plannedOn] and [visitedOn]
 * are date-only values stored as ISO text (`2027-03-15`), never as timestamps, so they cannot shift by a day when the
 * time zone changes. [category], [status] and [scope] hold the enum keys. [pendingSync] is true from a local write until
 * the server confirms it. [scope] and [ownerUid] have defaults only because they were added in database version 9 (every
 * place before that was shared).
 */
@Entity(
    tableName = "places",
    indices = [Index("coupleId")],
)
data class PlaceEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    @ColumnInfo(defaultValue = "'shared'") val scope: String,
    @ColumnInfo(defaultValue = "''") val ownerUid: String,
    val name: String,
    val category: String,
    val area: String,
    val address: String,
    /** The optional map link. Added in database version 12; older places have none. */
    @ColumnInfo(defaultValue = "''") val mapLink: String,
    val notes: String,
    val status: String,
    val plannedOn: String?,
    val visitedOn: String?,
    val rating: Int,
    val favourite: Boolean,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)
