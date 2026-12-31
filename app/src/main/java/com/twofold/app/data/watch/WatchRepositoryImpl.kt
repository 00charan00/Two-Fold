package com.twofold.app.data.watch

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.approvals.DeleteGate
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.domain.model.ItemScope
import com.twofold.app.data.local.WatchItemDao
import com.twofold.app.data.local.WatchItemEntity
import com.twofold.app.data.local.isPartnersPrivate
import com.twofold.app.domain.model.WatchDraft
import com.twofold.app.domain.model.WatchEdit
import com.twofold.app.domain.model.WatchException
import com.twofold.app.domain.model.WatchItem
import com.twofold.app.domain.model.WatchStatus
import com.twofold.app.domain.model.WatchValidation
import com.twofold.app.domain.repository.WatchRepository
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
 * Offline-first watchlist, same contract as places: every write updates Room at once with `pendingSync = true` and hands
 * the same change to Firestore (queued durably, retried); only the sync listener clears `pendingSync`, once the server
 * confirms. Edits send only changed fields; a no-op edit writes nothing.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class WatchRepositoryImpl @Inject constructor(
    private val dao: WatchItemDao,
    private val remote: WatchRemote,
    private val holder: ActiveSpaceHolder,
    private val gate: DeleteGate,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : WatchRepository {

    override fun observeAll(): Flow<List<WatchItem>> = holder.space.flatMapLatest { space ->
        if (space == null) {
            flowOf(emptyList())
        } else {
            dao.observeAll(space.coupleId).map { rows -> rows.mapNotNull { it.toDomain() } }
        }
    }

    override suspend fun get(id: String): WatchItem? = dao.get(id)?.toDomain()

    override suspend fun create(draft: WatchDraft): Result<String> {
        val space = holder.space.value ?: return Result.failure(WatchException.NoActiveSpace())
        WatchValidation.validate(draft.edit)?.let { return Result.failure(WatchException.Invalid(it)) }
        val clean = WatchValidation.normalize(draft.edit)
        val now = clock.millis()
        val entity = WatchItemEntity(
            id = UUID.randomUUID().toString(),
            coupleId = space.coupleId,
            scope = draft.scope.key,
            ownerUid = space.uid,
            title = clean.title,
            type = clean.type.key,
            genre = clean.genre,
            language = clean.language,
            platform = clean.platform,
            releaseYear = clean.releaseYear,
            description = clean.description,
            notes = clean.notes,
            status = clean.status.key,
            rating = clean.rating,
            watchedOn = clean.watchedOn?.toString(),
            createdBy = space.uid,
            createdAtMs = now,
            updatedAtMs = now,
            pendingSync = true,
        )
        dao.upsert(entity)
        tracker.track(remote.create(space, entity))
        return Result.success(entity.id)
    }

    override suspend fun update(id: String, edit: WatchEdit): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(WatchException.NoActiveSpace())
        WatchValidation.validate(edit)?.let { return Result.failure(WatchException.Invalid(it)) }
        val existing = dao.get(id) ?: return Result.failure(WatchException.NotFound())
        if (isPartnersPrivate(existing.scope, existing.ownerUid, space.uid)) return Result.failure(WatchException.NotYours())
        val clean = WatchValidation.normalize(edit)
        val updated = existing.copy(
            title = clean.title,
            type = clean.type.key,
            genre = clean.genre,
            language = clean.language,
            platform = clean.platform,
            releaseYear = clean.releaseYear,
            description = clean.description,
            notes = clean.notes,
            status = clean.status.key,
            rating = clean.rating,
            watchedOn = clean.watchedOn?.toString(),
            updatedAtMs = clock.millis(),
        )
        return save(space, existing, updated)
    }

    override suspend fun changeStatus(id: String, status: WatchStatus, watchedOn: LocalDate?, rating: Int): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(WatchException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(WatchException.NotFound())
        if (isPartnersPrivate(existing.scope, existing.ownerUid, space.uid)) return Result.failure(WatchException.NotYours())
        val (keptDate, keptRating) = WatchValidation.progress(status, watchedOn, rating.coerceIn(0, WatchValidation.MAX_RATING))
        return save(
            space,
            existing,
            existing.copy(
                status = status.key,
                watchedOn = keptDate?.toString(),
                rating = keptRating,
                updatedAtMs = clock.millis(),
            ),
        )
    }

    override suspend fun delete(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(WatchException.NoActiveSpace())
        val target = dao.get(id) ?: return Result.failure(WatchException.NotFound())
        if (isPartnersPrivate(target.scope, target.ownerUid, space.uid)) return Result.failure(WatchException.NotYours())
        gate.guard(DeletableKind.WATCH, id, target.title, target.scope == ItemScope.SHARED.key) {
            dao.delete(id)
            tracker.track(remote.delete(space, id))
        }
        return Result.success(Unit)
    }

    /** Persists [updated] locally and sends only the changed fields. A no-op edit performs no write at all. */
    private suspend fun save(space: ActiveSpace, existing: WatchItemEntity, updated: WatchItemEntity): Result<Unit> {
        val changes = watchChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        dao.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, existing.id, changes))
        return Result.success(Unit)
    }
}
