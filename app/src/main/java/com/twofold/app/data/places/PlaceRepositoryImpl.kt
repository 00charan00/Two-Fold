package com.twofold.app.data.places

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.approvals.DeleteGate
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.data.local.PlaceDao
import com.twofold.app.data.local.PlaceEntity
import com.twofold.app.data.local.isPartnersPrivate
import com.twofold.app.domain.model.Place
import com.twofold.app.domain.model.PlaceDraft
import com.twofold.app.domain.model.PlaceEdit
import com.twofold.app.domain.model.PlaceException
import com.twofold.app.domain.model.PlaceStatus
import com.twofold.app.domain.model.PlaceValidation
import com.twofold.app.domain.repository.PlaceRepository
import com.twofold.app.domain.text.CustomCategory
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first places, same contract as trips: every write updates Room at once with `pendingSync = true` and hands
 * the same change to Firestore (queued durably, retried); only the sync listener clears `pendingSync`, once the
 * server confirms. Edits send only changed fields; a no-op edit writes nothing.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class PlaceRepositoryImpl @Inject constructor(
    private val dao: PlaceDao,
    private val remote: PlaceRemote,
    private val holder: ActiveSpaceHolder,
    private val gate: DeleteGate,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : PlaceRepository {

    override fun observeAll(): Flow<List<Place>> = holder.space.flatMapLatest { space ->
        if (space == null) {
            flowOf(emptyList())
        } else {
            dao.observeAll(space.coupleId).map { rows -> rows.mapNotNull { it.toDomain() } }
        }
    }

    override suspend fun get(id: String): Place? = dao.get(id)?.toDomain()

    override suspend fun create(draft: PlaceDraft): Result<String> {
        val space = holder.space.value ?: return Result.failure(PlaceException.NoActiveSpace())
        PlaceValidation.validate(draft.edit)?.let { return Result.failure(PlaceException.Invalid(it)) }
        val clean = PlaceValidation.normalize(draft.edit)
        val now = clock.millis()
        val entity = PlaceEntity(
            id = UUID.randomUUID().toString(),
            coupleId = space.coupleId,
            scope = draft.scope.key,
            ownerUid = space.uid,
            name = clean.name,
            category = CustomCategory.encode(clean.category.key, clean.customCategory),
            area = clean.area,
            address = clean.address,
            mapLink = clean.mapLink,
            notes = clean.notes,
            status = clean.status.key,
            plannedOn = clean.plannedOn?.toString(),
            visitedOn = clean.visitedOn?.toString(),
            rating = clean.rating,
            favourite = clean.favourite,
            createdBy = space.uid,
            createdAtMs = now,
            updatedAtMs = now,
            pendingSync = true,
        )
        dao.upsert(entity)
        tracker.track(remote.create(space, entity))
        return Result.success(entity.id)
    }

    override suspend fun update(id: String, edit: PlaceEdit): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(PlaceException.NoActiveSpace())
        PlaceValidation.validate(edit)?.let { return Result.failure(PlaceException.Invalid(it)) }
        val existing = dao.get(id) ?: return Result.failure(PlaceException.NotFound())
        if (isPartnersPrivate(existing.scope, existing.ownerUid, space.uid)) return Result.failure(PlaceException.NotYours())
        val clean = PlaceValidation.normalize(edit)
        val updated = existing.copy(
            name = clean.name,
            category = CustomCategory.encode(clean.category.key, clean.customCategory),
            area = clean.area,
            address = clean.address,
            mapLink = clean.mapLink,
            notes = clean.notes,
            status = clean.status.key,
            plannedOn = clean.plannedOn?.toString(),
            visitedOn = clean.visitedOn?.toString(),
            rating = clean.rating,
            favourite = clean.favourite,
            updatedAtMs = clock.millis(),
        )
        return save(space, existing, updated)
    }

    override suspend fun setFavourite(id: String, favourite: Boolean): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(PlaceException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(PlaceException.NotFound())
        if (isPartnersPrivate(existing.scope, existing.ownerUid, space.uid)) return Result.failure(PlaceException.NotYours())
        return save(space, existing, existing.copy(favourite = favourite, updatedAtMs = clock.millis()))
    }

    override suspend fun markVisited(id: String, date: LocalDate): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(PlaceException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(PlaceException.NotFound())
        if (isPartnersPrivate(existing.scope, existing.ownerUid, space.uid)) return Result.failure(PlaceException.NotYours())
        return save(
            space,
            existing,
            existing.copy(
                status = PlaceStatus.VISITED.key,
                plannedOn = null,
                visitedOn = date.toString(),
                updatedAtMs = clock.millis(),
            ),
        )
    }

    override suspend fun markWanted(id: String, plannedOn: LocalDate?): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(PlaceException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(PlaceException.NotFound())
        if (isPartnersPrivate(existing.scope, existing.ownerUid, space.uid)) return Result.failure(PlaceException.NotYours())
        return save(
            space,
            existing,
            existing.copy(
                status = PlaceStatus.WANT.key,
                plannedOn = plannedOn?.toString(),
                visitedOn = null,
                rating = 0,
                updatedAtMs = clock.millis(),
            ),
        )
    }

    override suspend fun delete(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(PlaceException.NoActiveSpace())
        val target = dao.get(id) ?: return Result.failure(PlaceException.NotFound())
        if (isPartnersPrivate(target.scope, target.ownerUid, space.uid)) return Result.failure(PlaceException.NotYours())
        gate.guard(DeletableKind.PLACE, id, target.name, target.scope == ItemScope.SHARED.key) {
            dao.delete(id)
            tracker.track(remote.delete(space, id))
        }
        return Result.success(Unit)
    }

    /** Persists [updated] locally and sends only the changed fields. A no-op edit performs no write at all. */
    private suspend fun save(space: ActiveSpace, existing: PlaceEntity, updated: PlaceEntity): Result<Unit> {
        val changes = placeChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        dao.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, existing.id, changes))
        return Result.success(Unit)
    }
}
