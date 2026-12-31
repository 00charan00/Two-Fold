package com.twofold.app.domain

import com.twofold.app.domain.health.MedicationSchedule
import com.twofold.app.domain.model.Medication
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** This phone's choices about health reminders (stored on the phone, not synced). Only the owner's own records ever ring. */
data class HealthReminderSettings(val medicationEnabled: Boolean = true, val weightEnabled: Boolean = true)

sealed interface HealthNotice {
    /** Unique per dose or weigh-in; the caller remembers shown keys so each rings once. */
    val key: String

    data class Dose(
        override val key: String,
        val medicationId: String,
        val name: String,
        val dosage: String,
        val time: String,
    ) : HealthNotice

    data class WeighIn(override val key: String, val dueDate: LocalDate) : HealthNotice
}

data class HealthPlan(val due: List<HealthNotice>, val nextWakeUp: Instant?)

/**
 * Decides which health reminders are due now and when to wake up next. Pure: no clock, no storage.
 *
 *  - A dose rings at its time of day on the days it is due, once, and only if that day's answer (taken or skipped) is not
 *    already recorded. A phone that was off still rings up to [DOSE_GRACE] later; after that the dose is left alone.
 *  - A weigh-in rings at 09:00 a month after the last weight, then every 7 days until a weight is logged (never nags
 *    daily). Nobody who has never logged a weight is nagged.
 */
object HealthReminderPlanner {
    val WEIGHT_TIME: LocalTime = LocalTime.of(9, 0)
    val DOSE_GRACE: Duration = Duration.ofHours(3)
    private const val DAYS_AHEAD = 8L

    /** [answered] holds [answerKey] for every dose already recorded as taken or skipped. */
    fun plan(
        medications: List<Medication>,
        answered: Set<String>,
        lastWeight: LocalDate?,
        settings: HealthReminderSettings,
        now: Instant,
        zone: ZoneId,
        alreadyShown: Set<String>,
    ): HealthPlan {
        val due = mutableListOf<HealthNotice>()
        var next: Instant? = null
        fun consider(candidate: Instant) {
            if (next == null || candidate.isBefore(next)) next = candidate
        }

        if (settings.medicationEnabled) {
            val today = now.atZone(zone).toLocalDate()
            for (med in medications) {
                var day = today.minusDays(1)
                while (!day.isAfter(today.plusDays(DAYS_AHEAD))) {
                    if (MedicationSchedule.isDueOn(med.startDate, med.endDate, med.repeat, day)) {
                        val at = day.atTime(MedicationSchedule.parseTime(med.time)).atZone(zone).toInstant()
                        val key = doseKey(med.id, day)
                        when {
                            key in alreadyShown || answerKey(med.id, day) in answered -> Unit
                            now.isBefore(at) -> consider(at)
                            now.isBefore(at.plus(DOSE_GRACE)) -> due += HealthNotice.Dose(key, med.id, med.name, med.dosage, med.time)
                        }
                    }
                    day = day.plusDays(1)
                }
            }
        }

        if (settings.weightEnabled && lastWeight != null) {
            fun at(day: LocalDate) = day.atTime(WEIGHT_TIME).atZone(zone).toInstant()
            val first = lastWeight.plusMonths(1)
            if (now.isBefore(at(first))) {
                consider(at(first))
            } else {
                val today = now.atZone(zone).toLocalDate()
                var latest = first.plusDays(ChronoUnit.DAYS.between(first, today) / 7 * 7)
                if (at(latest).isAfter(now)) latest = latest.minusDays(7)
                val key = weighInKey(latest)
                if (key !in alreadyShown) due += HealthNotice.WeighIn(key, latest)
                consider(at(latest.plusDays(7)))
            }
        }
        return HealthPlan(due.sortedBy { it.key }, next)
    }

    fun doseKey(medicationId: String, day: LocalDate) = "dose:$medicationId:$day"
    fun weighInKey(day: LocalDate) = "weighin:$day"

    /** What the taken log holds for one dose; the caller builds the set from the owner's log. */
    fun answerKey(medicationId: String, day: LocalDate) = "$medicationId|$day"
}
