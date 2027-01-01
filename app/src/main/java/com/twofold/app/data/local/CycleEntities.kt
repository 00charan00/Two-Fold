package com.twofold.app.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/*
 * Local copies of the period and health collections (database version 18). Every table has [coupleId] and the
 * [ownerUid] of the person who owns the record, plus `pendingSync` (true from a local write until the server confirms
 * it). Dates are date-only ISO text, never timestamps.
 */

/** `couples/{id}/periods/{id}`. [dailyFlow] is the per-day flow as `date=FLOW` pairs joined by `;` (see `CycleCodec`). */
@Entity(tableName = "periods", indices = [Index("coupleId"), Index("ownerUid")])
data class PeriodEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val ownerUid: String,
    val start: String,
    val end: String?,
    val flow: String,
    val spotting: Boolean,
    val notes: String,
    val dailyFlow: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

/** `couples/{id}/cycleSettings/{uid}`: her usual cycle and period length. The document id is the owner's uid. */
@Entity(tableName = "cycle_settings", indices = [Index("coupleId")])
data class CycleSettingsEntity(
    @PrimaryKey val ownerUid: String,
    val coupleId: String,
    val avgCycleLength: Int,
    val avgPeriodLength: Int,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
    /** Her switch for showing safe days to both of them. */
    @androidx.room.ColumnInfo(defaultValue = "0") val safeDays: Boolean = false,
)

/** `couples/{id}/weights/{id}` */
@Entity(tableName = "weights", indices = [Index("coupleId"), Index("ownerUid")])
data class WeightEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val ownerUid: String,
    val date: String,
    val kg: Float,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

/** `couples/{id}/heights/{id}`: a height that applies from [date] onwards. */
@Entity(tableName = "heights", indices = [Index("coupleId"), Index("ownerUid")])
data class HeightEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val ownerUid: String,
    val date: String,
    val cm: Float,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

/** `couples/{id}/medications/{id}` */
@Entity(tableName = "medications", indices = [Index("coupleId"), Index("ownerUid")])
data class MedicationEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val ownerUid: String,
    val name: String,
    val dosage: String,
    val time: String,
    val startDate: String,
    val endDate: String?,
    val repeat: String,
    val notes: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)

/** `couples/{id}/medicationLogs/{medicationId}_{date}`: whether one medication was taken or skipped on one day. */
@Entity(tableName = "medication_logs", indices = [Index("coupleId"), Index("ownerUid"), Index("medicationId")])
data class MedicationLogEntity(
    @PrimaryKey val id: String,
    val coupleId: String,
    val ownerUid: String,
    val medicationId: String,
    val date: String,
    val status: String,
    val time: String,
    val createdAtMs: Long,
    val updatedAtMs: Long,
    val pendingSync: Boolean,
)
