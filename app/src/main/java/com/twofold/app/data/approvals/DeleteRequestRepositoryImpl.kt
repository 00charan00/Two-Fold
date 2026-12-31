package com.twofold.app.data.approvals

import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.local.DeleteRequestDao
import com.twofold.app.domain.model.DeletableKind
import com.twofold.app.domain.model.DeleteRequest
import com.twofold.app.domain.repository.BucketRepository
import com.twofold.app.domain.repository.DeleteRequestRepository
import com.twofold.app.domain.repository.ExpenseRepository
import com.twofold.app.domain.repository.ItineraryRepository
import com.twofold.app.domain.repository.OfficeRepository
import com.twofold.app.domain.repository.PackingRepository
import com.twofold.app.domain.repository.PackingTemplateRepository
import com.twofold.app.domain.repository.PlaceRepository
import com.twofold.app.domain.repository.ReminderRepository
import com.twofold.app.domain.repository.SubscriptionRepository
import com.twofold.app.domain.repository.TripRepository
import com.twofold.app.domain.repository.WatchRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
@OptIn(ExperimentalCoroutinesApi::class)
class DeleteRequestRepositoryImpl @Inject constructor(
    private val dao: DeleteRequestDao,
    private val holder: ActiveSpaceHolder,
    private val approvals: DeleteApprovals,
    private val reminders: ReminderRepository,
    private val bucket: BucketRepository,
    private val places: PlaceRepository,
    private val watch: WatchRepository,
    private val trips: TripRepository,
    private val subscriptions: SubscriptionRepository,
    private val itinerary: ItineraryRepository,
    private val packing: PackingRepository,
    private val templates: PackingTemplateRepository,
    private val expenses: ExpenseRepository,
    private val office: OfficeRepository,
    private val importantDates: com.twofold.app.domain.repository.ImportantDateRepository,
    private val vault: com.twofold.app.domain.vault.VaultRepository,
) : DeleteRequestRepository {

    override fun observeAll(): Flow<List<DeleteRequest>> = holder.space.flatMapLatest { space ->
        if (space == null) flowOf(emptyList()) else dao.observeAll(space.coupleId).map { rows -> rows.mapNotNull { it.toDomain() } }
    }

    /**
     * Calls the module's normal delete. Because the partner's request is on file, the gate lets it through and removes the
     * request afterwards. A "not found" failure means the item is already gone, so only the request is tidied up.
     */
    override suspend fun approve(request: DeleteRequest): Result<Unit> {
        val id = request.itemId
        val result = when (request.kind) {
            DeletableKind.REMINDER -> reminders.delete(id)
            DeletableKind.BUCKET -> bucket.delete(id)
            DeletableKind.PLACE -> places.delete(id)
            DeletableKind.WATCH -> watch.delete(id)
            DeletableKind.TRIP -> trips.delete(id)
            DeletableKind.SUBSCRIPTION -> subscriptions.delete(id)
            DeletableKind.ITINERARY -> itinerary.delete(id)
            DeletableKind.PACKING_ITEM -> packing.delete(id)
            DeletableKind.PACKING_TEMPLATE -> templates.delete(id)
            DeletableKind.EXPENSE -> expenses.delete(id)
            DeletableKind.HOLIDAY -> office.deleteHoliday(id)
            DeletableKind.IMPORTANT_DATE -> importantDates.delete(id)
            DeletableKind.VAULT_ENTRY -> vault.delete(id).map { }
        }
        if (dao.get(request.id) != null) {
            // Not found (already deleted elsewhere) or the gate did not remove it: tidy up the request ourselves.
            approvals.remove(request)
        }
        return result.recoverCatching { if (isNotFound(it)) Unit else throw it }
    }

    override suspend fun remove(request: DeleteRequest) = approvals.remove(request)

    private fun isNotFound(error: Throwable): Boolean = error.javaClass.simpleName == "NotFound"
}
