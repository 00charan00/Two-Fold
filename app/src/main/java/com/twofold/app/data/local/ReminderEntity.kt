package com.twofold.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local copy of `couples/{coupleId}/reminders/{id}`. Instants are stored as epoch milliseconds (UTC).
 * [pendingSync] is true from a local write until the server confirms it.
 */
@Entity(
    tableName = "reminders",
    indices = [Index("coupleId"), Index("dueAtMs")],
)
data class ReminderEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val scope: String,
    val ownerUid: String,
    val title: String,
    val description: String,
    val dueAtMs: Long,
    val anchorAtMs: Long,
    val recurrenceUnit: String,
    val recurrenceInterval: Int,
    val remindBeforeMinutes: Int,
    val completed: Boolean,
    val completedAtMs: Long?,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)
