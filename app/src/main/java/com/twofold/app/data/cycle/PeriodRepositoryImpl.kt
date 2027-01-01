package com.twofold.app.data.cycle

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.CycleSettingsDao
import com.twofold.app.data.local.CycleSettingsEntity
import com.twofold.app.data.local.PeriodDao
import com.twofold.app.domain.cycle.PeriodDays
import com.twofold.app.domain.cycle.PeriodValidation
import com.twofold.app.domain.model.CycleSettings
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.Gender
import com.twofold.app.domain.model.HealthException
import com.twofold.app.domain.model.HealthProblem
import com.twofold.app.domain.model.HealthValidation
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.repository.PeriodRepository
import com.twofold.app.domain.repository.SessionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first periods, same contract as the other modules: every write updates Room at once with `pendingSync = true`
 * and hands the same change to Firestore; only the sync listener clears `pendingSync`. Only a Girl can write; the server
 * rules enforce that too, so the check here is for a friendly error and to avoid a write that would be refused.
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class PeriodRepositoryImpl @Inject constructor(
    private val dao: PeriodDao,
    private val settingsDao: CycleSettingsDao,
    private val remote: CycleRemote,
    private val holder: ActiveSpaceHolder,
    private val session: SessionRepository,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : PeriodRepository {

    override fun observePeriods(): Flow<List<PeriodRecord>> = holder.space.flatMapLatest { space ->
        if (space == null) flowOf(emptyList()) else dao.observeAll().map { rows -> rows.map { it.toDomain() } }
    }

    override suspend fun save(period: PeriodRecord): Result<Unit> {
        val space = writer() ?: return notAllowedOrNoSpace()
        val clean = normalize(period)
        checkNotes(clean)?.let { return Result.failure(HealthException.Invalid(it)) }
        checkDates(clean)?.let { return Result.failure(HealthException.Invalid(it)) }
        val others = dao.getAll().filter { it.id != clean.id }.map { it.toDomain() }
        PeriodValidation.validate(clean, others)?.let { return Result.failure(HealthException.InvalidPeriod(it)) }
        return write(space, clean)
    }

    override suspend fun replaceWith(periods: List<PeriodRecord>): Result<Unit> {
        val space = writer() ?: return notAllowedOrNoSpace()
        val clean = periods.map(::normalize)
        clean.forEach { p ->
            (checkNotes(p) ?: checkDates(p))?.let { return Result.failure(HealthException.Invalid(it)) }
        }
        clean.forEach { p ->
            PeriodValidation.validate(p, clean)?.let { return Result.failure(HealthException.InvalidPeriod(it)) }
        }
        val keep = clean.mapTo(HashSet()) { it.id }
        for (stored in dao.getAll()) {
            if (stored.id in keep) continue
            if (stored.ownerUid != space.uid) return Result.failure(HealthException.NotAllowed())
            dao.delete(stored.id)
            tracker.track(remote.delete(space, CycleCollection.PERIODS, stored.id))
        }
        for (p in clean) write(space, p).onFailure { return Result.failure(it) }
        return Result.success(Unit)
    }

    override suspend fun delete(id: String): Result<Unit> {
        val space = writer() ?: return notAllowedOrNoSpace()
        val existing = dao.get(id) ?: return Result.failure(HealthException.NotFound())
        if (existing.ownerUid != space.uid) return Result.failure(HealthException.NotAllowed())
        dao.delete(id)
        tracker.track(remote.delete(space, CycleCollection.PERIODS, id))
        return Result.success(Unit)
    }

    override fun observeSettings(): Flow<CycleSettings?> = holder.space.flatMapLatest { space ->
        if (space == null) flowOf(null) else settingsDao.observeAll().map { rows -> rows.firstOrNull()?.toDomain() }
    }

    override suspend fun saveSettings(settings: CycleSettings): Result<Unit> {
        val space = writer() ?: return notAllowedOrNoSpace()
        HealthValidation.settings(settings)?.let { return Result.failure(HealthException.Invalid(it)) }
        val now = clock.millis()
        val existing = settingsDao.get(space.uid)
        // Saving the usual lengths never changes the safe-days switch; that has its own method.
        val fresh = CycleSettingsEntity(
            space.uid, space.coupleId, settings.avgCycleLength, settings.avgPeriodLength, now, pendingSync = true,
            safeDays = existing?.safeDays ?: false,
        )
        if (existing == null) {
            settingsDao.upsert(fresh)
            tracker.track(remote.create(space, CycleCollection.CYCLE_SETTINGS, space.uid, fresh.toFirestoreCreate()))
            return Result.success(Unit)
        }
        val changes = cycleSettingsChanges(existing, fresh)
        if (changes.isEmpty()) return Result.success(Unit)
        settingsDao.upsert(fresh)
        tracker.track(remote.update(space, CycleCollection.CYCLE_SETTINGS, space.uid, changes))
        return Result.success(Unit)
    }

    override suspend fun setSafeDays(enabled: Boolean): Result<Unit> {
        val space = writer() ?: return notAllowedOrNoSpace()
        val now = clock.millis()
        val existing = settingsDao.get(space.uid)
        val defaults = CycleSettings()
        val fresh = existing?.copy(safeDays = enabled, updatedAtMs = now, pendingSync = true)
            ?: CycleSettingsEntity(
                space.uid, space.coupleId, defaults.avgCycleLength, defaults.avgPeriodLength, now, pendingSync = true,
                safeDays = enabled,
            )
        if (existing == null) {
            settingsDao.upsert(fresh)
            tracker.track(remote.create(space, CycleCollection.CYCLE_SETTINGS, space.uid, fresh.toFirestoreCreate()))
            return Result.success(Unit)
        }
        val changes = cycleSettingsChanges(existing, fresh)
        if (changes.isEmpty()) return Result.success(Unit)
        settingsDao.upsert(fresh)
        tracker.track(remote.update(space, CycleCollection.CYCLE_SETTINGS, space.uid, changes))
        return Result.success(Unit)
    }

    // ---- helpers -------------------------------------------------------------------------------------------------

    /** Creates or updates one period (already validated). */
    private suspend fun write(space: ActiveSpace, period: PeriodRecord): Result<Unit> {
        val existing = dao.get(period.id)
        if (existing != null && existing.ownerUid != space.uid) return Result.failure(HealthException.NotAllowed())
        val entity = period.toEntity(space.coupleId, space.uid, clock.millis(), existing)
        if (existing == null) {
            dao.upsert(entity)
            tracker.track(remote.create(space, CycleCollection.PERIODS, entity.id, entity.toFirestoreCreate()))
            return Result.success(Unit)
        }
        val changes = periodChanges(existing, entity)
        if (changes.isEmpty()) return Result.success(Unit)
        dao.upsert(entity)
        tracker.track(remote.update(space, CycleCollection.PERIODS, entity.id, changes))
        return Result.success(Unit)
    }

    /** Trims the notes, keeps only flow that can belong to the period, and falls back to a medium headline flow. */
    private fun normalize(p: PeriodRecord): PeriodRecord {
        val flow = p.flow.takeIf { f -> HEADLINE_FLOWS.any { it.name == f } } ?: DailyFlow.MEDIUM.name
        return PeriodDays.pruned(p.copy(flow = flow, notes = p.notes.trim()))
    }

    private fun checkNotes(p: PeriodRecord): HealthProblem? =
        if (p.notes.length > HealthValidation.MAX_NOTES) HealthProblem.NotesTooLong else null

    /** A period cannot start or end on a day that has not arrived yet (the server rules cannot check this). */
    private fun checkDates(p: PeriodRecord): HealthProblem? {
        val today = LocalDate.now(clock)
        val start = HealthValidation.date(p.start)
        val end = HealthValidation.date(p.end)
        return if ((start != null && start.isAfter(today)) || (end != null && end.isAfter(today))) HealthProblem.FutureDate else null
    }

    /** The active space, but only when the signed-in person is a Girl. */
    private suspend fun writer(): ActiveSpace? {
        val space = holder.space.value ?: return null
        val state = withTimeoutOrNull(SESSION_WAIT_MS) { session.session.first { it !is SessionState.Loading } }
        val me = (state as? SessionState.Paired)?.me ?: return null
        return space.takeIf { me.gender == Gender.GIRL }
    }

    private fun notAllowedOrNoSpace(): Result<Nothing> =
        Result.failure(if (holder.space.value == null) HealthException.NoActiveSpace() else HealthException.NotAllowed())

    private companion object {
        const val SESSION_WAIT_MS = 3_000L
        val HEADLINE_FLOWS = listOf(DailyFlow.SPOTTING, DailyFlow.LIGHT, DailyFlow.MEDIUM, DailyFlow.HEAVY)
    }
}
