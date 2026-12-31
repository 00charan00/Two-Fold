package com.twofold.app.domain.model

import java.time.Instant

/**
 * The kinds of shared record whose deletion needs the other partner's approval. [collection] is the Firestore
 * collection name, which the security rules use in the request id (`<collection>_<itemId>`); never rename one.
 */
enum class DeletableKind(val collection: String) {
    REMINDER("reminders"),
    BUCKET("bucketItems"),
    PLACE("places"),
    WATCH("watchItems"),
    TRIP("trips"),
    SUBSCRIPTION("subscriptions"),
    ITINERARY("itineraryItems"),
    PACKING_ITEM("packingItems"),
    PACKING_TEMPLATE("packingTemplates"),
    EXPENSE("expenses"),
    HOLIDAY("holidays"),
    IMPORTANT_DATE("importantDates"),
    VAULT_ENTRY("vaultEntries"),
    ;

    companion object {
        fun fromCollection(collection: String?): DeletableKind? = entries.firstOrNull { it.collection == collection }
    }
}

/** "[requestedBy] wants to delete this item; the other partner has not answered yet." */
data class DeleteRequest(
    val id: String,
    val kind: DeletableKind,
    val itemId: String,
    /** The item's name as it was when asked, so the partner can recognise it. */
    val title: String,
    val requestedBy: String,
    val createdAt: Instant,
    val pendingSync: Boolean,
) {
    companion object {
        fun idFor(kind: DeletableKind, itemId: String): String = "${kind.collection}_$itemId"
    }
}

/** What happened when someone asked to delete something. */
enum class DeleteOutcome {
    /** Nobody needed to be asked (or the partner had already asked), so the item is gone. */
    DELETED,

    /** A request was sent; the item stays until the partner approves. */
    ASKED,

    /** This person had already asked and the partner has not answered. */
    ALREADY_ASKED,
}
