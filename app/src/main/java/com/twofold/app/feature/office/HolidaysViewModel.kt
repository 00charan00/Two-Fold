package com.twofold.app.feature.office

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.domain.model.Holiday
import com.twofold.app.domain.repository.OfficeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

data class HolidaysUiState(
    /** Soonest first. */
    val holidays: List<Holiday> = emptyList(),
    val today: LocalDate,
    val isLoading: Boolean = true,
)

@HiltViewModel
class HolidaysViewModel @Inject constructor(
    private val repository: OfficeRepository,
    clock: Clock,
) : ViewModel() {

    private val today: LocalDate = LocalDate.now(clock)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** A one-off error message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    val state: StateFlow<HolidaysUiState> = repository.observeHolidays()
        .map { list ->
            HolidaysUiState(
                holidays = list.sortedWith(compareBy<Holiday> { it.date }.thenBy { it.name }.thenBy { it.id }),
                today = today,
                isLoading = false,
            )
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HolidaysUiState(today = today))

    /** [onSaved] runs only when the holiday was accepted, so the dialog stays open on a validation error. */
    fun add(date: LocalDate, name: String, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.addHoliday(date, name)
                .onSuccess { onSaved() }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
        }
    }

    fun update(id: String, date: LocalDate, name: String, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.updateHoliday(id, date, name)
                .onSuccess { onSaved() }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
        }
    }

    fun delete(id: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteHoliday(id)
                .onSuccess { onDeleted() }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
        }
    }
}
