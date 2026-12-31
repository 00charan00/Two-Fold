package com.twofold.app.data.importantdates

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.approvals.DeleteGate
import com.twofold.app.data.local.ImportantDateDao
import com.twofold.app.data.local.ImportantDateEntity
import com.twofold.app.domain.model.AboutYouSharing
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.domain.model.birthdayDateId
import com.twofold.app.domain.model.ImportantDate
import com.twofold.app.domain.model.ImportantDateEdit
import com.twofold.app.domain.model.ImportantDateException
import com.twofold.app.domain.model.ImportantDateKind
import com.twofold.app.domain.model.ImportantDates
import com.twofold.app.domain.repository.ImportantDateRepository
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
 * Offline-first important dates, same contract as the other modules: every write updates Room at once with
 * `pendingSync = true` and hands the same change to Firestore; only the sync listener clears `pendingSync`.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class ImportantDateRepositoryImpl @Inject constructor(
    private val dao: ImportantDateDao,
    private val remote: ImportantDateRemote,
    private val holder: ActiveSpaceHolder,
    private val gate: DeleteGate,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : ImportantDateRepository {

    override fun observeAll(): Flow<List<ImportantDate>> = holder.space.flatMapLatest { space ->
        if (space == null) {
            flowOf(emptyList())
        } else {
            dao.observeAll(space.coupleId).map { rows -> rows.mapNotNull { it.toDomain() } }
        }
    }

    override suspend fun get(id: String): ImportantDate? = dao.get(id)?.toDomain()

    override suspend fun create(edit: ImportantDateEdit): Result<String> {
        val space = holder.space.value ?: return Result.failure(ImportantDateException.NoActiveSpace())
        if (edit.kind == ImportantDateKind.TOGETHER) return setTogetherSince(edit.date).map { ImportantDates.TOGETHER_ID }
        ImportantDates.validate(edit, today())?.let { return Result.failure(ImportantDateException.Invalid(it)) }
        val clean = ImportantDates.normalize(edit)
        val now = clock.millis()
        val entity = ImportantDateEntity(
            id = UUID.randomUUID().toString(),
            coupleId = space.coupleId,
            kind = clean.kind.key,
            title = clean.title,
            date = clean.date.toString(),
            yearly = clean.yearly,
            createdBy = space.uid,
            createdAtMs = now,
            updatedAtMs = now,
            pendingSync = true,
        )
        dao.upsert(entity)
        tracker.track(remote.create(space, entity))
        return Result.success(entity.id)
    }

    override suspend fun update(id: String, edit: ImportantDateEdit): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ImportantDateException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(ImportantDateException.NotFound())
        // The kind is fixed once created.
        val fixed = edit.copy(kind = ImportantDateKind.fromKey(existing.kind) ?: edit.kind)
        ImportantDates.validate(fixed, today())?.let { return Result.failure(ImportantDateException.Invalid(it)) }
        val clean = ImportantDates.normalize(fixed)
        return save(space, existing, existing.copy(title = clean.title, date = clean.date.toString(), yearly = clean.yearly, updatedAtMs = clock.millis()))
    }

    override suspend fun setTogetherSince(date: LocalDate): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ImportantDateException.NoActiveSpace())
        val edit = ImportantDateEdit(ImportantDateKind.TOGETHER, TOGETHER_TITLE, date, yearly = false)
        ImportantDates.validate(edit, today())?.let { return Result.failure(ImportantDateException.Invalid(it)) }
        val existing = dao.get(ImportantDates.TOGETHER_ID)
        if (existing != null) return save(space, existing, existing.copy(date = date.toString(), updatedAtMs = clock.millis()))
        val now = clock.millis()
        val entity = ImportantDateEntity(
            id = ImportantDates.TOGETHER_ID,
            coupleId = space.coupleId,
            kind = ImportantDateKind.TOGETHER.key,
            title = TOGETHER_TITLE,
            date = date.toString(),
            yearly = false,
            createdBy = space.uid,
            createdAtMs = now,
            updatedAtMs = now,
            pendingSync = true,
        )
        dao.upsert(entity)
        tracker.track(remote.create(space, entity))
        return Result.success(Unit)
    }

    override suspend fun setBirthday(name: String, date: LocalDate): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ImportantDateException.NoActiveSpace())
        val title = AboutYouSharing.birthdayTitle(name)
        val edit = ImportantDateEdit(ImportantDateKind.BIRTHDAY, title, date, yearly = true)
        ImportantDates.validate(edit, today())?.let { return Result.failure(ImportantDateException.Invalid(it)) }
        val id = birthdayDateId(space.uid)
        val existing = dao.get(id)
        if (existing != null) return save(space, existing, existing.copy(title = title, date = date.toString(), updatedAtMs = clock.millis()))
        val now = clock.millis()
        val entity = ImportantDateEntity(
            id = id,
            coupleId = space.coupleId,
            kind = ImportantDateKind.BIRTHDAY.key,
            title = title,
            date = date.toString(),
            yearly = true,
            createdBy = space.uid,
            createdAtMs = now,
            updatedAtMs = now,
            pendingSync = true,
        )
        dao.upsert(entity)
        tracker.track(remote.create(space, entity))
        return Result.success(Unit)
    }

    override suspend fun delete(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ImportantDateException.NoActiveSpace())
        val target = dao.get(id) ?: return Result.failure(ImportantDateException.NotFound())
        gate.guard(DeletableKind.IMPORTANT_DATE, id, target.title, shared = true) {
            dao.delete(id)
            tracker.track(remote.delete(space, id))
        }
        return Result.success(Unit)
    }

    private fun today(): LocalDate = LocalDate.now(clock)

    /** Persists [updated] locally and sends only the changed fields. A no-op edit performs no write at all. */
    private suspend fun save(space: ActiveSpace, existing: ImportantDateEntity, updated: ImportantDateEntity): Result<Unit> {
        val changes = importantDateChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        dao.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, existing.id, changes))
        return Result.success(Unit)
    }

    private companion object {
        /** The stored title of the "Together since" record (the screens show their own translated label). */
        const val TOGETHER_TITLE = "Together since"
    }
}
