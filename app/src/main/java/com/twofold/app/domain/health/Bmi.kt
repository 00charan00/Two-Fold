package com.twofold.app.domain.health

import com.twofold.app.domain.model.BmiProfile
import com.twofold.app.domain.model.HeightEntry
import com.twofold.app.domain.model.WeightEntry
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** International (WHO) adult BMI classification. The words shown to the user come from `strings.xml`. */
enum class BmiCategory { UNDERWEIGHT, NORMAL, OVERWEIGHT, OBESE_I, OBESE_II, OBESE_III }

/** WHO expert-consultation (2004) public-health action points for Asian populations. A screening aid, shown separately. */
enum class AsianBmiRange { UNDERWEIGHT, BELOW_INCREASED_RISK, INCREASED_RISK, HIGHER_RISK }

/** Why a BMI is (or isn't) given adult categories. */
enum class BmiAgeNote {
    /** 20 or over: adult categories apply. */
    ADULT,
    /** No date of birth: adult categories are shown on the assumption the user is an adult, and the UI must say so. */
    AGE_UNKNOWN_ASSUMED_ADULT,
    /** Under 20: adult categories do not apply; BMI-for-age percentiles are needed. */
    UNDER_20_NOT_CLASSIFIED,
}

data class BmiResult(val value: Double, val category: BmiCategory?, val asian: AsianBmiRange?, val ageNote: BmiAgeNote)

data class WeightSummary(
    val latest: WeightEntry?,
    val bmi: BmiResult?,
    /** kg change versus the entry closest to one month before the latest, or null if there is no earlier entry. */
    val changeSinceLastMonthKg: Float?,
    val changeSinceFirstKg: Float?,
    val dueForUpdate: Boolean,
    val nextDue: LocalDate?,
    /** The height in effect on the date of the latest weight (falls back to the profile's current height). */
    val heightCm: Float?,
)

object Bmi {
    const val MIN_HEIGHT_CM = 100f
    const val MAX_HEIGHT_CM = 230f
    const val MIN_ADULT_AGE = 20
    const val MIN_BMI_AGE = 2

    /**
     * BMI = kg / m² = kg * 10000 / cm². Computed in double precision from the decimal values the user typed, and never
     * rounded here: classification uses this exact value and only the display rounds. Null for impossible inputs.
     */
    fun value(kg: Float, heightCm: Float): Double? {
        if (heightCm !in MIN_HEIGHT_CM..MAX_HEIGHT_CM || kg !in 20f..400f) return null
        // Float -> String -> Double keeps 58.5f as 58.5 rather than 58.5000002 so boundary values classify as typed.
        val w = kg.toString().toDouble()
        val h = heightCm.toString().toDouble()
        return w * 10000.0 / (h * h)
    }

    /** WHO international adult categories, on the unrounded value. Screening only, not a diagnosis. */
    fun category(bmi: Double): BmiCategory = when {
        bmi < 18.5 -> BmiCategory.UNDERWEIGHT
        bmi < 25.0 -> BmiCategory.NORMAL
        bmi < 30.0 -> BmiCategory.OVERWEIGHT
        bmi < 35.0 -> BmiCategory.OBESE_I
        bmi < 40.0 -> BmiCategory.OBESE_II
        else -> BmiCategory.OBESE_III
    }

    /** Asian-population action points (18.5 / 23 / 27.5). Never replaces the international category. */
    fun asianRange(bmi: Double): AsianBmiRange = when {
        bmi < 18.5 -> AsianBmiRange.UNDERWEIGHT
        bmi < 23.0 -> AsianBmiRange.BELOW_INCREASED_RISK
        bmi < 27.5 -> AsianBmiRange.INCREASED_RISK
        else -> AsianBmiRange.HIGHER_RISK
    }

    fun ageYears(dob: String?, today: LocalDate): Int? =
        dob?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { ChronoUnit.YEARS.between(it, today).toInt() }

    /**
     * Adult categories only from age 20. For 2 to 19 BMI needs age- and sex-specific percentile charts, which are not
     * included, so only the number is shown. Under 2 nothing is shown. With no date of birth the adult categories are
     * shown but flagged ([BmiAgeNote.AGE_UNKNOWN_ASSUMED_ADULT]).
     */
    fun result(kg: Float, heightCm: Float?, ageYears: Int?): BmiResult? {
        if (ageYears != null && ageYears < MIN_BMI_AGE) return null
        val v = value(kg, heightCm ?: return null) ?: return null
        val note = when {
            ageYears == null -> BmiAgeNote.AGE_UNKNOWN_ASSUMED_ADULT
            ageYears >= MIN_ADULT_AGE -> BmiAgeNote.ADULT
            else -> BmiAgeNote.UNDER_20_NOT_CLASSIFIED
        }
        val classify = note != BmiAgeNote.UNDER_20_NOT_CLASSIFIED
        return BmiResult(v, if (classify) category(v) else null, if (classify) asianRange(v) else null, note)
    }

    // ---- Height over time ----

    /** Marks a height that applies to every date before the next recorded change. */
    const val BASELINE = "1900-01-01"

    /**
     * The height in effect on [date]. A later height is never applied to an earlier date; the first recorded height
     * stands for any date before it. A person with no history uses the single stored height throughout.
     */
    fun heightOn(profile: BmiProfile, date: LocalDate): Float? {
        val history = profile.heightHistory.sortedBy { it.date }
        if (history.isEmpty()) return profile.heightCm
        return (history.lastOrNull { !LocalDate.parse(it.date).isAfter(date) } ?: history.first()).cm
    }

    /**
     * Returns [profile] with a new height. Normally the height applies from [asOf] onwards and earlier weights keep the
     * height they were measured with. With [correction] the value replaces the whole history (for fixing a mistake).
     */
    fun withHeight(profile: BmiProfile, cm: Float, asOf: LocalDate, correction: Boolean = false): BmiProfile {
        if (correction) return profile.copy(heightCm = cm, heightHistory = listOf(HeightEntry(BASELINE, cm)))
        val base = profile.heightHistory.ifEmpty { profile.heightCm?.let { listOf(HeightEntry(BASELINE, it)) } ?: emptyList() }
        val next = (base.filterNot { it.date == asOf.toString() } + HeightEntry(asOf.toString(), cm)).sortedBy { it.date }
        return profile.copy(heightCm = next.last().cm, heightHistory = next)
    }

    fun summary(weights: List<WeightEntry>, profile: BmiProfile, today: LocalDate = LocalDate.now()): WeightSummary {
        val sorted = weights.sortedBy { it.date }
        val latest = sorted.lastOrNull()
        val age = ageYears(profile.dateOfBirth, today)
        val height = latest?.let { heightOn(profile, LocalDate.parse(it.date)) } ?: profile.heightCm
        val bmi = latest?.let { result(it.kg, height, age) }
        val monthBefore = latest?.let { l ->
            val target = LocalDate.parse(l.date).minusMonths(1)
            sorted.dropLast(1).minByOrNull { kotlin.math.abs(ChronoUnit.DAYS.between(LocalDate.parse(it.date), target)) }
                ?.takeIf { kotlin.math.abs(ChronoUnit.DAYS.between(LocalDate.parse(it.date), target)) <= 20 }
        }
        val lastDate = latest?.let { LocalDate.parse(it.date) }
        return WeightSummary(
            latest, bmi,
            changeSinceLastMonthKg = if (latest != null && monthBefore != null) latest.kg - monthBefore.kg else null,
            changeSinceFirstKg = if (latest != null && sorted.size > 1) latest.kg - sorted.first().kg else null,
            dueForUpdate = isDue(lastDate, today),
            nextDue = lastDate?.plusMonths(1),
            heightCm = height,
        )
    }

    /** A weight update is due once a month has passed since the last entry (or immediately if there is none). */
    fun isDue(lastEntry: LocalDate?, today: LocalDate): Boolean = lastEntry == null || !today.isBefore(lastEntry.plusMonths(1))

    /**
     * Next weight reminder: at 09:00 on the due date; once overdue, repeated every 7 days until a weight is logged,
     * so the user is nudged without being nagged daily.
     */
    fun nextReminder(lastEntry: LocalDate?, now: LocalDateTime): LocalDateTime {
        val today = now.toLocalDate()
        val due = lastEntry?.plusMonths(1) ?: today
        var day = due
        while (!day.atTime(9, 0).isAfter(now)) day = day.plusDays(7)
        return day.atTime(9, 0)
    }
}
