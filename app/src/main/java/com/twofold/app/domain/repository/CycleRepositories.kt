package com.twofold.app.domain.repository

import com.twofold.app.domain.model.CycleSettings
import com.twofold.app.domain.model.HeightEntry
import com.twofold.app.domain.model.Medication
import com.twofold.app.domain.model.MedicationLog
import com.twofold.app.domain.model.MedicationRepeat
import com.twofold.app.domain.model.MedicationStatus
import com.twofold.app.domain.model.Owned
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.WeightEntry
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/**
 * The periods (and the usual cycle length) of the space. Only the person whose profile says Girl can write them; both
 * partners read them. Reads come from the local database and update live; writes are saved locally at once and sent
 * in the background. Failures carry a [com.twofold.app.domain.model.HealthException].
 */
interface PeriodRepository {
    /** Every logged period in the space, oldest first (only a Girl can have written them). */
    fun observePeriods(): Flow<List<PeriodRecord>>

    /** Creates the period, or changes it when its id already exists. Overlaps are refused (see `PeriodValidation`). */
    suspend fun save(period: PeriodRecord): Result<Unit>

    /**
     * Makes the stored periods equal [periods]: new ids are created, changed ones updated, missing ones deleted. This is
     * what the day-by-day editing (`PeriodDays.setDay`, which can split or join periods) produces.
     */
    suspend fun replaceWith(periods: List<PeriodRecord>): Result<Unit>

    suspend fun delete(id: String): Result<Unit>

    /** The usual lengths, or null until she sets them. */
    fun observeSettings(): Flow<CycleSettings?>

    suspend fun saveSettings(settings: CycleSettings): Result<Unit>

    /** Turns the safe-days estimate on or off for both of them. Only she can do it. */
    suspend fun setSafeDays(enabled: Boolean): Result<Unit>
}

/**
 * Weight, height, medications and the taken log. Each person logs their own and the other can see them; only the owner
 * changes or deletes them. Reads are live from the local database; writes are saved locally and sent in the background.
 */
interface HealthRepository {
    fun observeWeights(): Flow<List<Owned<WeightEntry>>>
    suspend fun addWeight(date: LocalDate, kg: Float): Result<String>
    suspend fun updateWeight(id: String, date: LocalDate, kg: Float): Result<Unit>
    suspend fun deleteWeight(id: String): Result<Unit>

    /** Height changes over time; each weight uses the height in effect on its own day (see `Bmi.heightOn`). */
    fun observeHeights(): Flow<List<Owned<HeightEntry>>>
    suspend fun addHeight(date: LocalDate, cm: Float): Result<String>
    suspend fun deleteHeight(id: String): Result<Unit>

    fun observeMedications(): Flow<List<Owned<Medication>>>
    suspend fun addMedication(draft: MedicationDraft): Result<String>
    suspend fun updateMedication(id: String, draft: MedicationDraft): Result<Unit>

    /** Deletes the medication and every entry of its taken log. */
    suspend fun deleteMedication(id: String): Result<Unit>

    fun observeMedicationLogs(): Flow<List<Owned<MedicationLog>>>

    /** Records that [medicationId] was taken or skipped on [date]; recording the same day again changes the answer. */
    suspend fun setTaken(medicationId: String, date: LocalDate, status: MedicationStatus, time: String): Result<Unit>

    /** Forgets the answer for that day (back to "not recorded"). */
    suspend fun clearTaken(medicationId: String, date: LocalDate): Result<Unit>
}

/** What a person types for a medication. */
data class MedicationDraft(
    val name: String,
    val dosage: String = "",
    val time: String = "08:00",
    val startDate: LocalDate,
    val endDate: LocalDate? = null,
    val repeat: MedicationRepeat = MedicationRepeat.DAILY,
    val notes: String = "",
)
