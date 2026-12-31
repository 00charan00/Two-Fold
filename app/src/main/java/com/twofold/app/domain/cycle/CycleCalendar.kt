package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.CycleSettings
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.Phase
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/**
 * What one calendar day shows. Only logged periods are facts; everything else here is an ESTIMATE and the screen labels
 * it so. A day that is filled (logged period, predicted period, estimated ovulation) carries no [phase], because the
 * fill already says what it is; phases are only ever drawn as a thin bar (a tint looked like "predicted").
 */
data class DayMarks(
    val date: LocalDate,
    val inMonth: Boolean,
    val isToday: Boolean,
    /** A period day that has happened (today or earlier): the person logged it. */
    val logged: Boolean,
    /** The flow recorded for this logged day; null when none was recorded for it. */
    val flow: DailyFlow?,
    /** An expected period day: later than today. Never saved as a record. */
    val predicted: Boolean,
    val ovulation: Boolean,
    val phase: Phase?,
    /** Only when safe days are switched on and an estimate is available. */
    val fertile: Boolean,
    val safe: Boolean,
)

/** Today's fertility status, only produced when the person switched safe days on. */
data class FertilityView(
    val availability: FertilityAvailability,
    val method: FertilityMethod?,
    /** Today is a safe day: outside the window and not a logged or predicted period day. */
    val todaySafe: Boolean,
    val todayFertile: Boolean,
    val todayIsPeriod: Boolean,
    /** The run of safe days that includes today, or the next run within 60 days. Null when there is none to show. */
    val nextSafeStart: LocalDate?,
    val nextSafeEnd: LocalDate?,
)

data class CycleSummary(
    val hasHistory: Boolean,
    /** The expected start of the next period (an estimate), or null with no history. */
    val nextStart: LocalDate?,
    val nextEnd: LocalDate?,
    /** Days from today to [nextStart]; negative once it is overdue. */
    val daysUntil: Int?,
    val confidence: Confidence,
    val avgCycle: Int,
    val avgPeriod: Int,
    /** True while the averages are the defaults rather than worked out from logged cycles. */
    val usingDefaults: Boolean,
    val todayPhase: PhaseInfo?,
    val fertility: FertilityView?,
)

object CycleCalendar {
    /** Months of weeks for the grid, each week starting on [firstDay]. Days outside [month] are marked `inMonth = false`. */
    fun month(
        month: YearMonth,
        firstDay: DayOfWeek,
        periods: List<PeriodRecord>,
        settings: CycleSettings?,
        today: LocalDate,
        safeDays: Boolean,
    ): List<List<DayMarks>> {
        val engine = engineOf(periods, settings)
        val assessment = if (safeDays) FertilityEstimator.assess(periods, today) else null
        val firstStart = engine.periods.firstOrNull()?.let { LocalDate.parse(it.start) }

        val gridStart = month.atDay(1).with(TemporalAdjusters.previousOrSame(firstDay))
        val gridEnd = month.atEndOfMonth().with(TemporalAdjusters.nextOrSame(firstDay.minus(1)))
        val days = generateSequence(gridStart) { it.plusDays(1) }.takeWhile { !it.isAfter(gridEnd) }.toList()

        return days.map { date ->
            val period = engine.periodOn(date)
            val logged = period != null && !date.isAfter(today)
            // Days after today in a period still in progress are only expected, so they show as predicted.
            val predicted = !logged && (period != null || (!date.isBefore(today) && engine.isPredictedPeriodDay(date)))
            val ovulation = firstStart != null && !date.isBefore(firstStart) && engine.isEstimatedOvulation(date)
            val phase = if (!logged && !predicted && !ovulation && firstStart != null && !date.isBefore(firstStart)) {
                engine.phaseOn(date)?.phase
            } else {
                null
            }
            val usable = assessment?.takeIf { it.availability == FertilityAvailability.AVAILABLE }
            val fertile = usable != null && usable.fertilityOn(date) == FertilityEstimate.POTENTIALLY_FERTILE
            val safe = usable != null && !fertile && isSafeDay(usable, engine, date)
            DayMarks(
                date = date,
                inMonth = YearMonth.from(date) == month,
                isToday = date == today,
                logged = logged,
                flow = if (logged) PeriodDays.flowOn(period, date) else null,
                predicted = predicted,
                ovulation = ovulation,
                phase = phase,
                fertile = fertile,
                safe = safe,
            ).let { if (it.logged || it.predicted) it.copy(fertile = false, safe = false) else it }
        }.chunked(7)
    }

    fun summary(periods: List<PeriodRecord>, settings: CycleSettings?, today: LocalDate, safeDays: Boolean): CycleSummary {
        val engine = engineOf(periods, settings)
        val next = engine.nextPrediction(today)
        val fertility = if (safeDays) fertilityView(periods, engine, today) else null
        return CycleSummary(
            hasHistory = engine.periods.isNotEmpty(),
            nextStart = next?.start,
            nextEnd = next?.end,
            daysUntil = next?.let { ChronoUnit.DAYS.between(today, it.start).toInt() },
            confidence = engine.stats.confidence,
            avgCycle = engine.stats.avgCycle,
            avgPeriod = engine.stats.avgPeriod,
            usingDefaults = engine.stats.usingDefaults,
            todayPhase = engine.phaseOn(today),
            fertility = fertility,
        )
    }

    private fun fertilityView(periods: List<PeriodRecord>, engine: CycleEngine, today: LocalDate): FertilityView {
        val assessment = FertilityEstimator.assess(periods, today)
        if (assessment.availability != FertilityAvailability.AVAILABLE) {
            return FertilityView(assessment.availability, null, false, false, false, null, null)
        }
        fun safe(d: LocalDate) = isSafeDay(assessment, engine, d)
        val todaySafe = safe(today)
        val start = if (todaySafe) today else (1..NEXT_SAFE_LOOKAHEAD).map { today.plusDays(it.toLong()) }.firstOrNull(::safe)
        val end = start?.let { s -> generateSequence(s) { it.plusDays(1) }.takeWhile { safe(it) }.last() }
        return FertilityView(
            availability = assessment.availability,
            method = assessment.method,
            todaySafe = todaySafe,
            todayFertile = assessment.fertilityOn(today) == FertilityEstimate.POTENTIALLY_FERTILE,
            todayIsPeriod = engine.periodOn(today) != null || engine.isPredictedPeriodDay(today),
            nextSafeStart = start,
            nextSafeEnd = end,
        )
    }

    private fun engineOf(periods: List<PeriodRecord>, settings: CycleSettings?) =
        CycleEngine(periods, settings?.avgCycleLength ?: 28, settings?.avgPeriodLength ?: 5)

    private const val NEXT_SAFE_LOOKAHEAD = 60
}
