package com.twofold.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local copy of `couples/{coupleId}/itineraryItems/{id}`. Instants are epoch milliseconds (UTC). [date] is a
 * date-only ISO text (`2027-03-15`) and [time] a wall-clock `HH:mm` text (or null for an all-day item); neither is a
 * timestamp, so neither can shift when the time zone changes. There is deliberately no foreign key to `trips`: sync
 * can deliver an item before its trip. [pendingSync] is true from a local write until the server confirms it.
 */
@Entity(
    tableName = "itinerary_items",
    indices = [Index("coupleId"), Index("tripId")],
)
data class ItineraryItemEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val tripId: String,
    val date: String,
    val time: String?,
    val title: String,
    val place: String,
    val notes: String,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)
