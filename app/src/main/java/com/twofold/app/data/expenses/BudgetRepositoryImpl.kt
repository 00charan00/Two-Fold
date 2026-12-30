package com.twofold.app.data.expenses

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.ExpenseDao
import com.twofold.app.data.local.TripBudgetDao
import com.twofold.app.data.local.TripBudgetEntity
import com.twofold.app.data.local.TripDao
import com.twofold.app.data.trips.TripCascade
import com.twofold.app.domain.model.BudgetEdit
import com.twofold.app.domain.model.BudgetException
import com.twofold.app.domain.model.BudgetValidation
import com.twofold.app.domain.model.TripBudget
import com.twofold.app.domain.repository.BudgetRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Clock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * A trip's currency and budget. One record per trip whose document id is the trip's id: created the first time it is
 * saved, changed field by field afterwards. Also the [TripCascade] that removes it when the trip is deleted.
 */
@Singleton
class BudgetRepositoryImpl @Inject constructor(
    private val dao: TripBudgetDao,
    private val expenseDao: ExpenseDao,
    private val tripDao: TripDao,
    private val remote: BudgetRemote,
    private val holder: ActiveSpaceHolder,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : BudgetRepository, TripCascade {

    override fun observe(tripId: String): Flow<TripBudget?> = dao.observe(tripId).map { it?.toDomain() }

    override suspend fun save(tripId: String, edit: BudgetEdit): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(BudgetException.NoActiveSpace())
        tripDao.get(tripId) ?: return Result.failure(BudgetException.TripNotFound())
        val clean = BudgetValidation.normalize(edit)
        BudgetValidation.validate(clean)?.let { return Result.failure(BudgetException.Invalid(it)) }
        val now = clock.millis()
        val existing = dao.get(tripId)
        if (existing == null) {
            val entity = TripBudgetEntity(
                tripId = tripId,
                coupleId = space.coupleId,
                currency = clean.currency,
                budgetMinor = clean.budgetMinor,
                createdBy = space.uid,
                createdAtMs = now,
                updatedAtMs = now,
                pendingSync = true,
            )
            dao.upsert(entity)
            tracker.track(remote.create(space, entity))
            return Result.success(Unit)
        }
        if (clean.currency != existing.currency && expenseDao.countForTrip(tripId) > 0) {
            return Result.failure(BudgetException.CurrencyLocked())
        }
        val updated = existing.copy(currency = clean.currency, budgetMinor = clean.budgetMinor, updatedAtMs = now)
        val changes = budgetChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        dao.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, tripId, changes))
        return Result.success(Unit)
    }

    override suspend fun deleteForTrip(space: ActiveSpace, tripId: String) {
        dao.get(tripId) ?: return
        dao.delete(tripId)
        tracker.track(remote.delete(space, tripId))
    }
}
