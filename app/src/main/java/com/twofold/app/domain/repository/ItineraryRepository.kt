package com.twofold.app.domain.repository

import com.twofold.app.domain.model.ItineraryEdit
import com.twofold.app.domain.model.ItineraryItem
import kotlinx.coroutines.flow.Flow

/**
 * The itinerary of the couple's trips. Reads come from the local database and update live; writes are saved
 * locally at once (`pendingSync`) and synchronised in the background. Failures carry a
 * [com.twofold.app.domain.model.ItineraryException]. Items of a trip are deleted together with the trip by
 * [com.twofold.app.data.trips.TripCascade].
 */
interface ItineraryRepository {
    fun observeForTrip(tripId: String): Flow<List<ItineraryItem>>

    suspend fun get(id: String): ItineraryItem?

    /** Returns the new item's ID. The date must be one of the trip's days. */
    suspend fun create(tripId: String, edit: ItineraryEdit): Result<String>

    /** Writes only the fields that changed; a no-op edit performs no write. */
    suspend fun update(id: String, edit: ItineraryEdit): Result<Unit>

    suspend fun delete(id: String): Result<Unit>
}
