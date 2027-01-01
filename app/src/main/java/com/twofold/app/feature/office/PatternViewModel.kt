package com.twofold.app.feature.office

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.PatternPeriod
import com.twofold.app.domain.model.PatternPeriodEdit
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

data class PatternUiState(
    /** False until the office data has loaded. */
    val loaded: Boolean = false,
    val partnerName: String? = null,
    /** My schedules, earliest first. */
    val myPeriods: List<PatternPeriod> = emptyList(),
    /** My partner's schedules (read-only here), earliest first. */
    val partnerPeriods: List<PatternPeriod> = emptyList(),
    /** The start date of the schedule of mine that is in force today, if any. */
    val inUseStart: LocalDate? = null,
    val today: LocalDate = LocalDate.now(),
)

/** "My schedule": my schedules (each with a start and an end date) and my partner's, read-only. */
@HiltViewModel
class PatternViewModel @Inject constructor(
    private val repository: OfficeRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    private val clock: Clock,
) : ViewModel() {

    private val board: Flow<OfficeBoard> = officeBoardFlow(repository, directory, holder)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** A one-off error message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    val state: StateFlow<PatternUiState> = board.map { b ->
        val today = LocalDate.now(clock)
        PatternUiState(
            loaded = b.meUid != null,
            partnerName = b.partnerName,
            myPeriods = b.periodsOf(b.meUid),
            partnerPeriods = b.periodsOf(b.partnerUid),
            inUseStart = b.periodsOf(b.meUid).lastOrNull { it.covers(today) }?.startDate,
            today = today,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PatternUiState())

    /**
     * Saves one of my schedules; [replacing] is the start date of the one being edited (null when adding). A refusal is handed to
     * [onError] (a string resource) so the dialog can show it right where the person is looking.
     */
    fun saveSchedule(edit: PatternPeriodEdit, replacing: LocalDate?, onError: (Int) -> Unit, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.saveSchedule(edit, replacing)
                .onSuccess { onSaved() }
                .onFailure { onError(it.officeMessageRes()) }
        }
    }

    fun deleteSchedule(startDate: LocalDate, onDeleted: () -> Unit = {}) {
        viewModelScope.launch {
            repository.deleteSchedule(startDate)
                .onSuccess { onDeleted() }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
        }
    }
}
