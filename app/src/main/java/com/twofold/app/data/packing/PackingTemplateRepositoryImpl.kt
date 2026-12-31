package com.twofold.app.data.packing

import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.approvals.DeleteGate
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.PackingTemplateDao
import com.twofold.app.data.local.PackingTemplateEntity
import com.twofold.app.domain.model.PackingEntry
import com.twofold.app.domain.model.PackingTemplate
import com.twofold.app.domain.model.TemplateException
import com.twofold.app.domain.model.TemplateValidation
import com.twofold.app.domain.repository.PackingTemplateRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/** Offline-first packing templates, same contract as the other modules. */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class PackingTemplateRepositoryImpl @Inject constructor(
    private val dao: PackingTemplateDao,
    private val remote: PackingTemplateRemote,
    private val holder: ActiveSpaceHolder,
    private val gate: DeleteGate,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : PackingTemplateRepository {

    override fun observeAll(): Flow<List<PackingTemplate>> = holder.space.flatMapLatest { space ->
        if (space == null) {
            flowOf(emptyList())
        } else {
            dao.observeAll(space.coupleId).map { rows -> rows.map { it.toDomain() } }
        }
    }

    override suspend fun get(id: String): PackingTemplate? = dao.get(id)?.toDomain()

    override suspend fun create(name: String, items: List<PackingEntry>): Result<String> {
        val space = holder.space.value ?: return Result.failure(TemplateException.NoActiveSpace())
        TemplateValidation.validate(name, items)?.let { return Result.failure(TemplateException.Invalid(it)) }
        val now = clock.millis()
        val entity = PackingTemplateEntity(
            id = UUID.randomUUID().toString(),
            coupleId = space.coupleId,
            name = TemplateValidation.normalizeName(name),
            itemsText = TemplateValidation.toStorageText(items),
            createdBy = space.uid,
            createdAtMs = now,
            updatedAtMs = now,
            pendingSync = true,
        )
        dao.upsert(entity)
        tracker.track(remote.create(space, entity))
        return Result.success(entity.id)
    }

    override suspend fun update(id: String, name: String, items: List<PackingEntry>): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(TemplateException.NoActiveSpace())
        TemplateValidation.validate(name, items)?.let { return Result.failure(TemplateException.Invalid(it)) }
        val existing = dao.get(id) ?: return Result.failure(TemplateException.NotFound())
        val updated = existing.copy(
            name = TemplateValidation.normalizeName(name),
            itemsText = TemplateValidation.toStorageText(items),
            updatedAtMs = clock.millis(),
        )
        val changes = templateChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        dao.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, id, changes))
        return Result.success(Unit)
    }

    override suspend fun delete(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(TemplateException.NoActiveSpace())
        val target = dao.get(id) ?: return Result.failure(TemplateException.NotFound())
        gate.guard(DeletableKind.PACKING_TEMPLATE, id, target.name, shared = true) {
            dao.delete(id)
            tracker.track(remote.delete(space, id))
        }
        return Result.success(Unit)
    }
}
