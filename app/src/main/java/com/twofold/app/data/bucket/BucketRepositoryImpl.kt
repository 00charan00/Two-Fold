package com.twofold.app.data.bucket

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.approvals.DeleteGate
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.data.local.BucketItemDao
import com.twofold.app.data.local.BucketItemEntity
import com.twofold.app.data.local.isPartnersPrivate
import com.twofold.app.domain.model.BucketDraft
import com.twofold.app.domain.model.BucketEdit
import com.twofold.app.domain.model.BucketException
import com.twofold.app.domain.model.BucketItem
import com.twofold.app.domain.model.BucketValidation
import com.twofold.app.domain.repository.BucketRepository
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
 * Offline-first bucket list, same contract as reminders: every write updates Room at once with
 * `pendingSync = true` and hands the same change to Firestore (queued durably, retried); only the sync listener
 * clears `pendingSync`, once the server confirms. Edits send only changed fields; a no-op edit writes nothing.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class BucketRepositoryImpl @Inject constructor(
    private val dao: BucketItemDao,
    private val remote: BucketRemote,
    private val holder: ActiveSpaceHolder,
    private val gate: DeleteGate,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : BucketRepository {

    override fun observeAll(): Flow<List<BucketItem>> = holder.space.flatMapLatest { space ->
        if (space == null) flowOf(emptyList()) else dao.observeAll(space.coupleId).map { rows -> rows.map { it.toDomain() } }
    }

    override suspend fun get(id: String): BucketItem? = dao.get(id)?.toDomain()

    override suspend fun create(draft: BucketDraft): Result<String> {
        val space = holder.space.value ?: return Result.failure(BucketException.NoActiveSpace())
        BucketValidation.validate(draft.edit)?.let { return Result.failure(BucketException.Invalid(it)) }
        val edit = BucketValidation.normalize(draft.edit)
        val now = clock.millis()
        val entity = BucketItemEntity(
            id = UUID.randomUUID().toString(),
            coupleId = space.coupleId,
            scope = draft.scope.key,
            ownerUid = space.uid,
            kind = edit.kind.key,
            title = edit.title,
            description = edit.description,
            notes = edit.notes,
            category = edit.category.storageKey,
            priority = edit.priority.key,
            targetDate = edit.targetDate?.toString(),
            completed = false,
            completedAtMs = null,
            createdBy = space.uid,
            createdAtMs = now,
            updatedAtMs = now,
            pendingSync = true,
        )
        dao.upsert(entity)
        tracker.track(remote.create(space, entity))
        return Result.success(entity.id)
    }

    override suspend fun update(id: String, edit: BucketEdit): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(BucketException.NoActiveSpace())
        BucketValidation.validate(edit)?.let { return Result.failure(BucketException.Invalid(it)) }
        val existing = dao.get(id) ?: return Result.failure(BucketException.NotFound())
        if (isPartnersPrivate(existing.scope, existing.ownerUid, space.uid)) return Result.failure(BucketException.NotYours())
        val clean = BucketValidation.normalize(edit)
        val updated = existing.copy(
            kind = clean.kind.key,
            title = clean.title,
            description = clean.description,
            notes = clean.notes,
            category = clean.category.storageKey,
            priority = clean.priority.key,
            targetDate = clean.targetDate?.toString(),
            updatedAtMs = clock.millis(),
        )
        return save(space, existing, updated)
    }

    override suspend fun setCompleted(id: String, completed: Boolean): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(BucketException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(BucketException.NotFound())
        if (isPartnersPrivate(existing.scope, existing.ownerUid, space.uid)) return Result.failure(BucketException.NotYours())
        val now = clock.millis()
        return save(
            space,
            existing,
            existing.copy(completed = completed, completedAtMs = if (completed) now else null, updatedAtMs = now),
        )
    }

    override suspend fun delete(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(BucketException.NoActiveSpace())
        val target = dao.get(id) ?: return Result.failure(BucketException.NotFound())
        if (isPartnersPrivate(target.scope, target.ownerUid, space.uid)) return Result.failure(BucketException.NotYours())
        gate.guard(DeletableKind.BUCKET, id, target.title, target.scope == ItemScope.SHARED.key) {
            dao.delete(id)
            tracker.track(remote.delete(space, id))
        }
        return Result.success(Unit)
    }

    /** Persists [updated] locally and sends only the changed fields. A no-op edit performs no write at all. */
    private suspend fun save(space: ActiveSpace, existing: BucketItemEntity, updated: BucketItemEntity): Result<Unit> {
        val changes = bucketChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        dao.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, existing.id, changes))
        return Result.success(Unit)
    }
}
