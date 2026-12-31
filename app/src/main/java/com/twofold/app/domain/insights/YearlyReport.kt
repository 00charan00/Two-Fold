package com.twofold.app.domain.insights

import com.twofold.app.domain.cycle.CycleEngine
import com.twofold.app.domain.model.PeriodRecord
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Periods logged in one month (1 = January). */
data class MonthCount(val month: Int, val count: Int)

/** A line of the yearly summary, as data. The screen writes the sentence from `strings.xml`. */
sealed interface YearlyHighlight {
    data class PeriodsLogged(val count: Int) : YearlyHighlight
    data class CycleRange(val shortest: Int, val longest: Int) : YearlyHighlight

    /** Only given when one month clearly stands out; a tie never names a winner. */
    data class MostActiveMonth(val month: Int) : YearlyHighlight
}

data class YearlyReportData(
    val year: Int,
    val totalPeriods: Int,
    val avgCycle: Int?,
    val avgPeriod: Int?,
    val monthlyOverview: List<MonthCount>,
    val highlights: List<YearlyHighlight>,
    val hasData: Boolean,
)

/** Cycle and period trends for one year. Calculated from the logged periods, so both partners see the same report. */
object YearlyReport {
    fun years(periods: List<PeriodRecord>, today: LocalDate = LocalDate.now()): List<Int> {
        val all = periods.mapNotNull { runCatching { LocalDate.parse(it.start).year }.getOrNull() }
        return (all + today.year).distinct().sortedDescending()
    }

    fun compute(allPeriods: List<PeriodRecord>, year: Int, defaultCycle: Int = 28, defaultPeriod: Int = 5): YearlyReportData {
        fun inYear(s: String) = runCatching { LocalDate.parse(s).year == year }.getOrDefault(false)
        val periods = allPeriods.filter { inYear(it.start) }
        val engine = CycleEngine(allPeriods, defaultCycle, defaultPeriod)
        val starts = engine.periods.map { LocalDate.parse(it.start) }
        val cycles = starts.zipWithNext().filter { (a, b) ->
            b.year == year && ChronoUnit.DAYS.between(a, b).toInt() in CycleEngine.MIN_VALID_CYCLE..CycleEngine.MAX_VALID_CYCLE
        }.map { (a, b) -> ChronoUnit.DAYS.between(a, b).toInt() }
        val durations = periods.mapNotNull { p -> p.end?.let { (ChronoUnit.DAYS.between(LocalDate.parse(p.start), LocalDate.parse(it)) + 1).toInt() } }

        val monthly = (1..12).map { m -> MonthCount(m, periods.count { LocalDate.parse(it.start).monthValue == m }) }
        val highlights = buildList<YearlyHighlight> {
            if (periods.isNotEmpty()) add(YearlyHighlight.PeriodsLogged(periods.size))
            if (cycles.size >= 2) add(YearlyHighlight.CycleRange(cycles.min(), cycles.max()))
            // Only name a "most active" month when it genuinely stands out (not on a tie).
            monthly.sortedByDescending { it.count }.let { s -> s.firstOrNull()?.takeIf { it.count > 0 && it.count > (s.getOrNull(1)?.count ?: 0) } }
                ?.let { add(YearlyHighlight.MostActiveMonth(it.month)) }
        }
        return YearlyReportData(
            year, periods.size,
            cycles.takeIf { it.isNotEmpty() }?.average()?.let { Math.round(it).toInt() },
            durations.takeIf { it.isNotEmpty() }?.average()?.let { Math.round(it).toInt() },
            monthly, highlights, hasData = periods.isNotEmpty(),
        )
    }
}
