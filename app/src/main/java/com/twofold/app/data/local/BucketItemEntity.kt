package com.twofold.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local copy of `couples/{coupleId}/bucketItems/{id}`. Instants are epoch milliseconds (UTC).
 * [targetDate] is a date-only value stored as ISO text (`2027-03-15`), never as a timestamp, so it cannot shift
 * by a day when the time zone changes. [pendingSync] is true from a local write until the server confirms it.
 */
@Entity(
    tableName = "bucket_items",
    indices = [Index("coupleId")],
)
data class BucketItemEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val scope: String,
    val ownerUid: String,
    val kind: String,
    val title: String,
    val description: String,
    val notes: String,
    val category: String,
    val priority: String,
    val targetDate: String?,
    val completed: Boolean,
    val completedAtMs: Long?,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)
