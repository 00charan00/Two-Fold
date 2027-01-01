package com.twofold.app.data.packing

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.approvals.DeleteGate
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.PackingItemDao
import com.twofold.app.data.local.PackingItemEntity
import com.twofold.app.data.local.TripDao
import com.twofold.app.data.trips.TripCascade
import com.twofold.app.domain.model.PackingCategory
import com.twofold.app.domain.text.CustomCategory
import com.twofold.app.domain.model.PackingEntry
import com.twofold.app.domain.model.PackingException
import com.twofold.app.domain.model.PackingItem
import com.twofold.app.domain.model.PackingLogic
import com.twofold.app.domain.model.PackingValidation
import com.twofold.app.domain.repository.PackingRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first packing lists, same contract as the other modules: every write updates Room at once with
 * `pendingSync = true` and hands the same change to Firestore (queued durably, retried); only the sync listener
 * clears `pendingSync`, once the server confirms. Edits send only changed fields (so ticking an item and renaming it
 * on two phones merge). Also the [TripCascade] that removes a trip's items when the trip is deleted.
 */
@Singleton
class PackingRepositoryImpl @Inject constructor(
    private val dao: PackingItemDao,
    private val tripDao: TripDao,
    private val remote: PackingRemote,
    private val holder: ActiveSpaceHolder,
    private val gate: DeleteGate,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : PackingRepository, TripCascade {

    override fun observeForTrip(tripId: String): Flow<List<PackingItem>> =
        dao.observeForTrip(tripId).map { rows -> rows.map { it.toDomain() } }

    override suspend fun add(tripId: String, name: String, category: PackingCategory, customCategory: String?): Result<String> {
        val space = holder.space.value ?: return Result.failure(PackingException.NoActiveSpace())
        tripDao.get(tripId) ?: return Result.failure(PackingException.TripNotFound())
        PackingValidation.validateName(name)?.let { return Result.failure(PackingException.Invalid(it)) }
        val entity = newEntity(space, tripId, PackingValidation.clean(name), category, clock.millis(), customCategory)
        dao.upsert(entity)
        tracker.track(remote.create(space, entity))
        return Result.success(entity.id)
    }

    override suspend fun addMany(tripId: String, entries: List<PackingEntry>): Result<Int> {
        val space = holder.space.value ?: return Result.failure(PackingException.NoActiveSpace())
        tripDao.get(tripId) ?: return Result.failure(PackingException.TripNotFound())
        val toAdd = PackingLogic.entriesToAdd(dao.listForTrip(tripId).map { it.name }, entries)
        toAdd.forEach { entry ->
            PackingValidation.validateName(entry.name)?.let { return Result.failure(PackingException.Invalid(it)) }
        }
        if (toAdd.isEmpty()) return Result.success(0)
        // One millisecond apart so the list keeps the order the names were given in.
        val now = clock.millis()
        val entities = toAdd.mapIndexed { index, entry -> newEntity(space, tripId, entry.name, entry.category, now + index) }
        dao.upsertAll(entities)
        tracker.track(remote.createAll(space, entities))
        return Result.success(entities.size)
    }

    override suspend fun setPacked(id: String, packed: Boolean): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(PackingException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(PackingException.NotFound())
        return save(space, existing, existing.copy(packed = packed, updatedAtMs = clock.millis()))
    }

    override suspend fun update(id: String, name: String, category: PackingCategory, customCategory: String?): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(PackingException.NoActiveSpace())
        PackingValidation.validateName(name)?.let { return Result.failure(PackingException.Invalid(it)) }
        val existing = dao.get(id) ?: return Result.failure(PackingException.NotFound())
        return save(
            space,
            existing,
            existing.copy(
                name = PackingValidation.clean(name),
                category = CustomCategory.encode(category.key, customCategory.takeIf { category == PackingCategory.OTHER }),
                updatedAtMs = clock.millis(),
            ),
        )
    }

    override suspend fun uncheckAll(tripId: String): Result<Int> {
        val space = holder.space.value ?: return Result.failure(PackingException.NoActiveSpace())
        tripDao.get(tripId) ?: return Result.failure(PackingException.TripNotFound())
        val packed = dao.listForTrip(tripId).filter { it.packed }
        if (packed.isEmpty()) return Result.success(0)
        val now = clock.millis()
        dao.upsertAll(packed.map { it.copy(packed = false, updatedAtMs = now, pendingSync = true) })
        tracker.track(remote.updateAll(space, packed.associate { it.id to mapOf<String, Any?>(PackingFields.PACKED to false) }))
        return Result.success(packed.size)
    }

    override suspend fun delete(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(PackingException.NoActiveSpace())
        val target = dao.get(id) ?: return Result.failure(PackingException.NotFound())
        gate.guard(DeletableKind.PACKING_ITEM, id, target.name, shared = true) {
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

    private fun newEntity(
        space: ActiveSpace,
        tripId: String,
        name: String,
        category: PackingCategory,
        createdAtMs: Long,
        customCategory: String? = null,
    ) = PackingItemEntity(
        id = UUID.randomUUID().toString(),
        coupleId = space.coupleId,
        tripId = tripId,
        name = name,
        packed = false,
        category = CustomCategory.encode(category.key, customCategory.takeIf { category == PackingCategory.OTHER }),
        createdBy = space.uid,
        createdAtMs = createdAtMs,
        updatedAtMs = createdAtMs,
        pendingSync = true,
    )

    /** Persists [updated] locally and sends only the changed fields. A no-op edit performs no write at all. */
    private suspend fun save(space: ActiveSpace, existing: PackingItemEntity, updated: PackingItemEntity): Result<Unit> {
        val changes = packingChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        dao.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, existing.id, changes))
        return Result.success(Unit)
    }
}
