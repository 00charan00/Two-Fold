package com.twofold.app.data.cycle

import com.twofold.app.core.sync.ActiveSpace
import com.twofold.app.core.sync.RemoteWrite
import com.twofold.app.core.sync.SyncReporter
import com.twofold.app.data.local.CycleSettingsDao
import com.twofold.app.data.local.CycleSettingsEntity
import com.twofold.app.data.local.HeightDao
import com.twofold.app.data.local.HeightEntity
import com.twofold.app.data.local.MedicationDao
import com.twofold.app.data.local.MedicationEntity
import com.twofold.app.data.local.MedicationLogDao
import com.twofold.app.data.local.MedicationLogEntity
import com.twofold.app.data.local.PeriodDao
import com.twofold.app.data.local.PeriodEntity
import com.twofold.app.data.local.WeightDao
import com.twofold.app.data.local.WeightEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/** In-memory stand-ins for the period and health DAOs and the remote, shared by the repository tests. */

class FakePeriodDao : PeriodDao {
    val rows = MutableStateFlow<Map<String, PeriodEntity>>(emptyMap())
    override fun observeAll(): Flow<List<PeriodEntity>> = rows.map { it.values.sortedBy { p -> p.start } }
    override suspend fun getAll(): List<PeriodEntity> = rows.value.values.sortedBy { it.start }
    override suspend fun get(id: String) = rows.value[id]
    override suspend fun upsert(entity: PeriodEntity) { rows.value = rows.value + (entity.id to entity) }
    override suspend fun upsertAll(entities: List<PeriodEntity>) = entities.forEach { upsert(it) }
    override suspend fun delete(id: String) { rows.value = rows.value - id }
    override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
    override suspend fun confirmedIds(coupleId: String) = rows.value.values.filter { !it.pendingSync }.map { it.id }
    override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
}

class FakeSettingsDao : CycleSettingsDao {
    val rows = MutableStateFlow<Map<String, CycleSettingsEntity>>(emptyMap())
    override fun observeAll(): Flow<List<CycleSettingsEntity>> = rows.map { it.values.toList() }
    override suspend fun get(uid: String) = rows.value[uid]
    override suspend fun upsert(entity: CycleSettingsEntity) { rows.value = rows.value + (entity.ownerUid to entity) }
    override suspend fun upsertAll(entities: List<CycleSettingsEntity>) = entities.forEach { upsert(it) }
    override suspend fun deleteAll(uids: List<String>) { rows.value = rows.value - uids.toSet() }
    override suspend fun confirmedIds(coupleId: String) = rows.value.values.filter { !it.pendingSync }.map { it.ownerUid }
    override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
}

class FakeWeightDao : WeightDao {
    val rows = MutableStateFlow<Map<String, WeightEntity>>(emptyMap())
    override fun observeAll(): Flow<List<WeightEntity>> = rows.map { it.values.sortedBy { w -> w.date } }
    override suspend fun get(id: String) = rows.value[id]
    override suspend fun upsert(entity: WeightEntity) { rows.value = rows.value + (entity.id to entity) }
    override suspend fun upsertAll(entities: List<WeightEntity>) = entities.forEach { upsert(it) }
    override suspend fun delete(id: String) { rows.value = rows.value - id }
    override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
    override suspend fun confirmedIds(coupleId: String) = rows.value.values.filter { !it.pendingSync }.map { it.id }
    override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
}

class FakeHeightDao : HeightDao {
    val rows = MutableStateFlow<Map<String, HeightEntity>>(emptyMap())
    override fun observeAll(): Flow<List<HeightEntity>> = rows.map { it.values.sortedBy { h -> h.date } }
    override suspend fun get(id: String) = rows.value[id]
    override suspend fun upsert(entity: HeightEntity) { rows.value = rows.value + (entity.id to entity) }
    override suspend fun upsertAll(entities: List<HeightEntity>) = entities.forEach { upsert(it) }
    override suspend fun delete(id: String) { rows.value = rows.value - id }
    override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
    override suspend fun confirmedIds(coupleId: String) = rows.value.values.filter { !it.pendingSync }.map { it.id }
    override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
}

class FakeMedicationDao : MedicationDao {
    val rows = MutableStateFlow<Map<String, MedicationEntity>>(emptyMap())
    override fun observeAll(): Flow<List<MedicationEntity>> = rows.map { it.values.sortedBy { m -> m.name.lowercase() } }
    override suspend fun get(id: String) = rows.value[id]
    override suspend fun upsert(entity: MedicationEntity) { rows.value = rows.value + (entity.id to entity) }
    override suspend fun upsertAll(entities: List<MedicationEntity>) = entities.forEach { upsert(it) }
    override suspend fun delete(id: String) { rows.value = rows.value - id }
    override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
    override suspend fun confirmedIds(coupleId: String) = rows.value.values.filter { !it.pendingSync }.map { it.id }
    override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
}

class FakeLogDao : MedicationLogDao {
    val rows = MutableStateFlow<Map<String, MedicationLogEntity>>(emptyMap())
    override fun observeAll(): Flow<List<MedicationLogEntity>> = rows.map { it.values.sortedBy { l -> l.date } }
    override suspend fun get(id: String) = rows.value[id]
    override suspend fun idsForMedication(medicationId: String) = rows.value.values.filter { it.medicationId == medicationId }.map { it.id }
    override suspend fun upsert(entity: MedicationLogEntity) { rows.value = rows.value + (entity.id to entity) }
    override suspend fun upsertAll(entities: List<MedicationLogEntity>) = entities.forEach { upsert(it) }
    override suspend fun delete(id: String) { rows.value = rows.value - id }
    override suspend fun deleteAll(ids: List<String>) = ids.forEach { delete(it) }
    override suspend fun confirmedIds(coupleId: String) = rows.value.values.filter { !it.pendingSync }.map { it.id }
    override fun observePendingCount(): Flow<Int> = rows.map { m -> m.values.count { it.pendingSync } }
}

/** One remote call, in the order it was made. */
data class RemoteCall(val kind: String, val collection: CycleCollection, val id: String, val data: Map<String, Any?> = emptyMap())

class FakeCycleRemote : CycleRemote {
    val calls = mutableListOf<RemoteCall>()
    private fun write() = RemoteWrite { }
    override fun create(space: ActiveSpace, collection: CycleCollection, id: String, data: Map<String, Any?>): RemoteWrite =
        write().also { calls += RemoteCall("create", collection, id, data) }
    override fun update(space: ActiveSpace, collection: CycleCollection, id: String, changes: Map<String, Any?>): RemoteWrite =
        write().also { calls += RemoteCall("update", collection, id, changes) }
    override fun delete(space: ActiveSpace, collection: CycleCollection, id: String): RemoteWrite =
        write().also { calls += RemoteCall("delete", collection, id) }
}

class QuietReporter : SyncReporter {
    override fun reportWriteFailure(error: Throwable) = Unit
    override fun reportListenerFailure(error: Throwable) = Unit
    override fun reportUnreadable(count: Int) = Unit
    override fun listenerRecovered() = Unit
}
