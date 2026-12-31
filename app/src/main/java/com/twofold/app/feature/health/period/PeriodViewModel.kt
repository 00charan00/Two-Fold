package com.twofold.app.feature.health.period

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.R
import com.twofold.app.domain.cycle.CycleEngine
import com.twofold.app.domain.cycle.PeriodDays
import com.twofold.app.domain.model.CycleSettings
import com.twofold.app.domain.model.DailyFlow
import com.twofold.app.domain.model.PeriodRecord
import com.twofold.app.domain.repository.PeriodRepository
import com.twofold.app.feature.health.healthMessageRes
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject

/** Everything the period screen shows, worked out from the logged periods. Nothing here is stored. */
data class PeriodUiState(
    val today: LocalDate,
    /** Newest first. */
    val periods: List<PeriodRecord> = emptyList(),
    /** The period that has started and not ended (within the 14 days an open period can last), if any. */
    val inProgress: PeriodRecord? = null,
    /** The period that covers today: [inProgress], or a closed one that includes today. */
    val coveringToday: PeriodRecord? = null,
    /** Day 1 is the first day of bleeding. */
    val dayNumber: Int? = null,
    val todayFlow: DailyFlow? = null,
    /** A period left open for more than 14 days: it must be given a last day from the History. */
    val staleOpen: PeriodRecord? = null,
    val lastStart: LocalDate? = null,
    /** The usual period length (from the logged periods, or her setting, or 5). */
    val usualDays: Int = 5,
    val isLoading: Boolean = true,
)

/** The pure part of the screen state, so it can be tested without any Android or coroutines. */
internal fun buildPeriodState(periods: List<PeriodRecord>, settings: CycleSettings?, today: LocalDate): PeriodUiState {
    val engine = CycleEngine(periods, settings?.avgCycleLength ?: 28, settings?.avgPeriodLength ?: 5)
    val sorted = engine.periods
    val inProgress = if (engine.isOngoing(today)) sorted.last() else null
    val open = sorted.lastOrNull { it.end == null }
    val covering = inProgress ?: engine.periodOn(today)
    val first = covering?.let { runCatching { LocalDate.parse(it.start) }.getOrNull() }
    return PeriodUiState(
        today = today,
        periods = sorted.sortedByDescending { it.start },
        inProgress = inProgress,
        coveringToday = covering,
        dayNumber = first?.let { (ChronoUnit.DAYS.between(it, today) + 1).toInt() },
        todayFlow = covering?.let { PeriodDays.flowOn(it, today) },
        staleOpen = open?.takeIf { it != inProgress },
        lastStart = engine.lastStart,
        usualDays = engine.stats.avgPeriod,
        isLoading = false,
    )
}

@HiltViewModel
class PeriodViewModel @Inject constructor(
    private val repository: PeriodRepository,
    clock: Clock,
) : ViewModel() {

    private val today: LocalDate = LocalDate.now(clock)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** A one-off message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    /** The reason the open edit dialog could not save, shown inside the dialog. */
    private val _dialogError = MutableStateFlow<Int?>(null)
    val dialogError: StateFlow<Int?> = _dialogError

    val state: StateFlow<PeriodUiState> = combine(repository.observePeriods(), repository.observeSettings()) { periods, settings ->
        buildPeriodState(periods, settings, today)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PeriodUiState(today = today))

    fun clearDialogError() {
        _dialogError.value = null
    }

    /** "Period started today": an open period that begins today. */
    fun startToday() {
        viewModelScope.launch {
            repository.save(PeriodRecord(id = UUID.randomUUID().toString(), start = today.toString()))
                .onSuccess { messageChannel.send(R.string.period_snack_started) }
                .onFailure { messageChannel.send(it.healthMessageRes()) }
        }
    }

    /** "Period ended today": moves the end of the period in progress (or the latest one started in the last 14 days) to today. */
    fun endToday() {
        viewModelScope.launch {
            val ended = PeriodDays.endedOn(state.value.periods, today)
            if (ended == null) {
                messageChannel.send(R.string.health_err_not_found)
                return@launch
            }
            repository.save(ended)
                .onSuccess { messageChannel.send(R.string.period_snack_ended) }
                .onFailure { messageChannel.send(it.healthMessageRes()) }
        }
    }

    /** Records the flow of one day. A day next to a period joins it; a lone day starts a new one (see [PeriodDays.setDay]). */
    fun setFlow(date: LocalDate, flow: DailyFlow) {
        viewModelScope.launch {
            val current = state.value
            repository.recordDay(current.periods, date, flow, today, current.usualDays)?.let { messageChannel.send(it) }
        }
    }

    /** Saves a period from the edit dialog. [onSaved] runs only when it was accepted, so the dialog stays open on an error. */
    fun save(period: PeriodRecord, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.save(period)
                .onSuccess {
                    _dialogError.value = null
                    messageChannel.send(R.string.period_snack_saved)
                    onSaved()
                }
                .onFailure { _dialogError.value = it.healthMessageRes() }
        }
    }

    fun delete(id: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.delete(id)
                .onSuccess {
                    messageChannel.send(R.string.period_snack_deleted)
                    onDeleted()
                }
                .onFailure {
                    // Shown in the open edit dialog if there is one, and always as a message (the history card has no dialog).
                    _dialogError.value = it.healthMessageRes()
                    messageChannel.send(it.healthMessageRes())
                }
        }
    }
}
