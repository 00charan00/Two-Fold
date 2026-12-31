package com.twofold.app.feature.health.insights

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.domain.insights.InsightRange
import com.twofold.app.domain.insights.InsightsCalculator
import com.twofold.app.domain.insights.InsightsResult
import com.twofold.app.domain.insights.YearlyReport
import com.twofold.app.domain.insights.YearlyReportData
import com.twofold.app.domain.model.CycleSettings
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.repository.PeriodRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** Which part of the insights is shown. */
enum class InsightsMode { TRENDS, YEARLY }

data class InsightsUiState(
    val isLoading: Boolean = true,
    val mode: InsightsMode = InsightsMode.TRENDS,
    val range: InsightRange = InsightRange.SIX_MONTHS,
    val year: Int,
    val years: List<Int> = emptyList(),
    val trends: InsightsResult? = null,
    val yearly: YearlyReportData? = null,
    val hasAnyPeriod: Boolean = false,
)

/** The pure part: everything on screen is worked out from the logged periods, so both partners see the same numbers. */
internal fun buildInsightsState(
    periods: List<PeriodRecord>,
    settings: CycleSettings?,
    mode: InsightsMode,
    range: InsightRange,
    year: Int,
    today: LocalDate,
): InsightsUiState {
    val cycle = settings?.avgCycleLength ?: 28
    val period = settings?.avgPeriodLength ?: 5
    val years = YearlyReport.years(periods, today)
    val shownYear = if (year in years) year else years.first()
    return InsightsUiState(
        isLoading = false,
        mode = mode,
        range = range,
        year = shownYear,
        years = years,
        trends = InsightsCalculator.compute(periods, range, today, cycle, period),
        yearly = YearlyReport.compute(periods, shownYear, cycle, period),
        hasAnyPeriod = periods.isNotEmpty(),
    )
}

@HiltViewModel
class InsightsViewModel @Inject constructor(
    repository: PeriodRepository,
    clock: Clock,
) : ViewModel() {

    private val today: LocalDate = LocalDate.now(clock)
    private val mode = MutableStateFlow(InsightsMode.TRENDS)
    private val range = MutableStateFlow(InsightRange.SIX_MONTHS)
    private val year = MutableStateFlow(today.year)

    val state: StateFlow<InsightsUiState> = combine(
        repository.observePeriods(), repository.observeSettings(), mode, range, year,
    ) { periods, settings, m, r, y -> buildInsightsState(periods, settings, m, r, y, today) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), InsightsUiState(year = today.year))

    fun setMode(value: InsightsMode) { mode.value = value }
    fun setRange(value: InsightRange) { range.value = value }
    fun setYear(value: Int) { year.value = value }
}
