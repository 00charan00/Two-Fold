package com.twofold.app.data.local

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface PeriodDao {
    @Query("SELECT * FROM periods ORDER BY start")
    fun observeAll(): Flow<List<PeriodEntity>>

    @Query("SELECT * FROM periods ORDER BY start")
    suspend fun getAll(): List<PeriodEntity>

    @Query("SELECT * FROM periods WHERE id = :id")
    suspend fun get(id: String): PeriodEntity?

    @Upsert
    suspend fun upsert(entity: PeriodEntity)

    @Upsert
    suspend fun upsertAll(entities: List<PeriodEntity>)

    @Query("DELETE FROM periods WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM periods WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM periods WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM periods WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface CycleSettingsDao {
    @Query("SELECT * FROM cycle_settings")
    fun observeAll(): Flow<List<CycleSettingsEntity>>

    @Query("SELECT * FROM cycle_settings WHERE ownerUid = :uid")
    suspend fun get(uid: String): CycleSettingsEntity?

    @Upsert
    suspend fun upsert(entity: CycleSettingsEntity)

    @Upsert
    suspend fun upsertAll(entities: List<CycleSettingsEntity>)

    /** The document id of a settings record is its owner's uid, so "ids" here are uids. */
    @Query("DELETE FROM cycle_settings WHERE ownerUid IN (:uids)")
    suspend fun deleteAll(uids: List<String>)

    @Query("SELECT ownerUid FROM cycle_settings WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM cycle_settings WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface WeightDao {
    @Query("SELECT * FROM weights ORDER BY date")
    fun observeAll(): Flow<List<WeightEntity>>

    @Query("SELECT * FROM weights WHERE id = :id")
    suspend fun get(id: String): WeightEntity?

    @Upsert
    suspend fun upsert(entity: WeightEntity)

    @Upsert
    suspend fun upsertAll(entities: List<WeightEntity>)

    @Query("DELETE FROM weights WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM weights WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM weights WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM weights WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface HeightDao {
    @Query("SELECT * FROM heights ORDER BY date")
    fun observeAll(): Flow<List<HeightEntity>>

    @Query("SELECT * FROM heights WHERE id = :id")
    suspend fun get(id: String): HeightEntity?

    @Upsert
    suspend fun upsert(entity: HeightEntity)

    @Upsert
    suspend fun upsertAll(entities: List<HeightEntity>)

    @Query("DELETE FROM heights WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM heights WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM heights WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM heights WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface MedicationDao {
    @Query("SELECT * FROM medications ORDER BY name COLLATE NOCASE")
    fun observeAll(): Flow<List<MedicationEntity>>

    @Query("SELECT * FROM medications WHERE id = :id")
    suspend fun get(id: String): MedicationEntity?

    @Upsert
    suspend fun upsert(entity: MedicationEntity)

    @Upsert
    suspend fun upsertAll(entities: List<MedicationEntity>)

    @Query("DELETE FROM medications WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM medications WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM medications WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM medications WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}

@Dao
interface MedicationLogDao {
    @Query("SELECT * FROM medication_logs ORDER BY date")
    fun observeAll(): Flow<List<MedicationLogEntity>>

    @Query("SELECT * FROM medication_logs WHERE id = :id")
    suspend fun get(id: String): MedicationLogEntity?

    @Query("SELECT id FROM medication_logs WHERE medicationId = :medicationId")
    suspend fun idsForMedication(medicationId: String): List<String>

    @Upsert
    suspend fun upsert(entity: MedicationLogEntity)

    @Upsert
    suspend fun upsertAll(entities: List<MedicationLogEntity>)

    @Query("DELETE FROM medication_logs WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM medication_logs WHERE id IN (:ids)")
    suspend fun deleteAll(ids: List<String>)

    @Query("SELECT id FROM medication_logs WHERE coupleId = :coupleId AND pendingSync = 0")
    suspend fun confirmedIds(coupleId: String): List<String>

    @Query("SELECT COUNT(*) FROM medication_logs WHERE pendingSync = 1")
    fun observePendingCount(): Flow<Int>
}
