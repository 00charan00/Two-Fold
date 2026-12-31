package com.twofold.app.domain.insights

import com.twofold.app.domain.cycle.CycleEngine
import com.twofold.app.domain.model.PeriodRecord
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/** How far back the insights look. The label shown to the user comes from `strings.xml`. */
enum class InsightRange {
    ONE_MONTH, THREE_MONTHS, SIX_MONTHS, ONE_YEAR, ALL;

    fun start(today: LocalDate): LocalDate? = when (this) {
        ONE_MONTH -> today.minusMonths(1); THREE_MONTHS -> today.minusMonths(3)
        SIX_MONTHS -> today.minusMonths(6); ONE_YEAR -> today.minusYears(1); ALL -> null
    }
}

data class SeriesPoint(val label: String, val value: Float)

/** A plain-language finding, as data. The screen writes the sentence from `strings.xml`; ties never name a winner. */
sealed interface InsightNote {
    /** Nothing completed in range yet: log at least [needed] periods. */
    data class NeedMorePeriods(val needed: Int) : InsightNote

    /** Fewer completed cycles than [needed], so no conclusions yet. */
    data class FewCycles(val have: Int, val needed: Int) : InsightNote

    data class AverageCycle(val average: Int, val shortest: Int, val longest: Int) : InsightNote

    /** Cycle lengths stay within [spreadDays] days of each other. */
    data class Consistent(val spreadDays: Int) : InsightNote

    /** Cycle lengths differ by [spreadDays] days, so predictions are less certain. */
    data class Varies(val spreadDays: Int) : InsightNote
}

data class InsightsResult(
    val cycleLengths: List<SeriesPoint>,
    val periodDurations: List<SeriesPoint>,
    val avgCycle: Int?, val avgPeriod: Int?, val shortest: Int?, val longest: Int?,
    /** Period flow name (`MEDIUM`, ...) -> how many periods in range had it as their headline flow. */
    val flowPattern: List<Pair<String, Int>>,
    /** Periods logged per month in range. */
    val monthlyActivity: List<SeriesPoint>,
    val notes: List<InsightNote>,
    val enoughForCycleInsights: Boolean,
)

/** Cycle and period trends only. Nothing here is editable: both partners see the same numbers, worked out on each phone. */
object InsightsCalculator {
    const val MIN_CYCLES_FOR_INSIGHTS = 3
    const val CONSISTENT_SPREAD_DAYS = 4

    fun compute(
        periods: List<PeriodRecord>,
        range: InsightRange,
        today: LocalDate = LocalDate.now(),
        defaultCycle: Int = 28,
        defaultPeriod: Int = 5,
    ): InsightsResult {
        val from = range.start(today)
        fun inRange(date: String): Boolean {
            val d = runCatching { LocalDate.parse(date) }.getOrNull() ?: return false
            return (from == null || !d.isBefore(from)) && !d.isAfter(today)
        }
        val engine = CycleEngine(periods, defaultCycle, defaultPeriod)
        val starts = engine.periods.map { LocalDate.parse(it.start) }

        // Cycle length for the cycle *ending* at each start; only valid lengths, filtered by range of the later start.
        val cycles = starts.zipWithNext().filter { (a, b) ->
            ChronoUnit.DAYS.between(a, b).toInt() in CycleEngine.MIN_VALID_CYCLE..CycleEngine.MAX_VALID_CYCLE && inRange(b.toString())
        }.map { (a, b) -> b to ChronoUnit.DAYS.between(a, b).toInt() }
        val cycleSeries = cycles.map { SeriesPoint("${it.first.monthValue}/${it.first.dayOfMonth}", it.second.toFloat()) }

        val durations = engine.periods.filter { inRange(it.start) && it.end != null }.map {
            SeriesPoint(it.start.substring(5), (ChronoUnit.DAYS.between(LocalDate.parse(it.start), LocalDate.parse(it.end!!)) + 1).toFloat())
        }

        val flow = engine.periods.filter { inRange(it.start) }.groupingBy { it.flow }.eachCount().toList()

        // Monthly tracking activity: number of logged periods per month.
        val activity = linkedMapOf<YearMonth, Int>()
        engine.periods.forEach { p ->
            if (inRange(p.start)) YearMonth.from(LocalDate.parse(p.start)).let { activity[it] = (activity[it] ?: 0) + 1 }
        }
        val activitySeries = activity.toSortedMap().map { SeriesPoint("${it.key.monthValue}/${it.key.year % 100}", it.value.toFloat()) }

        val lens = cycles.map { it.second }
        val enough = lens.size >= MIN_CYCLES_FOR_INSIGHTS
        val notes = buildList<InsightNote> {
            if (lens.isEmpty()) add(InsightNote.NeedMorePeriods(MIN_CYCLES_FOR_INSIGHTS))
            else if (!enough) add(InsightNote.FewCycles(lens.size, MIN_CYCLES_FOR_INSIGHTS))
            else {
                val spread = lens.max() - lens.min()
                add(InsightNote.AverageCycle(Math.round(lens.average()).toInt(), lens.min(), lens.max()))
                add(if (spread <= CONSISTENT_SPREAD_DAYS) InsightNote.Consistent(spread) else InsightNote.Varies(spread))
            }
        }
        return InsightsResult(
            cycleSeries, durations,
            lens.takeIf { it.isNotEmpty() }?.average()?.let { Math.round(it).toInt() },
            durations.takeIf { it.isNotEmpty() }?.map { it.value }?.average()?.let { Math.round(it).toInt() },
            lens.minOrNull(), lens.maxOrNull(), flow, activitySeries, notes, enough,
        )
    }
}
