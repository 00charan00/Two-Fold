package com.twofold.app.data.expenses

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.approvals.DeleteGate
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.ExpenseDao
import com.twofold.app.data.local.ExpenseEntity
import com.twofold.app.data.local.TripDao
import com.twofold.app.data.trips.TripCascade
import com.twofold.app.domain.model.Expense
import com.twofold.app.domain.model.ExpenseEdit
import com.twofold.app.domain.model.ExpenseException
import com.twofold.app.domain.model.ExpenseValidation
import com.twofold.app.domain.repository.ExpenseRepository
import com.twofold.app.domain.text.CustomCategory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first expenses, same contract as the other modules: every write updates Room at once with
 * `pendingSync = true` and hands the same change to Firestore (queued durably, retried); only the sync listener
 * clears `pendingSync`, once the server confirms. Edits send only changed fields; a no-op edit writes nothing.
 * Also the [TripCascade] that removes a trip's expenses when the trip is deleted.
 */
@Singleton
class ExpenseRepositoryImpl @Inject constructor(
    private val dao: ExpenseDao,
    private val tripDao: TripDao,
    private val remote: ExpenseRemote,
    private val holder: ActiveSpaceHolder,
    private val gate: DeleteGate,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : ExpenseRepository, TripCascade {

    override fun observeForTrip(tripId: String): Flow<List<Expense>> =
        dao.observeForTrip(tripId).map { rows -> rows.mapNotNull { it.toDomain() } }

    override suspend fun get(id: String): Expense? = dao.get(id)?.toDomain()

    override suspend fun add(tripId: String, edit: ExpenseEdit): Result<String> {
        val space = holder.space.value ?: return Result.failure(ExpenseException.NoActiveSpace())
        tripDao.get(tripId) ?: return Result.failure(ExpenseException.TripNotFound())
        ExpenseValidation.validate(edit)?.let { return Result.failure(ExpenseException.Invalid(it)) }
        val clean = ExpenseValidation.normalize(edit)
        val now = clock.millis()
        val entity = ExpenseEntity(
            id = UUID.randomUUID().toString(),
            coupleId = space.coupleId,
            tripId = tripId,
            title = clean.title,
            amountMinor = clean.amountMinor,
            paidBy = clean.paidBy,
            split = clean.split.key,
            category = CustomCategory.encode(clean.category.key, clean.customCategory),
            date = clean.date.toString(),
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

    override suspend fun update(id: String, edit: ExpenseEdit): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ExpenseException.NoActiveSpace())
        ExpenseValidation.validate(edit)?.let { return Result.failure(ExpenseException.Invalid(it)) }
        val existing = dao.get(id) ?: return Result.failure(ExpenseException.NotFound())
        val clean = ExpenseValidation.normalize(edit)
        val updated = existing.copy(
            title = clean.title,
            amountMinor = clean.amountMinor,
            paidBy = clean.paidBy,
            split = clean.split.key,
            category = CustomCategory.encode(clean.category.key, clean.customCategory),
            date = clean.date.toString(),
            notes = clean.notes,
            updatedAtMs = clock.millis(),
        )
        return save(space, existing, updated)
    }

    override suspend fun delete(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ExpenseException.NoActiveSpace())
        val target = dao.get(id) ?: return Result.failure(ExpenseException.NotFound())
        gate.guard(DeletableKind.EXPENSE, id, target.title, shared = true) {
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
    private suspend fun save(space: ActiveSpace, existing: ExpenseEntity, updated: ExpenseEntity): Result<Unit> {
        val changes = expenseChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        dao.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, existing.id, changes))
        return Result.success(Unit)
    }
}
