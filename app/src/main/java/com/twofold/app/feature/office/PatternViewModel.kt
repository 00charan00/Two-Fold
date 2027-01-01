package com.twofold.app.feature.office

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.OfficeLogic
import com.twofold.app.domain.model.PatternPeriod
import com.twofold.app.domain.model.PatternPeriodEdit
import com.twofold.app.domain.model.WeeklyPattern
import com.twofold.app.domain.model.WorkMode
import com.twofold.app.domain.repository.OfficeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.DayOfWeek
import java.time.LocalDate
import javax.inject.Inject

data class PatternUiState(
    /** The week being edited; null until it has loaded. */
    val modes: Map<DayOfWeek, WorkMode>? = null,
    /** False when the person has never saved a pattern: the starting values are only suggestions. */
    val hasSaved: Boolean = false,
    val partnerName: String? = null,
    val partnerPattern: WeeklyPattern? = null,
    /** My quarter schedules, earliest first. */
    val myPeriods: List<PatternPeriod> = emptyList(),
    /** My partner's quarter schedules (read-only here), earliest first. */
    val partnerPeriods: List<PatternPeriod> = emptyList(),
    /** The start date of the schedule of mine that is in force today, if any. */
    val inUseStart: LocalDate? = null,
    val today: LocalDate = LocalDate.now(),
    val finished: Boolean = false,
)

@HiltViewModel
class PatternViewModel @Inject constructor(
    private val repository: OfficeRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    private val clock: Clock,
) : ViewModel() {

    private val board: Flow<OfficeBoard> = officeBoardFlow(repository, directory, holder)
    private val edits = MutableStateFlow<Map<DayOfWeek, WorkMode>?>(null)
    private val finished = MutableStateFlow(false)
    private var hasSaved = false
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** A one-off error message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    init {
        // Start from the saved week once it is known; later changes from the server do not overwrite what is typed.
        viewModelScope.launch {
            val first = board.first { it.meUid != null }
            val saved = first.patternOf(first.meUid)
            hasSaved = saved != null
            edits.value = saved?.modes ?: OfficeLogic.defaultPattern("").modes
        }
    }

    val state: StateFlow<PatternUiState> = combine(edits, board, finished) { modes, b, done ->
        val today = LocalDate.now(clock)
        PatternUiState(
            modes = modes,
            hasSaved = hasSaved,
            partnerName = b.partnerName,
            partnerPattern = b.patternOf(b.partnerUid),
            myPeriods = b.periodsOf(b.meUid),
            partnerPeriods = b.periodsOf(b.partnerUid),
            inUseStart = b.scheduleOf(b.meUid)?.periodOn(today)?.startDate,
            today = today,
            finished = done,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PatternUiState())

    fun setMode(day: DayOfWeek, mode: WorkMode) {
        edits.update { current -> current?.plus(day to mode) }
    }

    fun save() {
        val modes = edits.value ?: return
        viewModelScope.launch {
            repository.savePattern(modes)
                .onSuccess { finished.value = true }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
        }
    }

    /** Saves one of my quarter schedules; [replacing] is the start date of the one being edited (null when adding). */
    fun saveSchedule(edit: PatternPeriodEdit, replacing: LocalDate?, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.saveSchedule(edit, replacing)
                .onSuccess { onSaved() }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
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
