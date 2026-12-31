package com.twofold.app.data.cycle

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.HeightDao
import com.twofold.app.data.local.HeightEntity
import com.twofold.app.data.local.MedicationDao
import com.twofold.app.data.local.MedicationEntity
import com.twofold.app.data.local.MedicationLogDao
import com.twofold.app.data.local.MedicationLogEntity
import com.twofold.app.data.local.WeightDao
import com.twofold.app.data.local.WeightEntity
import com.twofold.app.domain.model.HealthException
import com.twofold.app.domain.model.HealthValidation
import com.twofold.app.domain.model.HeightEntry
import com.twofold.app.domain.model.Medication
import com.twofold.app.domain.model.MedicationLog
import com.twofold.app.domain.model.MedicationStatus
import com.twofold.app.domain.model.Owned
import com.twofold.app.domain.model.WeightEntry
import com.twofold.app.domain.repository.HealthRepository
import com.twofold.app.domain.repository.MedicationDraft
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first weight, height, medication and taken-log records. Each person writes their own; the other person's
 * records are visible but any attempt to change one fails here ([HealthException.NotAllowed]) and, if it got past this,
 * on the server (the rules check the owner).
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class HealthRepositoryImpl @Inject constructor(
    private val weights: WeightDao,
    private val heights: HeightDao,
    private val medications: MedicationDao,
    private val logs: MedicationLogDao,
    private val remote: CycleRemote,
    private val holder: ActiveSpaceHolder,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : HealthRepository {

    private fun today(): LocalDate = LocalDate.now(clock)
    private fun now(): Long = clock.instant().toEpochMilli()

    private fun <E, T> observe(source: () -> Flow<List<E>>, map: (E) -> Owned<T>?): Flow<List<Owned<T>>> =
        holder.space.flatMapLatest { space ->
            if (space == null) flowOf(emptyList()) else source().map { rows -> rows.mapNotNull(map) }
        }

    // ---- weights -------------------------------------------------------------------------------------------------

    override fun observeWeights(): Flow<List<Owned<WeightEntry>>> =
        observe(weights::observeAll) { Owned(it.ownerUid, it.toDomain()) }

    override suspend fun addWeight(date: LocalDate, kg: Float): Result<String> {
        val space = holder.space.value ?: return Result.failure(HealthException.NoActiveSpace())
        HealthValidation.weight(date, kg, today())?.let { return Result.failure(HealthException.Invalid(it)) }
        val t = now()
        val entity = WeightEntity(UUID.randomUUID().toString(), space.coupleId, space.uid, date.toString(), kg, t, t, pendingSync = true)
        weights.upsert(entity)
        tracker.track(remote.create(space, CycleCollection.WEIGHTS, entity.id, entity.toFirestoreCreate()))
        return Result.success(entity.id)
    }

    override suspend fun updateWeight(id: String, date: LocalDate, kg: Float): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(HealthException.NoActiveSpace())
        val existing = weights.get(id) ?: return Result.failure(HealthException.NotFound())
        if (existing.ownerUid != space.uid) return Result.failure(HealthException.NotAllowed())
        HealthValidation.weight(date, kg, today())?.let { return Result.failure(HealthException.Invalid(it)) }
        val updated = existing.copy(date = date.toString(), kg = kg, updatedAtMs = now())
        val changes = weightChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        weights.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, CycleCollection.WEIGHTS, id, changes))
        return Result.success(Unit)
    }

    override suspend fun deleteWeight(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(HealthException.NoActiveSpace())
        val existing = weights.get(id) ?: return Result.failure(HealthException.NotFound())
        if (existing.ownerUid != space.uid) return Result.failure(HealthException.NotAllowed())
        weights.delete(id)
        tracker.track(remote.delete(space, CycleCollection.WEIGHTS, id))
        return Result.success(Unit)
    }

    // ---- heights -------------------------------------------------------------------------------------------------

    override fun observeHeights(): Flow<List<Owned<HeightEntry>>> =
        observe(heights::observeAll) { Owned(it.ownerUid, it.toDomain()) }

    /** One height per person per day: adding again on the same day replaces it. */
    override suspend fun addHeight(date: LocalDate, cm: Float): Result<String> {
        val space = holder.space.value ?: return Result.failure(HealthException.NoActiveSpace())
        HealthValidation.height(date, cm, today())?.let { return Result.failure(HealthException.Invalid(it)) }
        val sameDay = heights.observeAll().first().firstOrNull { it.ownerUid == space.uid && it.date == date.toString() }
        val t = now()
        if (sameDay != null) {
            if (sameDay.cm != cm) {
                heights.upsert(sameDay.copy(cm = cm, updatedAtMs = t, pendingSync = true))
                tracker.track(remote.update(space, CycleCollection.HEIGHTS, sameDay.id, mapOf(CycleFields.CM to cm.toDouble())))
            }
            return Result.success(sameDay.id)
        }
        val entity = HeightEntity(UUID.randomUUID().toString(), space.coupleId, space.uid, date.toString(), cm, t, t, pendingSync = true)
        heights.upsert(entity)
        tracker.track(remote.create(space, CycleCollection.HEIGHTS, entity.id, entity.toFirestoreCreate()))
        return Result.success(entity.id)
    }

    override suspend fun deleteHeight(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(HealthException.NoActiveSpace())
        val existing = heights.get(id) ?: return Result.failure(HealthException.NotFound())
        if (existing.ownerUid != space.uid) return Result.failure(HealthException.NotAllowed())
        heights.delete(id)
        tracker.track(remote.delete(space, CycleCollection.HEIGHTS, id))
        return Result.success(Unit)
    }

    // ---- medications ---------------------------------------------------------------------------------------------

    override fun observeMedications(): Flow<List<Owned<Medication>>> =
        observe(medications::observeAll) { row -> row.toDomain()?.let { Owned(row.ownerUid, it) } }

    override suspend fun addMedication(draft: MedicationDraft): Result<String> {
        val space = holder.space.value ?: return Result.failure(HealthException.NoActiveSpace())
        check(draft)?.let { return Result.failure(it) }
        val t = now()
        val entity = MedicationEntity(
            id = UUID.randomUUID().toString(), coupleId = space.coupleId, ownerUid = space.uid,
            name = draft.name.trim(), dosage = draft.dosage.trim(), time = draft.time,
            startDate = draft.startDate.toString(), endDate = draft.endDate?.toString(), repeat = draft.repeat.name,
            notes = draft.notes.trim(), createdAtMs = t, updatedAtMs = t, pendingSync = true,
        )
        medications.upsert(entity)
        tracker.track(remote.create(space, CycleCollection.MEDICATIONS, entity.id, entity.toFirestoreCreate()))
        return Result.success(entity.id)
    }

    override suspend fun updateMedication(id: String, draft: MedicationDraft): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(HealthException.NoActiveSpace())
        val existing = medications.get(id) ?: return Result.failure(HealthException.NotFound())
        if (existing.ownerUid != space.uid) return Result.failure(HealthException.NotAllowed())
        check(draft)?.let { return Result.failure(it) }
        val updated = existing.copy(
            name = draft.name.trim(), dosage = draft.dosage.trim(), time = draft.time, startDate = draft.startDate.toString(),
            endDate = draft.endDate?.toString(), repeat = draft.repeat.name, notes = draft.notes.trim(), updatedAtMs = now(),
        )
        val changes = medicationChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        medications.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, CycleCollection.MEDICATIONS, id, changes))
        return Result.success(Unit)
    }

    override suspend fun deleteMedication(id: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(HealthException.NoActiveSpace())
        val existing = medications.get(id) ?: return Result.failure(HealthException.NotFound())
        if (existing.ownerUid != space.uid) return Result.failure(HealthException.NotAllowed())
        // The taken log goes first so nothing is left pointing at a medication that is gone.
        for (logId in logs.idsForMedication(id)) {
            logs.delete(logId)
            tracker.track(remote.delete(space, CycleCollection.MEDICATION_LOGS, logId))
        }
        medications.delete(id)
        tracker.track(remote.delete(space, CycleCollection.MEDICATIONS, id))
        return Result.success(Unit)
    }

    private fun check(d: MedicationDraft): HealthException? =
        HealthValidation.medication(d.name, d.dosage, d.time, d.startDate, d.endDate, d.notes)?.let { HealthException.Invalid(it) }

    // ---- the taken log -------------------------------------------------------------------------------------------

    override fun observeMedicationLogs(): Flow<List<Owned<MedicationLog>>> =
        observe(logs::observeAll) { row -> row.toDomain()?.let { Owned(row.ownerUid, it) } }

    override suspend fun setTaken(medicationId: String, date: LocalDate, status: MedicationStatus, time: String): Result<Unit> {
        val space = holder.space.value ?: return Result.failure(HealthException.NoActiveSpace())
        val medication = medications.get(medicationId) ?: return Result.failure(HealthException.NotFound())
        if (medication.ownerUid != space.uid) return Result.failure(HealthException.NotAllowed())
        val cleanTime = if (time.isEmpty() || HealthValidation.isTime(time)) time else return Result.failure(HealthException.Invalid(com.twofold.app.domain.model.HealthProblem.BadTime))
        val id = HealthValidation.logId(medicationId, date)
        val existing = logs.get(id)
        val t = now()
        if (existing == null) {
            val entity = MedicationLogEntity(id, space.coupleId, space.uid, medicationId, date.toString(), status.name, cleanTime, t, t, pendingSync = true)
            logs.upsert(entity)
            tracker.track(remote.create(space, CycleCollection.MEDICATION_LOGS, id, entity.toFirestoreCreate()))
            return Result.success(Unit)
        }
        val updated = existing.copy(status = status.name, time = cleanTime, updatedAtMs = t)
        val changes = medicationLogChanges(existing, updated)
        if (changes.isEmpty()) return Result.success(Unit)
        logs.upsert(updated.copy(pendingSync = true))
        tracker.track(remote.update(space, CycleCollection.MEDICATION_LOGS, id, changes))
        return Result.success(Unit)
    }

    override suspend fun clearTaken(medicationId: String, date: LocalDate): Result<Unit> {
        val space: ActiveSpace = holder.space.value ?: return Result.failure(HealthException.NoActiveSpace())
        val id = HealthValidation.logId(medicationId, date)
        val existing = logs.get(id) ?: return Result.success(Unit)
        if (existing.ownerUid != space.uid) return Result.failure(HealthException.NotAllowed())
        logs.delete(id)
        tracker.track(remote.delete(space, CycleCollection.MEDICATION_LOGS, id))
        return Result.success(Unit)
    }
}
