package com.twofold.app.data.trips

import com.twofold.app.core.sync.ActiveSpace

/**
 * Something that owns data belonging to a trip (itinerary, later packing lists and expenses). Firestore does not
 * delete sub-data when a parent is deleted, so [TripRepositoryImpl] asks every registered cascade to remove its own
 * data before it removes the trip. Implementations are registered with a Hilt `@IntoSet` binding, so a new
 * trip-owned module cannot forget to clean up.
 */
fun interface TripCascade {
    /** Deletes everything this module stores for [tripId], locally at once and remotely (queued, retried). */
    suspend fun deleteForTrip(space: ActiveSpace, tripId: String)
}
