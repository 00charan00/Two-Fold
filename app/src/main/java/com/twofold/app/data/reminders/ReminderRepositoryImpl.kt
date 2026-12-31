package com.twofold.app.data.reminders

import com.twofold.app.core.di.ApplicationScope
import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.approvals.DeleteGate
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.domain.model.ReminderScope
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.data.local.ReminderDao
import com.twofold.app.data.local.ReminderEntity
import com.twofold.app.data.local.isPartnersPrivate
import com.twofold.app.domain.RecurrenceCalculator
import com.twofold.app.domain.model.Recurrence
import com.twofold.app.domain.model.RecurrenceUnit
import com.twofold.app.domain.model.Reminder
import com.twofold.app.domain.model.ReminderDraft
import com.twofold.app.domain.model.ReminderEdit
import com.twofold.app.domain.model.ReminderException
import com.twofold.app.domain.model.ReminderValidation
import com.twofold.app.domain.repository.ReminderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.Instant
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first reminders.
 *
 * Every write (1) updates Room immediately with `pendingSync = true`, so the UI reflects it at once and it
 * works offline, and (2) hands the same change to Firestore, which queues it durably and retries. The
 * `pendingSync` flag is cleared by [FirestoreReminderSync] when the server confirms the document, never here.
 *
 * Conflicts: edits send only changed fields, so two partners changing different fields both win; the same
 * field is last-write-wins on the server; delete beats edit. If the server rejects a write, Firestore rolls
 * the local view back, the sync listener restores the server state in Room, and the failure is surfaced
 * through [SyncReporter].
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class ReminderRepositoryImpl @Inject constructor(
    private val dao: ReminderDao,
    private val remote: ReminderRemote,
    private val holder: ActiveSpaceHolder,
    private val gate: DeleteGate,
    private val status: SyncReporter,
    private val clock: Clock,
    @ApplicationScope private val appScope: CoroutineScope,
) : ReminderRepository {

    override fun observeAll(): Flow<List<Reminder>> = holder.space.flatMapLatest { space ->
        if (space == null) flowOf(emptyList()) else dao.observeAll(space.coupleId).map { rows -> rows.map { it.toDomain() } }
    }

    override fun observe(id: String): Flow<Reminder?> = dao.observe(id).map { it?.toDomain() }

    override suspend fun get(id: String): Reminder? = dao.get(id)?.toDomain()

    override suspend fun create(draft: ReminderDraft): Result<String> {
        val space = holder.space.value ?: return Result.failure(ReminderException.NoActiveSpace())
        ReminderValidation.validate(draft.edit)?.let { return Result.failure(ReminderException.Invalid(it)) }
        val edit = ReminderValidation.normalize(draft.edit)
        val now = clock.millis()
        val entity = ReminderEntity(
            id = UUID.randomUUID().toString(),
            coupleId = space.coupleId,
            scope = draft.scope.key,
            ownerUid = space.uid,
            title = edit.title,
            description = edit.description,
            dueAtMs = edit.dueAt.toEpochMilli(),
            anchorAtMs = edit.dueAt.toEpochMilli(),
            recurrenceUnit = edit.recurrence.unit.name,
            recurrenceInterval = edit.recurrence.interval,
            remindBeforeMinutes = edit.remindBeforeMinutes,
            completed = false,
            completedAtMs = null,
            createdBy = space.uid,
            createdAtMs = now,
            updatedAtMs = now,
            pendingSync = true,
        )
        dao.upsert(entity)
        track(remote.create(space, entity))
        return Result.success(entity.id)
    }

    override suspend fun update(id: String, edit: ReminderEdit): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ReminderException.NoActiveSpace())
        ReminderValidation.validate(edit)?.let { return Result.failure(ReminderException.Invalid(it)) }
        val existing = dao.get(id) ?: return Result.failure(ReminderException.NotFound())
        if (isPartnersPrivate(existing.scope, existing.ownerUid, space.uid)) return Result.failure(ReminderException.NotYours())
        val clean = ReminderValidation.normalize(edit)
        val dueChanged = clean.dueAt.toEpochMilli() != existing.dueAtMs
        val updated = existing.copy(
            title = clean.title,
            description = clean.description,
            dueAtMs = clean.dueAt.toEpochMilli(),
            // Moving the due date of a recurring reminder re-bases the series on the new date.
            anchorAtMs = if (dueChanged) clean.dueAt.toEpochMilli() else existing.anchorAtMs,
            recurrenceUnit = clean.recurrence.unit.name,
            recurrenceInterval = clean.recurrence.interval,
            remindBeforeMinutes = clean.remindBeforeMinutes,
            updatedAtMs = clock.millis(),
        )
        return save(space, existing, updated)
    }

    override suspend fun setCompleted(id: String, completed: Boolean): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ReminderException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(ReminderException.NotFound())
        if (isPartnersPrivate(existing.scope, existing.ownerUid, space.uid)) return Result.failure(ReminderException.NotYours())
        val now = clock.millis()
        val nextOccurrence = if (completed && !existing.completed) nextOccurrenceOf(existing) else null
        val updated = if (nextOccurrence != null) {
            // Completing one occurrence of a repeating reminder rolls it forward to the next future one; it
            // stays open (only a non-repeating reminder, or a series that cannot continue, becomes completed).
            existing.copy(dueAtMs = nextOccurrence.toEpochMilli(), updatedAtMs = now)
        } else {
            existing.copy(
                completed = completed,
                completedAtMs = if (completed) now else null,
                updatedAtMs = now,
            )
        }
        return save(space, existing, updated)
    }

    override suspend fun restoreDueDate(id: String, dueAt: Instant): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ReminderException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(ReminderException.NotFound())
        if (isPartnersPrivate(existing.scope, existing.ownerUid, space.uid)) return Result.failure(ReminderException.NotYours())
        return save(space, existing, existing.copy(dueAtMs = dueAt.toEpochMilli(), updatedAtMs = clock.millis()))
    }

    override suspend fun finishSeries(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ReminderException.NoActiveSpace())
        val existing = dao.get(id) ?: return Result.failure(ReminderException.NotFound())
        if (isPartnersPrivate(existing.scope, existing.ownerUid, space.uid)) return Result.failure(ReminderException.NotYours())
        val now = clock.millis()
        return save(
            space,
            existing,
            existing.copy(
                recurrenceUnit = RecurrenceUnit.NONE.name,
                recurrenceInterval = 1,
                completed = true,
                completedAtMs = now,
                updatedAtMs = now,
            ),
        )
    }

    private fun nextOccurrenceOf(entity: ReminderEntity): Instant? {
        val unit = RecurrenceUnit.entries.firstOrNull { it.name == entity.recurrenceUnit } ?: return null
        // Skip occurrences that were already missed: the next one must be after both now and the current due date.
        val after = maxOf(clock.instant(), Instant.ofEpochMilli(entity.dueAtMs))
        return RecurrenceCalculator.nextAfter(
            anchor = Instant.ofEpochMilli(entity.anchorAtMs),
            recurrence = Recurrence(unit, entity.recurrenceInterval),
            after = after,
            zone = clock.zone,
        )
    }

    override suspend fun delete(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(ReminderException.NoActiveSpace())
        val target = dao.get(id) ?: return Result.failure(ReminderException.NotFound())
        if (isPartnersPrivate(target.scope, target.ownerUid, space.uid)) return Result.failure(ReminderException.NotYours())
        gate.guard(DeletableKind.REMINDER, id, target.title, target.scope == ReminderScope.SHARED.key) {
            dao.delete(id)
            track(remote.delete(space, id))
        }
        return Result.success(Unit)
    }

    /** Persists [updated] locally and sends only the changed fields. A no-op edit performs no write at all. */
    private suspend fun save(space: ActiveSpace, existing: ReminderEntity, updated: ReminderEntity): Result<Unit> {
        val changes = reminderChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        dao.upsert(updated.copy(pendingSync = true))
        track(remote.update(space, existing.id, changes))
        return Result.success(Unit)
    }

    /** Watches a handed-over write; a permanent rejection is reported (offline never fails, it just waits). */
    private fun track(write: RemoteWrite) {
        appScope.launch {
            try {
                write.await()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status.reportWriteFailure(e)
            }
        }
    }
}
