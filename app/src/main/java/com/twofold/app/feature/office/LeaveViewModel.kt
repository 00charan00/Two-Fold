package com.twofold.app.feature.office

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveEdit
import com.twofold.app.domain.model.LeaveKind
import com.twofold.app.domain.model.OfficeBoard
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

data class LeaveUiState(
    /** Everyone's leave, earliest first. */
    val leaves: List<Leave> = emptyList(),
    val myUid: String? = null,
    val partnerName: String? = null,
    val today: LocalDate,
    /** Working days of leave I have used in [today]'s year, per kind. */
    val usedThisYear: Map<LeaveKind, Int> = emptyMap(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class LeaveViewModel @Inject constructor(
    private val repository: OfficeRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    clock: Clock,
) : ViewModel() {

    private val today: LocalDate = LocalDate.now(clock)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** A one-off error message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    val state: StateFlow<LeaveUiState> = officeBoardFlow(repository, directory, holder)
        .map { board -> board.toState() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LeaveUiState(today = today))

    private fun OfficeBoard.toState() = LeaveUiState(
        leaves = leaves.sortedWith(compareBy<Leave> { it.startDate }.thenBy { it.endDate }.thenBy { it.id }),
        myUid = meUid,
        partnerName = partnerName,
        today = today,
        usedThisYear = leaveUsed(meUid, today.year),
        isLoading = false,
    )

    /** [onSaved] runs only when the leave was accepted, so the dialog stays open on an error. */
    fun add(edit: LeaveEdit, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.addLeave(edit)
                .onSuccess { onSaved() }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
        }
    }

    fun update(id: String, edit: LeaveEdit, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.updateLeave(id, edit)
                .onSuccess { onSaved() }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
        }
    }

    fun delete(id: String, onDeleted: () -> Unit) {
        viewModelScope.launch {
            repository.deleteLeave(id)
                .onSuccess { onDeleted() }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
        }
    }
}
