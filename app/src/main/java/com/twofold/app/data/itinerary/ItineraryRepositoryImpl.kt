package com.twofold.app.data.itinerary

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.approvals.DeleteGate
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.ItineraryItemDao
import com.twofold.app.data.local.ItineraryItemEntity
import com.twofold.app.data.local.TripDao
import com.twofold.app.data.trips.TripCascade
import com.twofold.app.domain.model.ItineraryEdit
import com.twofold.app.domain.model.ItineraryException
import com.twofold.app.domain.model.ItineraryItem
import com.twofold.app.domain.model.ItineraryLogic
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
    private val gate: DeleteGate,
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
            endTime = clean.endTime?.toStorageText(),
            position = lastPositionOn(tripId, clean.date),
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
            endTime = clean.endTime?.toStorageText(),
            // Moved to another day: it goes last there, like a new item.
            position = if (existing.date == clean.date.toString()) existing.position else lastPositionOn(existing.tripId, clean.date),
            updatedAtMs = clock.millis(),
        )
        return save(space, existing, updated)
    }

    override suspend fun move(id: String, up: Boolean): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ItineraryException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(ItineraryException.NotFound())
        val day = dao.listForDay(existing.tripId, existing.date)
        // Nothing to do when it cannot move that way (already first or last of the items at its time).
        val moves = ItineraryLogic.move(day.mapNotNull { it.toDomain() }, id, up) ?: return Result.success(Unit)
        val byId = day.associateBy { it.id }
        val now = clock.millis()
        for ((itemId, position) in moves) {
            val before = byId[itemId] ?: continue
            save(space, before, before.copy(position = position, updatedAtMs = now)).onFailure { return Result.failure(it) }
        }
        return Result.success(Unit)
    }

    /** The position that puts an item last on [date] of the trip. */
    private suspend fun lastPositionOn(tripId: String, date: LocalDate): Int =
        ItineraryLogic.nextPosition(dao.listForDay(tripId, date.toString()).mapNotNull { it.toDomain() })

    override suspend fun delete(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ItineraryException.NoActiveSpace())
        val target = dao.get(id) ?: return Result.failure(ItineraryException.NotFound())
        gate.guard(DeletableKind.ITINERARY, id, target.title, shared = true) {
            dao.delete(id)
            tracker.track(remote.delete(space, id))
        }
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
