package com.twofold.app.domain.repository

import com.twofold.app.domain.model.PackingCategory
import com.twofold.app.domain.model.PackingEntry
import com.twofold.app.domain.model.PackingItem
import com.twofold.app.domain.model.PackingTemplate
import kotlinx.coroutines.flow.Flow

/**
 * Packing lists of the couple's trips. Reads come from the local database and update live; writes are saved locally
 * at once (`pendingSync`) and synchronised in the background. Failures carry a
 * [com.twofold.app.domain.model.PackingException]. A trip's items are deleted with the trip by
 * [com.twofold.app.data.trips.TripCascade].
 */
interface PackingRepository {
    fun observeForTrip(tripId: String): Flow<List<PackingItem>>

    /** Returns the new item's ID. */
    suspend fun add(
        tripId: String,
        name: String,
        category: PackingCategory = PackingCategory.OTHER,
        customCategory: String? = null,
    ): Result<String>

    /**
     * Adds every entry whose name is not already on the trip's list (ignoring upper/lower case), in one write, each with
     * its category. Returns how many were actually added, so the caller can say "Added 7 items (3 were already there)".
     */
    suspend fun addMany(tripId: String, entries: List<PackingEntry>): Result<Int>

    suspend fun setPacked(id: String, packed: Boolean): Result<Unit>

    /** Changes an item's name and category (only what changed is written). */
    suspend fun update(id: String, name: String, category: PackingCategory, customCategory: String? = null): Result<Unit>

    /** Puts every packed item of the trip back to still-to-pack, in one write. Returns how many were changed. */
    suspend fun uncheckAll(tripId: String): Result<Int>

    suspend fun delete(id: String): Result<Unit>
}

/** Reusable packing lists shared by both partners. */
interface PackingTemplateRepository {
    fun observeAll(): Flow<List<PackingTemplate>>

    suspend fun get(id: String): PackingTemplate?

    /** Returns the new template's ID. [items] are cleaned and de-duplicated; at least one is required. */
    suspend fun create(name: String, items: List<PackingEntry>): Result<String>

    /** Replaces a template's name and items (only what changed is written). The original list on any trip is untouched. */
    suspend fun update(id: String, name: String, items: List<PackingEntry>): Result<Unit>

    suspend fun delete(id: String): Result<Unit>
}
