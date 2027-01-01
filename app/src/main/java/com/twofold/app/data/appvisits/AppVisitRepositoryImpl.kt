package com.twofold.app.data.appvisits

import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.core.sync.WriteTracker
import com.twofold.app.data.local.AppVisitDao
import com.twofold.app.data.local.AppVisitEntity
import com.twofold.app.domain.model.AppVisit
import com.twofold.app.domain.model.AppVisitLogic
import com.twofold.app.domain.repository.AppVisitRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock
import java.time.LocalDate
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Offline-first app visits: logging is a local write plus a background Firestore write, same as every other
 * module. There is no edit, and no approval is needed to delete one (each phone only ever deletes its own, once it
 * is outside the retention window in [AppVisitLogic]).
 */
@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class AppVisitRepositoryImpl @Inject constructor(
    private val dao: AppVisitDao,
    private val remote: AppVisitRemote,
    private val holder: ActiveSpaceHolder,
    private val tracker: WriteTracker,
    private val clock: Clock,
) : AppVisitRepository {

    override fun observeAll(): Flow<List<AppVisit>> = holder.space.flatMapLatest { space ->
        if (space == null) flowOf(emptyList()) else dao.observeAll(space.coupleId).map { rows -> rows.map { it.toDomain() } }
    }

    override suspend fun logVisit() {
        // At a cold start the app has only just asked to restore the signed-in session, so `holder.space` can still be
        // null for a moment; wait briefly rather than silently dropping the very visit that is most worth counting.
        // Never hangs: a signed-out phone simply times out and logs nothing, as before.
        val space = holder.space.value ?: withTimeoutOrNull(SESSION_WAIT_MS) { holder.space.filterNotNull().first() } ?: return
        val entity = AppVisitEntity(
            id = UUID.randomUUID().toString(),
            coupleId = space.coupleId,
            ownerUid = space.uid,
            visitedAtMs = clock.millis(),
            pendingSync = true,
        )
        dao.upsert(entity)
        tracker.track(remote.create(space, entity))
    }

    override suspend fun purgeMineIfExpired() {
        val space = holder.space.value ?: return
        val today = LocalDate.now(clock)
        val mine = dao.getForOwner(space.coupleId, space.uid)
        val expired = mine.filter { AppVisitLogic.isExpired(it.toDomain(), today, clock.zone) }
        if (expired.isEmpty()) return
        dao.deleteAll(expired.map { it.id })
        expired.forEach { tracker.track(remote.delete(space, it.id)) }
    }

    private companion object {
        const val SESSION_WAIT_MS = 8_000L
    }
}
