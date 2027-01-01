package com.twofold.app.data.subscriptions

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.approvals.DeleteGate
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.SubscriptionDao
import com.twofold.app.data.local.SubscriptionEntity
import com.twofold.app.domain.model.Subscription
import com.twofold.app.domain.model.SubscriptionEdit
import com.twofold.app.domain.model.SubscriptionException
import com.twofold.app.domain.model.SubscriptionLogic
import com.twofold.app.domain.model.SubscriptionStatus
import com.twofold.app.domain.model.SubscriptionValidation
import com.twofold.app.domain.repository.SubscriptionRepository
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
 * Offline-first subscriptions, same contract as the other modules: every write updates Room at once with
 * `pendingSync = true` and hands the same change to Firestore (queued durably, retried); only the sync listener clears
 * `pendingSync`, once the server confirms. Edits send only changed fields; a no-op edit writes nothing.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class SubscriptionRepositoryImpl @Inject constructor(
    private val dao: SubscriptionDao,
    private val remote: SubscriptionRemote,
    private val holder: ActiveSpaceHolder,
    private val gate: DeleteGate,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : SubscriptionRepository {

    override fun observeAll(): Flow<List<Subscription>> = holder.space.flatMapLatest { space ->
        if (space == null) {
            flowOf(emptyList())
        } else {
            dao.observeAll(space.coupleId).map { rows -> rows.mapNotNull { it.toDomain() } }
        }
    }

    override suspend fun get(id: String): Subscription? = dao.get(id)?.toDomain()

    override suspend fun create(edit: SubscriptionEdit): Result<String> {
        val space = holder.space.value ?: return Result.failure(SubscriptionException.NoActiveSpace())
        SubscriptionValidation.validate(edit)?.let { return Result.failure(SubscriptionException.Invalid(it)) }
        val clean = SubscriptionValidation.normalize(edit)
        val now = clock.millis()
        val today = LocalDate.now(clock)
        val entity = SubscriptionEntity(
            id = UUID.randomUUID().toString(),
            coupleId = space.coupleId,
            name = clean.name,
            amountMinor = clean.amountMinor,
            currency = clean.currency,
            frequency = clean.frequency.key,
            customEvery = clean.customEvery,
            customUnit = clean.customUnit.key,
            // The date the person picked is the day every later billing date is counted from.
            billingAnchor = clean.nextBilling.toString(),
            nextBilling = clean.nextBilling.toString(),
            category = CustomCategory.encode(clean.category.key, clean.customCategory),
            paymentMethod = clean.paymentMethod,
            paidBy = clean.paidBy,
            notes = clean.notes,
            status = clean.status.key,
            cancelledOn = if (clean.status == SubscriptionStatus.CANCELLED) today.toString() else null,
            lastRenewedOn = null,
            createdBy = space.uid,
            createdAtMs = now,
            updatedAtMs = now,
            pendingSync = true,
        )
        dao.upsert(entity)
        tracker.track(remote.create(space, entity))
        return Result.success(entity.id)
    }

    override suspend fun update(id: String, edit: SubscriptionEdit): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(SubscriptionException.NoActiveSpace())
        SubscriptionValidation.validate(edit)?.let { return Result.failure(SubscriptionException.Invalid(it)) }
        val existing = dao.get(id) ?: return Result.failure(SubscriptionException.NotFound())
        val clean = SubscriptionValidation.normalize(edit)
        val today = LocalDate.now(clock)
        // Choosing a different date or a different frequency starts counting from the date now chosen.
        val restart = clean.nextBilling.toString() != existing.nextBilling || clean.frequency.key != existing.frequency ||
            clean.customEvery != existing.customEvery || clean.customUnit.key != existing.customUnit
        val cancelledOn = when {
            clean.status != SubscriptionStatus.CANCELLED -> null
            existing.status == SubscriptionStatus.CANCELLED.key -> existing.cancelledOn
            else -> today.toString()
        }
        val updated = existing.copy(
            name = clean.name,
            amountMinor = clean.amountMinor,
            currency = clean.currency,
            frequency = clean.frequency.key,
            customEvery = clean.customEvery,
            customUnit = clean.customUnit.key,
            billingAnchor = if (restart) clean.nextBilling.toString() else existing.billingAnchor,
            nextBilling = clean.nextBilling.toString(),
            category = CustomCategory.encode(clean.category.key, clean.customCategory),
            paymentMethod = clean.paymentMethod,
            paidBy = clean.paidBy,
            notes = clean.notes,
            status = clean.status.key,
            cancelledOn = cancelledOn,
            updatedAtMs = clock.millis(),
        )
        return save(space, existing, updated)
    }

    override suspend fun markRenewed(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(SubscriptionException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(SubscriptionException.NotFound())
        val sub = existing.toDomain() ?: return Result.failure(SubscriptionException.NotFound())
        if (sub.status != SubscriptionStatus.ACTIVE) return Result.failure(SubscriptionException.NotActive())
        val today = LocalDate.now(clock)
        return save(
            space,
            existing,
            existing.copy(
                nextBilling = SubscriptionLogic.afterRenewal(sub, today).toString(),
                lastRenewedOn = today.toString(),
                updatedAtMs = clock.millis(),
            ),
        )
    }

    override suspend fun restoreRenewal(id: String, previous: Subscription): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(SubscriptionException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(SubscriptionException.NotFound())
        return save(
            space,
            existing,
            existing.copy(
                nextBilling = previous.nextBilling.toString(),
                lastRenewedOn = previous.lastRenewedOn?.toString(),
                updatedAtMs = clock.millis(),
            ),
        )
    }

    override suspend fun delete(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(SubscriptionException.NoActiveSpace())
        val target = dao.get(id) ?: return Result.failure(SubscriptionException.NotFound())
        gate.guard(DeletableKind.SUBSCRIPTION, id, target.name, shared = true) {
            dao.delete(id)
            tracker.track(remote.delete(space, id))
        }
        return Result.success(Unit)
    }

    /** Persists [updated] locally and sends only the changed fields. A no-op edit performs no write at all. */
    private suspend fun save(space: ActiveSpace, existing: SubscriptionEntity, updated: SubscriptionEntity): Result<Unit> {
        val changes = subscriptionChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        dao.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, existing.id, changes))
        return Result.success(Unit)
    }
}
