package com.twofold.app.domain.model

/*
 * Plain domain models for the period and health features (ported from Floralis, without moods and symptoms).
 * Dates are ISO strings (`yyyy-MM-dd`) and times `HH:mm`, as in Floralis, because the cycle logic works on date text.
 * These are not storage entities: Room/Firestore mapping is added in a later step.
 */

/** Dates are ISO strings (yyyy-MM-dd): human-readable and free of time-zone surprises. */
typealias IsoDate = String

/** One logged period. A null [end] means the period has started and not ended ("open"). */
data class PeriodRecord(
    val id: String,
    val start: IsoDate,
    val end: IsoDate? = null,
    val flow: String = "MEDIUM",
    val spotting: Boolean = false,
    val notes: String = "",
    /**
     * Flow recorded for individual days of this period (ISO date -> [DailyFlow] name). A date that is absent has not been
     * recorded; "NONE" means the user explicitly recorded no flow. Keys are always within the period's own dates.
     */
    val dailyFlow: Map<IsoDate, String> = emptyMap(),
)

/** Flow on one day of a period. Not recorded is the absence of an entry, which is different from [NONE]. */
enum class DailyFlow { NONE, SPOTTING, LIGHT, MEDIUM, HEAVY }

enum class Phase { MENSTRUAL, FOLLICULAR, OVULATION, LUTEAL }

/** A height measurement that applies from [date] onwards. */
data class HeightEntry(val date: IsoDate, val cm: Float)

data class WeightEntry(val id: String, val date: IsoDate, val kg: Float)

/**
 * What the BMI maths needs to know about a person: birth date (for the adult categories) and height over time.
 * [heightCm] always holds the latest height. [heightHistory] is empty when only a single height is known, in which
 * case [heightCm] applies to every date.
 */
data class BmiProfile(
    val dateOfBirth: IsoDate? = null,
    val heightCm: Float? = null,
    val heightHistory: List<HeightEntry> = emptyList(),
)

/** How often a medication repeats. */
enum class MedicationRepeat { DAILY, WEEKLY, ONCE }

data class Medication(
    val id: String,
    val name: String,
    val dosage: String = "",
    val time: String = "08:00",
    val startDate: IsoDate,
    val endDate: IsoDate? = null,
    val repeat: MedicationRepeat = MedicationRepeat.DAILY,
    val notes: String = "",
)

enum class MedicationStatus { TAKEN, SKIPPED }

data class MedicationLog(
    val id: String,
    val medicationId: String,
    val date: IsoDate,
    val status: MedicationStatus,
    val time: String = "",
)
