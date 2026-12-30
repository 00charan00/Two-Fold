package com.twofold.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local copy of `couples/{coupleId}/trips/{id}`. Instants are epoch milliseconds (UTC). [startDate] and [endDate]
 * are date-only values stored as ISO text (`2027-03-15`), never as timestamps, so they cannot shift by a day when
 * the time zone changes. [status] is the chosen status key; it has a default only because it was added in database
 * version 10 (older trips read as upcoming). [pendingSync] is true from a local write until the server confirms it.
 */
@Entity(
    tableName = "trips",
    indices = [Index("coupleId")],
)
data class TripEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val name: String,
    val destination: String,
    val startDate: String,
    val endDate: String,
    val notes: String,
    @ColumnInfo(defaultValue = "'upcoming'") val status: String,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)
