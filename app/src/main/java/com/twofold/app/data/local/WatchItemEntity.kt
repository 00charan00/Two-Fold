package com.twofold.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local copy of `couples/{coupleId}/watchItems/{id}`. Instants are epoch milliseconds (UTC). [watchedOn] is a date-only
 * value stored as ISO text (`2027-03-15`), never as a timestamp. [type], [status] and [scope] hold the enum keys.
 * [pendingSync] is true from a local write until the server confirms it.
 */
@Entity(
    tableName = "watch_items",
    indices = [Index("coupleId")],
)
data class WatchItemEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val scope: String,
    val ownerUid: String,
    val title: String,
    val type: String,
    val genre: String,
    val language: String,
    val platform: String,
    val releaseYear: Int?,
    val description: String,
    val notes: String,
    val status: String,
    val rating: Int,
    val watchedOn: String?,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)
