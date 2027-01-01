package com.twofold.app.feature.office

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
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
    /** My own holidays, soonest first. */
    val mine: List<Holiday> = emptyList(),
    /** My partner's holidays (they work at a different office), soonest first. Read-only here. */
    val partner: List<Holiday> = emptyList(),
    val partnerName: String? = null,
    val today: LocalDate,
    val isLoading: Boolean = true,
)

@HiltViewModel
class HolidaysViewModel @Inject constructor(
    private val repository: OfficeRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    clock: Clock,
) : ViewModel() {

    private val today: LocalDate = LocalDate.now(clock)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** A one-off error message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    val state: StateFlow<HolidaysUiState> = officeBoardFlow(repository, directory, holder)
        .map { board ->
            val order = compareBy<Holiday> { it.date }.thenBy { it.name }.thenBy { it.id }
            HolidaysUiState(
                mine = board.holidaysOf(board.meUid).sortedWith(order),
                partner = board.holidaysOf(board.partnerUid).sortedWith(order),
                partnerName = board.partnerName,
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
