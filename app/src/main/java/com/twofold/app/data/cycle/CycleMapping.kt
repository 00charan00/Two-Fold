package com.twofold.app.data.cycle

import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FieldValue
import com.twofold.app.data.local.CycleSettingsEntity
import com.twofold.app.data.local.HeightEntity
import com.twofold.app.data.local.MedicationEntity
import com.twofold.app.data.local.MedicationLogEntity
import com.twofold.app.data.local.PeriodEntity
import com.twofold.app.data.local.WeightEntity
import com.twofold.app.domain.model.CycleSettings
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.HeightEntry
import com.twofold.app.domain.model.Medication
import com.twofold.app.domain.model.MedicationLog
import com.twofold.app.domain.model.MedicationRepeat
import com.twofold.app.domain.model.MedicationStatus
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.WeightEntry
import java.time.LocalDate

/** Firestore field names for the period and health collections. Keep in sync with `firestore.rules`. */
internal object CycleFields {
    const val OWNER_UID = "ownerUid"
    const val CREATED_AT = "createdAt"
    const val UPDATED_AT = "updatedAt"

    // periods
    const val START = "start"
    const val END = "end"
    const val FLOW = "flow"
    const val SPOTTING = "spotting"
    const val NOTES = "notes"
    const val DAILY_FLOW = "dailyFlow"

    // cycleSettings
    const val AVG_CYCLE = "avgCycleLength"
    const val AVG_PERIOD = "avgPeriodLength"
    const val SAFE_DAYS = "safeDays"

    // weights, heights
    const val DATE = "date"
    const val KG = "kg"
    const val CM = "cm"

    // medications
    const val NAME = "name"
    const val DOSAGE = "dosage"
    const val TIME = "time"
    const val START_DATE = "startDate"
    const val END_DATE = "endDate"
    const val REPEAT = "repeat"

    // medicationLogs
    const val MEDICATION_ID = "medicationId"
    const val STATUS = "status"
}

/** The per-day flow of a period, stored in Room as `date=FLOW` pairs joined by `;`, in date order. */
internal object DailyFlowCodec {
    fun encode(map: Map<String, String>): String = map.toSortedMap().entries.joinToString(";") { "${it.key}=${it.value}" }

    /** Pairs that cannot be read (bad date or unknown flow) are dropped, so one bad value never breaks a period. */
    fun decode(text: String): Map<String, String> {
        if (text.isEmpty()) return emptyMap()
        val pairs = text.split(';').mapNotNull { part ->
            val i = part.indexOf('=')
            if (i <= 0) null else part.substring(0, i) to part.substring(i + 1)
        }
        return sanitize(pairs.toMap())
    }

    /** Keeps only entries with a real date and a known flow. */
    fun sanitize(map: Map<String, String>): Map<String, String> {
        val valid = DailyFlow.entries.map { it.name }.toSet()
        return map.filter { (day, flow) -> flow in valid && parseDay(day) != null }
    }
}

internal fun parseDay(text: String?): LocalDate? = text?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

/** Adds the server-assigned update time to a set of changed fields. */
internal fun Map<String, Any?>.withUpdateTime(): Map<String, Any?> = this + (CycleFields.UPDATED_AT to FieldValue.serverTimestamp())

// ---- periods ---------------------------------------------------------------------------------------------------

internal fun PeriodEntity.toDomain() = PeriodRecord(
    id = id, start = start, end = end, flow = flow, spotting = spotting, notes = notes, dailyFlow = DailyFlowCodec.decode(dailyFlow),
)

internal fun PeriodRecord.toEntity(coupleId: String, ownerUid: String, now: Long, previous: PeriodEntity?) = PeriodEntity(
    id = id, coupleId = coupleId, ownerUid = previous?.ownerUid ?: ownerUid,
    start = start, end = end, flow = flow, spotting = spotting, notes = notes.trim(),
    dailyFlow = DailyFlowCodec.encode(dailyFlow),
    createdAtMs = previous?.createdAtMs ?: now, updatedAtMs = now, pendingSync = true,
)

/** The fields that differ; only these are sent on update. The owner never changes. */
internal fun periodChanges(old: PeriodEntity, new: PeriodEntity): Map<String, Any?> = buildMap {
    if (old.start != new.start) put(CycleFields.START, new.start)
    if (old.end != new.end) put(CycleFields.END, new.end)
    if (old.flow != new.flow) put(CycleFields.FLOW, new.flow)
    if (old.spotting != new.spotting) put(CycleFields.SPOTTING, new.spotting)
    if (old.notes != new.notes) put(CycleFields.NOTES, new.notes)
    if (old.dailyFlow != new.dailyFlow) put(CycleFields.DAILY_FLOW, DailyFlowCodec.decode(new.dailyFlow))
}

internal fun PeriodEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    CycleFields.OWNER_UID to ownerUid,
    CycleFields.START to start,
    CycleFields.END to end,
    CycleFields.FLOW to flow,
    CycleFields.SPOTTING to spotting,
    CycleFields.NOTES to notes,
    CycleFields.DAILY_FLOW to DailyFlowCodec.decode(dailyFlow),
    CycleFields.CREATED_AT to FieldValue.serverTimestamp(),
    CycleFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

// ---- cycle settings --------------------------------------------------------------------------------------------

internal fun CycleSettingsEntity.toDomain() = CycleSettings(avgCycleLength, avgPeriodLength, safeDays)

internal fun cycleSettingsChanges(old: CycleSettingsEntity, new: CycleSettingsEntity): Map<String, Any?> = buildMap {
    if (old.avgCycleLength != new.avgCycleLength) put(CycleFields.AVG_CYCLE, new.avgCycleLength)
    if (old.avgPeriodLength != new.avgPeriodLength) put(CycleFields.AVG_PERIOD, new.avgPeriodLength)
    if (old.safeDays != new.safeDays) put(CycleFields.SAFE_DAYS, new.safeDays)
}

internal fun CycleSettingsEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    CycleFields.OWNER_UID to ownerUid,
    CycleFields.AVG_CYCLE to avgCycleLength,
    CycleFields.AVG_PERIOD to avgPeriodLength,
    CycleFields.SAFE_DAYS to safeDays,
    CycleFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

// ---- weights and heights ---------------------------------------------------------------------------------------

internal fun WeightEntity.toDomain() = WeightEntry(id = id, date = date, kg = kg)
internal fun HeightEntity.toDomain() = HeightEntry(date = date, cm = cm)

internal fun weightChanges(old: WeightEntity, new: WeightEntity): Map<String, Any?> = buildMap {
    if (old.date != new.date) put(CycleFields.DATE, new.date)
    if (old.kg != new.kg) put(CycleFields.KG, new.kg.toDouble())
}

internal fun WeightEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    CycleFields.OWNER_UID to ownerUid,
    CycleFields.DATE to date,
    CycleFields.KG to kg.toDouble(),
    CycleFields.CREATED_AT to FieldValue.serverTimestamp(),
    CycleFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

internal fun HeightEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    CycleFields.OWNER_UID to ownerUid,
    CycleFields.DATE to date,
    CycleFields.CM to cm.toDouble(),
    CycleFields.CREATED_AT to FieldValue.serverTimestamp(),
    CycleFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

// ---- medications and their log ---------------------------------------------------------------------------------

internal fun MedicationEntity.toDomain(): Medication? {
    val mode = MedicationRepeat.entries.firstOrNull { it.name == repeat } ?: return null
    return Medication(
        id = id, name = name, dosage = dosage, time = time, startDate = startDate, endDate = endDate, repeat = mode, notes = notes,
    )
}

internal fun MedicationLogEntity.toDomain(): MedicationLog? {
    val state = MedicationStatus.entries.firstOrNull { it.name == status } ?: return null
    return MedicationLog(id = id, medicationId = medicationId, date = date, status = state, time = time)
}

internal fun medicationChanges(old: MedicationEntity, new: MedicationEntity): Map<String, Any?> = buildMap {
    if (old.name != new.name) put(CycleFields.NAME, new.name)
    if (old.dosage != new.dosage) put(CycleFields.DOSAGE, new.dosage)
    if (old.time != new.time) put(CycleFields.TIME, new.time)
    if (old.startDate != new.startDate) put(CycleFields.START_DATE, new.startDate)
    if (old.endDate != new.endDate) put(CycleFields.END_DATE, new.endDate)
    if (old.repeat != new.repeat) put(CycleFields.REPEAT, new.repeat)
    if (old.notes != new.notes) put(CycleFields.NOTES, new.notes)
}

internal fun MedicationEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    CycleFields.OWNER_UID to ownerUid,
    CycleFields.NAME to name,
    CycleFields.DOSAGE to dosage,
    CycleFields.TIME to time,
    CycleFields.START_DATE to startDate,
    CycleFields.END_DATE to endDate,
    CycleFields.REPEAT to repeat,
    CycleFields.NOTES to notes,
    CycleFields.CREATED_AT to FieldValue.serverTimestamp(),
    CycleFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

internal fun medicationLogChanges(old: MedicationLogEntity, new: MedicationLogEntity): Map<String, Any?> = buildMap {
    if (old.status != new.status) put(CycleFields.STATUS, new.status)
    if (old.time != new.time) put(CycleFields.TIME, new.time)
}

internal fun MedicationLogEntity.toFirestoreCreate(): Map<String, Any?> = mapOf(
    CycleFields.OWNER_UID to ownerUid,
    CycleFields.MEDICATION_ID to medicationId,
    CycleFields.DATE to date,
    CycleFields.STATUS to status,
    CycleFields.TIME to time,
    CycleFields.CREATED_AT to FieldValue.serverTimestamp(),
    CycleFields.UPDATED_AT to FieldValue.serverTimestamp(),
)

// ---- Firestore -> entity (null when a required field is missing or malformed) ----------------------------------

private val estimate = ServerTimestampBehavior.ESTIMATE

private fun DocumentSnapshot.millis(field: String): Long? = getTimestamp(field, estimate)?.toDate()?.time

private fun DocumentSnapshot.owner(): String? = getString(CycleFields.OWNER_UID)?.takeIf { it.isNotBlank() }

private fun DocumentSnapshot.number(field: String): Float? = getDouble(field)?.toFloat()?.takeIf { !it.isNaN() }

internal fun DocumentSnapshot.toPeriodEntity(coupleId: String, pending: Boolean): PeriodEntity? {
    val owner = owner() ?: return null
    val start = getString(CycleFields.START)?.takeIf { parseDay(it) != null } ?: return null
    val end = getString(CycleFields.END)?.also { if (parseDay(it) == null) return null }
    @Suppress("UNCHECKED_CAST")
    val raw = (get(CycleFields.DAILY_FLOW) as? Map<String, Any?>).orEmpty()
    val flow = raw.mapNotNull { (k, v) -> (v as? String)?.let { k to it } }.toMap()
    val now = System.currentTimeMillis()
    return PeriodEntity(
        id = id, coupleId = coupleId, ownerUid = owner, start = start, end = end,
        flow = getString(CycleFields.FLOW).orEmpty().ifEmpty { "MEDIUM" },
        spotting = getBoolean(CycleFields.SPOTTING) ?: false,
        notes = getString(CycleFields.NOTES).orEmpty(),
        dailyFlow = DailyFlowCodec.encode(DailyFlowCodec.sanitize(flow)),
        createdAtMs = millis(CycleFields.CREATED_AT) ?: now,
        updatedAtMs = millis(CycleFields.UPDATED_AT) ?: now,
        pendingSync = pending,
    )
}

/** The document id is the owner's uid. */
internal fun DocumentSnapshot.toCycleSettingsEntity(coupleId: String, pending: Boolean): CycleSettingsEntity? {
    val cycle = getLong(CycleFields.AVG_CYCLE)?.toInt() ?: return null
    val period = getLong(CycleFields.AVG_PERIOD)?.toInt() ?: return null
    return CycleSettingsEntity(
        ownerUid = id, coupleId = coupleId, avgCycleLength = cycle, avgPeriodLength = period,
        updatedAtMs = millis(CycleFields.UPDATED_AT) ?: System.currentTimeMillis(), pendingSync = pending,
        // Settings saved before safe days were shared have no such field: off.
        safeDays = getBoolean(CycleFields.SAFE_DAYS) ?: false,
    )
}

internal fun DocumentSnapshot.toWeightEntity(coupleId: String, pending: Boolean): WeightEntity? {
    val owner = owner() ?: return null
    val date = getString(CycleFields.DATE)?.takeIf { parseDay(it) != null } ?: return null
    val kg = number(CycleFields.KG) ?: return null
    val now = System.currentTimeMillis()
    return WeightEntity(
        id = id, coupleId = coupleId, ownerUid = owner, date = date, kg = kg,
        createdAtMs = millis(CycleFields.CREATED_AT) ?: now, updatedAtMs = millis(CycleFields.UPDATED_AT) ?: now, pendingSync = pending,
    )
}

internal fun DocumentSnapshot.toHeightEntity(coupleId: String, pending: Boolean): HeightEntity? {
    val owner = owner() ?: return null
    val date = getString(CycleFields.DATE)?.takeIf { parseDay(it) != null } ?: return null
    val cm = number(CycleFields.CM) ?: return null
    val now = System.currentTimeMillis()
    return HeightEntity(
        id = id, coupleId = coupleId, ownerUid = owner, date = date, cm = cm,
        createdAtMs = millis(CycleFields.CREATED_AT) ?: now, updatedAtMs = millis(CycleFields.UPDATED_AT) ?: now, pendingSync = pending,
    )
}

internal fun DocumentSnapshot.toMedicationEntity(coupleId: String, pending: Boolean): MedicationEntity? {
    val owner = owner() ?: return null
    val name = getString(CycleFields.NAME)?.takeIf { it.isNotBlank() } ?: return null
    val start = getString(CycleFields.START_DATE)?.takeIf { parseDay(it) != null } ?: return null
    val end = getString(CycleFields.END_DATE)?.also { if (parseDay(it) == null) return null }
    val repeat = getString(CycleFields.REPEAT)?.takeIf { r -> MedicationRepeat.entries.any { it.name == r } } ?: return null
    val now = System.currentTimeMillis()
    return MedicationEntity(
        id = id, coupleId = coupleId, ownerUid = owner, name = name,
        dosage = getString(CycleFields.DOSAGE).orEmpty(), time = getString(CycleFields.TIME).orEmpty().ifEmpty { "08:00" },
        startDate = start, endDate = end, repeat = repeat, notes = getString(CycleFields.NOTES).orEmpty(),
        createdAtMs = millis(CycleFields.CREATED_AT) ?: now, updatedAtMs = millis(CycleFields.UPDATED_AT) ?: now, pendingSync = pending,
    )
}

internal fun DocumentSnapshot.toMedicationLogEntity(coupleId: String, pending: Boolean): MedicationLogEntity? {
    val owner = owner() ?: return null
    val medicationId = getString(CycleFields.MEDICATION_ID)?.takeIf { it.isNotBlank() } ?: return null
    val date = getString(CycleFields.DATE)?.takeIf { parseDay(it) != null } ?: return null
    val status = getString(CycleFields.STATUS)?.takeIf { s -> MedicationStatus.entries.any { it.name == s } } ?: return null
    val now = System.currentTimeMillis()
    return MedicationLogEntity(
        id = id, coupleId = coupleId, ownerUid = owner, medicationId = medicationId, date = date, status = status,
        time = getString(CycleFields.TIME).orEmpty(),
        createdAtMs = millis(CycleFields.CREATED_AT) ?: now, updatedAtMs = millis(CycleFields.UPDATED_AT) ?: now, pendingSync = pending,
    )
}
