package com.twofold.app.data.itinerary

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.ItineraryItemDao
import com.twofold.app.data.local.ItineraryItemEntity
import com.twofold.app.data.local.TripDao
import com.twofold.app.data.trips.TripCascade
import com.twofold.app.domain.model.ItineraryEdit
import com.twofold.app.domain.model.ItineraryException
import com.twofold.app.domain.model.ItineraryItem
import com.twofold.app.domain.model.ItineraryValidation
import com.twofold.app.domain.repository.ItineraryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first itinerary, same contract as the other modules: every write updates Room at once with
 * `pendingSync = true` and hands the same change to Firestore (queued durably, retried); only the sync listener
 * clears `pendingSync`, once the server confirms. Edits send only changed fields; a no-op edit writes nothing.
 * Also the [TripCascade] that removes a trip's items when the trip is deleted.
 */
@Singleton
class ItineraryRepositoryImpl @Inject constructor(
    private val dao: ItineraryItemDao,
    private val tripDao: TripDao,
    private val remote: ItineraryRemote,
    private val holder: ActiveSpaceHolder,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : ItineraryRepository, TripCascade {

    override fun observeForTrip(tripId: String): Flow<List<ItineraryItem>> =
        dao.observeForTrip(tripId).map { rows -> rows.mapNotNull { it.toDomain() } }

    override suspend fun get(id: String): ItineraryItem? = dao.get(id)?.toDomain()

    override suspend fun create(tripId: String, edit: ItineraryEdit): Result<String> {
        val space = holder.space.value ?: return Result.failure(ItineraryException.NoActiveSpace())
        val trip = tripDao.get(tripId) ?: return Result.failure(ItineraryException.TripNotFound())
        val (start, end) = tripRange(trip.startDate, trip.endDate)
            ?: return Result.failure(ItineraryException.TripNotFound())
        ItineraryValidation.validate(edit, start, end)?.let { return Result.failure(ItineraryException.Invalid(it)) }
        val clean = ItineraryValidation.normalize(edit)
        val now = clock.millis()
        val entity = ItineraryItemEntity(
            id = UUID.randomUUID().toString(),
            coupleId = space.coupleId,
            tripId = tripId,
            date = clean.date.toString(),
            time = clean.time?.toStorageText(),
            title = clean.title,
            place = clean.place,
            notes = clean.notes,
            createdBy = space.uid,
            createdAtMs = now,
            updatedAtMs = now,
            pendingSync = true,
        )
        dao.upsert(entity)
        tracker.track(remote.create(space, entity))
        return Result.success(entity.id)
    }

    override suspend fun update(id: String, edit: ItineraryEdit): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ItineraryException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(ItineraryException.NotFound())
        val trip = tripDao.get(existing.tripId) ?: return Result.failure(ItineraryException.TripNotFound())
        val (start, end) = tripRange(trip.startDate, trip.endDate)
            ?: return Result.failure(ItineraryException.TripNotFound())
        ItineraryValidation.validate(edit, start, end)?.let { return Result.failure(ItineraryException.Invalid(it)) }
        val clean = ItineraryValidation.normalize(edit)
        val updated = existing.copy(
            date = clean.date.toString(),
            time = clean.time?.toStorageText(),
            title = clean.title,
            place = clean.place,
            notes = clean.notes,
            updatedAtMs = clock.millis(),
        )
        return save(space, existing, updated)
    }

    override suspend fun delete(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ItineraryException.NoActiveSpace())
        dao.get(id) ?: return Result.failure(ItineraryException.NotFound())
        dao.delete(id)
        tracker.track(remote.delete(space, id))
        return Result.success(Unit)
    }

    override suspend fun deleteForTrip(space: ActiveSpace, tripId: String) {
        val ids = dao.idsForTrip(tripId)
        if (ids.isEmpty()) return
        dao.deleteAll(ids)
        tracker.track(remote.deleteAll(space, ids))
    }

    /** Persists [updated] locally and sends only the changed fields. A no-op edit performs no write at all. */
    private suspend fun save(space: ActiveSpace, existing: ItineraryItemEntity, updated: ItineraryItemEntity): Result<Unit> {
        val changes = itineraryChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        dao.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, existing.id, changes))
        return Result.success(Unit)
    }

    /** The trip's first and last day, or null if the stored dates are unreadable. */
    private fun tripRange(start: String, end: String): Pair<LocalDate, LocalDate>? = try {
        LocalDate.parse(start) to LocalDate.parse(end)
    } catch (e: java.time.format.DateTimeParseException) {
        null
    }
}
