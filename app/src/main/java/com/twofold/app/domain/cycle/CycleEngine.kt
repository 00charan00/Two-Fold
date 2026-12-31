package com.twofold.app.domain.cycle

import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.Phase
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.roundToInt

/** How much the numbers can be trusted. The words shown to the user come from `strings.xml`, not from here. */
enum class Confidence { NONE, LOW, MEDIUM, HIGH }

data class CycleStats(
    val cycleLengths: List<Int>,          // between consecutive period starts (valid only)
    val periodLengths: List<Int>,         // days, inclusive
    val avgCycle: Int,
    val avgPeriod: Int,
    val shortestCycle: Int?,
    val longestCycle: Int?,
    val confidence: Confidence,
    val usingDefaults: Boolean,
)

data class PredictedPeriod(val start: LocalDate, val end: LocalDate)

data class PhaseInfo(
    val phase: Phase,
    val cycleDay: Int,
    val cycleLength: Int,
    val daysUntilNextPhase: Int,
    val nextPhase: Phase,
    /** true when the phase is derived from predictions rather than a logged period covering it. */
    val estimated: Boolean,
)

/**
 * Pure, side-effect free cycle maths. Everything produced here is an *estimate*; callers must label it so
 * and must never turn predictions into period records automatically.
 */
class CycleEngine(
    periods: List<PeriodRecord>,
    private val defaultCycle: Int = 28,
    private val defaultPeriod: Int = 5,
) {
    companion object {
        const val MIN_VALID_CYCLE = 15
        const val MAX_VALID_CYCLE = 60
        const val LUTEAL_DAYS = 14
        const val RECENT_WINDOW = 6
    }

    /** Sorted, de-duplicated by start date. */
    val periods: List<PeriodRecord> = periods
        .filter { runCatching { LocalDate.parse(it.start) }.isSuccess }
        .sortedBy { it.start }
        .distinctBy { it.start }

    private fun PeriodRecord.startDate() = LocalDate.parse(start)
    private fun PeriodRecord.endDate() = end?.let { LocalDate.parse(it) }

    val stats: CycleStats by lazy { computeStats() }

    private fun computeStats(): CycleStats {
        val starts = periods.map { it.startDate() }
        val lengths = starts.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b).toInt() }
            .filter { it in MIN_VALID_CYCLE..MAX_VALID_CYCLE }
        val pLengths = periods.mapNotNull { p ->
            p.endDate()?.let { ChronoUnit.DAYS.between(p.startDate(), it).toInt() + 1 }
        }.filter { it in 1..14 }
        val recent = lengths.takeLast(RECENT_WINDOW)
        val avgCycle = if (recent.isEmpty()) defaultCycle else recent.average().roundToInt()
        val avgPeriod = if (pLengths.isEmpty()) defaultPeriod else pLengths.takeLast(RECENT_WINDOW).average().roundToInt()
        val spread = if (lengths.size >= 2) (lengths.max() - lengths.min()) else 0
        val confidence = when {
            lengths.isEmpty() -> if (periods.isEmpty()) Confidence.NONE else Confidence.LOW
            lengths.size < 3 -> Confidence.LOW
            lengths.size < 5 || spread > 7 -> Confidence.MEDIUM
            else -> Confidence.HIGH
        }
        return CycleStats(
            lengths, pLengths, avgCycle, avgPeriod, lengths.minOrNull(), lengths.maxOrNull(),
            confidence, usingDefaults = lengths.isEmpty(),
        )
    }

    val lastStart: LocalDate? get() = periods.lastOrNull()?.startDate()

    /** The period (if any) covering [date], using the one shared rule in [PeriodDays.bounds]. */
    fun periodOn(date: LocalDate): PeriodRecord? = periods.firstOrNull { p -> PeriodDays.bounds(p, stats.avgPeriod)?.contains(date) == true }

    fun isOngoing(today: LocalDate): Boolean {
        val p = periods.lastOrNull() ?: return false
        return p.end == null && !today.isBefore(p.startDate()) && ChronoUnit.DAYS.between(p.startDate(), today) < 14
    }

    /** Predicted upcoming periods strictly after the last logged start. */
    fun predictedPeriods(count: Int = 6): List<PredictedPeriod> {
        val last = lastStart ?: return emptyList()
        val len = stats.avgCycle.toLong()
        val dur = (stats.avgPeriod - 1).toLong()
        return (1..count).map { i ->
            val s = last.plusDays(len * i)
            PredictedPeriod(s, s.plusDays(dur))
        }
    }

    /**
     * The next predicted period after the last logged start. If it is long past with no log it stays visible as
     * overdue rather than inventing new cycles. [today] is kept for callers that want to compare against it.
     */
    @Suppress("UNUSED_PARAMETER")
    fun nextPrediction(today: LocalDate): PredictedPeriod? {
        val last = lastStart ?: return null
        val s = last.plusDays(stats.avgCycle.toLong())
        return PredictedPeriod(s, s.plusDays((stats.avgPeriod - 1).toLong()))
    }

    fun daysUntilNextPeriod(today: LocalDate): Int? =
        nextPrediction(today)?.let { ChronoUnit.DAYS.between(today, it.start).toInt() }

    /**
     * EDUCATIONAL ONLY. A rough ovulation guess (next period minus 14 days) used for the calendar tint and phase labels.
     * Ovulation timing varies between people and between cycles, so this is never a guide to contraception: use
     * [FertilityEstimator] (recognised calendar methods) for fertility awareness.
     */
    fun ovulationFor(cycleStart: LocalDate): LocalDate =
        cycleStart.plusDays((stats.avgCycle - LUTEAL_DAYS).toLong())

    fun fertileWindowFor(cycleStart: LocalDate): ClosedRange<LocalDate> {
        val ov = ovulationFor(cycleStart)
        return ov.minusDays(5)..ov.plusDays(1)
    }

    /** Cycle start dates (actual + predicted) used to place ovulation markers on the calendar. */
    private fun cycleStarts(): List<LocalDate> =
        periods.map { it.startDate() } + predictedPeriods(12).map { it.start }

    fun isEstimatedOvulation(date: LocalDate): Boolean {
        if (periods.isEmpty()) return false
        return cycleStarts().any { ovulationFor(it) == date }
    }

    fun isFertile(date: LocalDate): Boolean {
        if (periods.isEmpty()) return false
        return cycleStarts().any { date in fertileWindowFor(it) }
    }

    fun isPredictedPeriodDay(date: LocalDate): Boolean =
        predictedPeriods(12).any { !date.isBefore(it.start) && !date.isAfter(it.end) } && periodOn(date) == null

    /** Phase for any date (past or future). Returns null when there is no history at all. */
    fun phaseOn(date: LocalDate): PhaseInfo? {
        val starts = periods.map { it.startDate() }
        if (starts.isEmpty()) return null
        val len = stats.avgCycle
        // Anchor on the latest actual start <= date; otherwise project forward/backward by whole cycles.
        val anchor = starts.lastOrNull { !it.isAfter(date) }
            ?: starts.first().minusDays(len.toLong() * (ChronoUnit.DAYS.between(date, starts.first()) / len + 1))
        var offset = ChronoUnit.DAYS.between(anchor, date).toInt()
        val actualCycleLen = starts.firstOrNull { it.isAfter(anchor) }
            ?.let { ChronoUnit.DAYS.between(anchor, it).toInt() }
        val estimated = actualCycleLen == null || actualCycleLen !in MIN_VALID_CYCLE..MAX_VALID_CYCLE || offset >= len
        val cycleLen = if (actualCycleLen != null && actualCycleLen in MIN_VALID_CYCLE..MAX_VALID_CYCLE) actualCycleLen else len
        if (actualCycleLen == null) offset %= len
        val day = offset + 1
        val periodLen = stats.avgPeriod
        val ovDay = cycleLen - LUTEAL_DAYS + 1 // cycle day of ovulation
        val ovStart = ovDay - 1
        val ovEnd = ovDay + 1
        val phase = when {
            day <= periodLen -> Phase.MENSTRUAL
            day < ovStart -> Phase.FOLLICULAR
            day <= ovEnd -> Phase.OVULATION
            else -> Phase.LUTEAL
        }
        val (boundary, next) = when (phase) {
            Phase.MENSTRUAL -> (periodLen + 1) to Phase.FOLLICULAR
            Phase.FOLLICULAR -> ovStart to Phase.OVULATION
            Phase.OVULATION -> (ovEnd + 1) to Phase.LUTEAL
            Phase.LUTEAL -> (cycleLen + 1) to Phase.MENSTRUAL
        }
        val loggedMenstrual = phase == Phase.MENSTRUAL && periodOn(date) != null
        return PhaseInfo(phase, day, cycleLen, (boundary - day).coerceAtLeast(0), next, estimated && !loggedMenstrual)
    }
}
