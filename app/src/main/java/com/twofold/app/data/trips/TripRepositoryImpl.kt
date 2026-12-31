package com.twofold.app.data.trips

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.approvals.DeleteGate
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.TripDao
import com.twofold.app.data.local.TripEntity
import com.twofold.app.domain.model.Trip
import com.twofold.app.domain.model.TripEdit
import com.twofold.app.domain.model.TripException
import com.twofold.app.domain.model.TripValidation
import com.twofold.app.domain.repository.TripRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first trips, same contract as reminders and the bucket list: every write updates Room at once with
 * `pendingSync = true` and hands the same change to Firestore (queued durably, retried); only the sync listener
 * clears `pendingSync`, once the server confirms. Edits send only changed fields; a no-op edit writes nothing.
 * Deleting a trip first lets every [TripCascade] delete the data the trip owns (itinerary, ...).
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class TripRepositoryImpl @Inject constructor(
    private val dao: TripDao,
    private val remote: TripRemote,
    private val holder: ActiveSpaceHolder,
    private val gate: DeleteGate,
    private val tracker: WriteTracker,
    private val clock: Clock,
    private val cascades: Set<@JvmSuppressWildcards TripCascade>,
) : TripRepository {

    override fun observeAll(): Flow<List<Trip>> = holder.space.flatMapLatest { space ->
        if (space == null) {
            flowOf(emptyList())
        } else {
            dao.observeAll(space.coupleId).map { rows -> rows.mapNotNull { it.toDomain() } }
        }
    }

    override fun observe(id: String): Flow<Trip?> = dao.observe(id).map { it?.toDomain() }

    override suspend fun get(id: String): Trip? = dao.get(id)?.toDomain()

    override suspend fun create(edit: TripEdit): Result<String> {
        val space = holder.space.value ?: return Result.failure(TripException.NoActiveSpace())
        TripValidation.validate(edit)?.let { return Result.failure(TripException.Invalid(it)) }
        val clean = TripValidation.normalize(edit)
        val now = clock.millis()
        val entity = TripEntity(
            id = UUID.randomUUID().toString(),
            coupleId = space.coupleId,
            name = clean.name,
            destination = clean.destination,
            startDate = clean.startDate.toString(),
            endDate = clean.endDate.toString(),
            notes = clean.notes,
            status = clean.status.key,
            createdBy = space.uid,
            createdAtMs = now,
            updatedAtMs = now,
            pendingSync = true,
        )
        dao.upsert(entity)
        tracker.track(remote.create(space, entity))
        return Result.success(entity.id)
    }

    override suspend fun update(id: String, edit: TripEdit): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(TripException.NoActiveSpace())
        TripValidation.validate(edit)?.let { return Result.failure(TripException.Invalid(it)) }
        val existing = dao.get(id) ?: return Result.failure(TripException.NotFound())
        val clean = TripValidation.normalize(edit)
        val updated = existing.copy(
            name = clean.name,
            destination = clean.destination,
            startDate = clean.startDate.toString(),
            endDate = clean.endDate.toString(),
            notes = clean.notes,
            status = clean.status.key,
            updatedAtMs = clock.millis(),
        )
        return save(space, existing, updated)
    }

    override suspend fun delete(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(TripException.NoActiveSpace())
        val target = dao.get(id) ?: return Result.failure(TripException.NotFound())
        gate.guard(DeletableKind.TRIP, id, target.name, shared = true) {
            cascades.forEach { it.deleteForTrip(space, id) }
            dao.delete(id)
            tracker.track(remote.delete(space, id))
        }
        return Result.success(Unit)
    }

    /** Persists [updated] locally and sends only the changed fields. A no-op edit performs no write at all. */
    private suspend fun save(space: ActiveSpace, existing: TripEntity, updated: TripEntity): Result<Unit> {
        val changes = tripChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        dao.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, existing.id, changes))
        return Result.success(Unit)
    }
}
