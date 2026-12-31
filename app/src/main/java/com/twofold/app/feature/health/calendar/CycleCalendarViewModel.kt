package com.twofold.app.feature.health.calendar

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.domain.cycle.CycleEngine
import com.twofold.app.domain.model.CycleSettings
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.model.SessionState
import com.twofold.app.domain.repository.CycleDisplaySettings
import com.twofold.app.domain.repository.PeriodRepository
import com.twofold.app.domain.repository.SessionRepository
import com.twofold.app.feature.health.period.recordDay
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** What the calendar screen needs. The grid itself is worked out from this by `CycleCalendar` (pure and tested). */
data class CalendarUiState(
    val today: LocalDate,
    val periods: List<PeriodRecord> = emptyList(),
    val settings: CycleSettings? = null,
    /** Safe days are an estimate, off until she switches them on, and kept on this phone only. */
    val safeDays: Boolean = false,
    /** The usual period length, as the period editing rule needs it. */
    val usualDays: Int = 5,
    val isLoading: Boolean = true,
)

@HiltViewModel
@OptIn(ExperimentalCoroutinesApi::class)
class CycleCalendarViewModel @Inject constructor(
    session: SessionRepository,
    private val repository: PeriodRepository,
    private val display: CycleDisplaySettings,
    clock: Clock,
) : ViewModel() {

    private val today: LocalDate = LocalDate.now(clock)
    private val uid: Flow<String> = session.session
        .map { (it as? SessionState.Paired)?.me?.uid }
        .filterNotNull()
        .distinctUntilChanged()
    private var currentUid: String? = null
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** A one-off message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    val state: StateFlow<CalendarUiState> = combine(
        repository.observePeriods(),
        repository.observeSettings(),
        uid.flatMapLatest { id -> currentUid = id; display.safeDaysEnabled(id) },
    ) { periods, settings, safe ->
        CalendarUiState(
            today = today,
            periods = periods,
            settings = settings,
            safeDays = safe,
            usualDays = CycleEngine(periods, settings?.avgCycleLength ?: 28, settings?.avgPeriodLength ?: 5).stats.avgPeriod,
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalendarUiState(today = today))

    /** Records [flow] for [date] (a day away from every period starts a new one; see `PeriodDays.setDay`). */
    fun setFlow(date: LocalDate, flow: DailyFlow) = edit(date, flow)

    /** Takes [date] out of its period. */
    fun clearDay(date: LocalDate) = edit(date, null)

    private fun edit(date: LocalDate, flow: DailyFlow?) {
        viewModelScope.launch {
            val current = state.value
            repository.recordDay(current.periods, date, flow, today, current.usualDays)?.let { messageChannel.send(it) }
        }
    }

    fun setSafeDays(enabled: Boolean) {
        val id = currentUid ?: return
        viewModelScope.launch { display.setSafeDaysEnabled(id, enabled) }
    }
}
