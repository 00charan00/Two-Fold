package com.twofold.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local copy of `couples/{coupleId}/places/{id}`. Instants are epoch milliseconds (UTC). [visitedOn] is a date-only
 * value stored as ISO text (`2027-03-15`), never as a timestamp, so it cannot shift by a day when the time zone
 * changes. [category] and [status] hold the enum keys. [pendingSync] is true from a local write until the server
 * confirms it.
 */
@Entity(
    tableName = "places",
    indices = [Index("coupleId")],
)
data class PlaceEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val name: String,
    val category: String,
    val area: String,
    val address: String,
    val notes: String,
    val status: String,
    val visitedOn: String?,
    val rating: Int,
    val favourite: Boolean,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)
