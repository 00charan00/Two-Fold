package com.twofold.app.domain.model

import com.twofold.app.domain.health.Bmi
import java.time.LocalDate
import java.time.LocalTime

/*
 * Period and health records that live in the couple's space (Floralis integration, step 2).
 *
 * Who may write what (also enforced by firestore.rules, which is what really counts):
 *  - periods and the usual cycle length: only the person whose profile says Girl;
 *  - weight, height, medications and the "taken" log: only the person they belong to.
 * Both partners can read all of it. Nothing here is edited by the other person.
 */

/** A record together with the person who owns it (and so the only one who may change it). */
data class Owned<T>(val ownerUid: String, val value: T)

/**
 * The usual lengths her cycle falls back on until enough periods are logged, and whether safe days are shown. [safeDays]
 * is her switch: only she can change it, and when it is on both of them see the safe-day estimate in the Health calendar.
 */
data class CycleSettings(val avgCycleLength: Int = 28, val avgPeriodLength: Int = 5, val safeDays: Boolean = false)

/** Why a period, health record or setting was refused. The screen turns it into text from `strings.xml`. */
enum class HealthProblem {
    /** A date is not a real calendar day. */
    BadDate,
    WeightOutOfRange,
    HeightOutOfRange,
    NameEmpty,
    NameTooLong,
    DosageTooLong,
    NotesTooLong,
    BadTime,
    EndBeforeStart,
    CycleLengthOutOfRange,
    PeriodLengthOutOfRange,
    FutureDate,
}

sealed class HealthException(message: String) : Exception(message) {
    class NoActiveSpace : HealthException("No active couple space")
    class NotFound : HealthException("Record not found")

    /** Only a Girl can record periods or the cycle length. */
    class NotAllowed : HealthException("Only the person this belongs to can change it")

    /** The change would make the logged periods inconsistent (overlap, period already in progress, ...). */
    class InvalidPeriod(val problem: com.twofold.app.domain.cycle.PeriodProblem) : HealthException("Invalid period: $problem")
    class Invalid(val problem: HealthProblem) : HealthException("Invalid: $problem")
}

/** The checks applied before anything is saved or sent. The server rules enforce the same limits. */
object HealthValidation {
    const val MAX_NAME = 60
    const val MAX_DOSAGE = 60
    const val MAX_NOTES = 200
    const val MIN_KG = 20f
    const val MAX_KG = 400f
    const val MIN_CYCLE = 15
    const val MAX_CYCLE = 60
    const val MIN_PERIOD = 1
    const val MAX_PERIOD = 14

    fun date(text: String?): LocalDate? = text?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

    fun weight(date: LocalDate, kg: Float, today: LocalDate): HealthProblem? = when {
        date.isAfter(today) -> HealthProblem.FutureDate
        kg.isNaN() || kg < MIN_KG || kg > MAX_KG -> HealthProblem.WeightOutOfRange
        else -> null
    }

    fun height(date: LocalDate, cm: Float, today: LocalDate): HealthProblem? = when {
        date.isAfter(today) -> HealthProblem.FutureDate
        cm.isNaN() || cm < Bmi.MIN_HEIGHT_CM || cm > Bmi.MAX_HEIGHT_CM -> HealthProblem.HeightOutOfRange
        else -> null
    }

    fun medication(
        name: String,
        dosage: String,
        time: String,
        startDate: LocalDate,
        endDate: LocalDate?,
        notes: String,
    ): HealthProblem? = when {
        name.trim().isEmpty() -> HealthProblem.NameEmpty
        name.trim().length > MAX_NAME -> HealthProblem.NameTooLong
        dosage.trim().length > MAX_DOSAGE -> HealthProblem.DosageTooLong
        notes.trim().length > MAX_NOTES -> HealthProblem.NotesTooLong
        !isTime(time) -> HealthProblem.BadTime
        endDate != null && endDate.isBefore(startDate) -> HealthProblem.EndBeforeStart
        else -> null
    }

    fun settings(settings: CycleSettings): HealthProblem? = when {
        settings.avgCycleLength !in MIN_CYCLE..MAX_CYCLE -> HealthProblem.CycleLengthOutOfRange
        settings.avgPeriodLength !in MIN_PERIOD..MAX_PERIOD -> HealthProblem.PeriodLengthOutOfRange
        else -> null
    }

    /** "HH:mm", 00:00 to 23:59, exactly five characters (the same shape the server rules accept). */
    fun isTime(text: String): Boolean =
        text.length == 5 && text[2] == ':' && runCatching { LocalTime.parse(text) }.isSuccess

    /** The id of one day's "taken or skipped" entry: there is at most one per medication per day. */
    fun logId(medicationId: String, date: LocalDate): String = "${medicationId}_$date"
}
