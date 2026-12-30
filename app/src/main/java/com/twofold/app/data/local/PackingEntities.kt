package com.twofold.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Local copy of `couples/{coupleId}/packingItems/{id}`. Instants are epoch milliseconds (UTC). There is deliberately
 * no foreign key to `trips`: sync can deliver an item before its trip. [pendingSync] is true from a local write until
 * the server confirms it.
 */
@Entity(
    tableName = "packing_items",
    indices = [Index("coupleId"), Index("tripId")],
)
data class PackingItemEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val tripId: String,
    val name: String,
    val packed: Boolean,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

/**
 * Local copy of `couples/{coupleId}/packingTemplates/{id}`. [itemsText] holds the template's items one per line (an
 * item never contains a line break), the same text that is stored in Firestore.
 */
@Entity(
    tableName = "packing_templates",
    indices = [Index("coupleId")],
)
data class PackingTemplateEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val name: String,
    val itemsText: String,
    val createdBy: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)
