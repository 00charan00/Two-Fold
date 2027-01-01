package com.twofold.app.feature.office

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.Leave
import com.twofold.app.domain.model.LeaveAllowanceEdit
import com.twofold.app.domain.model.LeaveEdit
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.repository.OfficeRepository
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
import javax.inject.Inject

data class LeaveUiState(
    /** Everyone's leave, earliest first. */
    val leaves: List<Leave> = emptyList(),
    val myUid: String? = null,
    val partnerUid: String? = null,
    val partnerName: String? = null,
    val today: LocalDate,
    /** The calendar year the balances are shown for. */
    val year: Int,
    /** Both people's schedules, leave and yearly allowances: the balances and the over-balance warning come from it. */
    val board: OfficeBoard = OfficeBoard.EMPTY,
    val isLoading: Boolean = true,
) {
    /** How far back and forward the year switcher goes. */
    val canGoBack: Boolean get() = year > today.year - YEARS_BACK
    val canGoForward: Boolean get() = year < today.year + YEARS_FORWARD

    companion object {
        const val YEARS_BACK = 5
        const val YEARS_FORWARD = 1
    }
}

@HiltViewModel
class LeaveViewModel @Inject constructor(
    private val repository: OfficeRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    clock: Clock,
) : ViewModel() {

    private val today: LocalDate = LocalDate.now(clock)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)
    private val year = MutableStateFlow(today.year)

    /** A one-off error message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    val state: StateFlow<LeaveUiState> = combine(officeBoardFlow(repository, directory, holder), year) { board, shownYear ->
        board.toState(shownYear)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LeaveUiState(today = today, year = today.year))

    private fun OfficeBoard.toState(shownYear: Int) = LeaveUiState(
        leaves = leaves.sortedWith(compareBy<Leave> { it.startDate }.thenBy { it.endDate }.thenBy { it.id }),
        myUid = meUid,
        partnerUid = partnerUid,
        partnerName = partnerName,
        today = today,
        year = shownYear,
        board = this,
        isLoading = false,
    )

    /** Moves the balances to the previous (-1) or next (+1) year, within the switcher's range. */
    fun stepYear(by: Int) {
        val next = year.value + by
        if (next in (today.year - LeaveUiState.YEARS_BACK)..(today.year + LeaveUiState.YEARS_FORWARD)) year.value = next
    }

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

    /** Saves my leave days (and which types my office has) for [forYear]. */
    fun saveAllowance(forYear: Int, edit: LeaveAllowanceEdit, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.saveAllowance(forYear, edit)
                .onSuccess { onSaved() }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
        }
    }
}
