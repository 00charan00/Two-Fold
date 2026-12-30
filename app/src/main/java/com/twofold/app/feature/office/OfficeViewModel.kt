package com.twofold.app.feature.office

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.twofold.app.core.sync.ActiveSpaceHolder
import com.twofold.app.data.notifications.OfficeReminderStore
import com.twofold.app.data.session.MemberDirectory
import com.twofold.app.domain.OfficeReminderSettings
import com.twofold.app.domain.model.FreeStretch
import com.twofold.app.domain.model.OfficeBoard
import com.twofold.app.domain.model.OfficeLogic
import com.twofold.app.domain.model.WorkMode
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
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import javax.inject.Inject

data class OfficeUiState(
    val board: OfficeBoard = OfficeBoard.EMPTY,
    /** The month shown in the calendar. */
    val month: YearMonth,
    val today: LocalDate,
    /** The day whose sheet is open, if any. */
    val selected: LocalDate? = null,
    /** Runs of days in the next two months when both partners are free, soonest first. */
    val freeStretches: List<FreeStretch> = emptyList(),
    val isLoading: Boolean = true,
)

@HiltViewModel
class OfficeViewModel @Inject constructor(
    private val repository: OfficeRepository,
    directory: MemberDirectory,
    holder: ActiveSpaceHolder,
    clock: Clock,
    private val reminderStore: OfficeReminderStore,
) : ViewModel() {

    /** This phone's office notification switches (saved on the device, applied at once). */
    val reminderSettings: StateFlow<OfficeReminderSettings> = reminderStore.settings

    fun setLeaveReminders(on: Boolean) = reminderStore.updateSettings { it.copy(leaveReminders = on) }

    fun setMorningReminder(on: Boolean) = reminderStore.updateSettings { it.copy(morningReminder = on) }

    fun setMorningTime(time: LocalTime) =
        reminderStore.updateSettings { it.copy(morningMinuteOfDay = time.hour * 60 + time.minute) }

    private val today: LocalDate = LocalDate.now(clock)
    private val month = MutableStateFlow(YearMonth.from(today))
    private val selected = MutableStateFlow<LocalDate?>(null)
    private val messageChannel = Channel<Int>(Channel.BUFFERED)

    /** A one-off error message (a string resource) for the snackbar. */
    val messages: Flow<Int> = messageChannel.receiveAsFlow()

    val state: StateFlow<OfficeUiState> = combine(
        officeBoardFlow(repository, directory, holder),
        month,
        selected,
    ) { board, shownMonth, selectedDay ->
        OfficeUiState(
            board = board,
            month = shownMonth,
            today = today,
            selected = selectedDay,
            freeStretches = OfficeLogic.stretches(board.sharedFreeDays(today, today.plusDays(FREE_LOOKAHEAD_DAYS))),
            isLoading = false,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OfficeUiState(month = month.value, today = today))

    fun previousMonth() = month.update { it.minusMonths(1) }

    fun nextMonth() = month.update { it.plusMonths(1) }

    fun goToToday() {
        month.value = YearMonth.from(today)
    }

    fun selectDay(date: LocalDate) {
        selected.value = date
    }

    fun dismissDay() {
        selected.value = null
    }

    /** Sets the signed-in person's one-off change for [date]. */
    fun setMyDay(date: LocalDate, mode: WorkMode, note: String) {
        viewModelScope.launch {
            repository.setException(date, mode, note)
                .onSuccess { selected.value = null }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
        }
    }

    /** Removes the signed-in person's one-off change, so the usual pattern applies again. */
    fun clearMyDay(date: LocalDate) {
        viewModelScope.launch {
            repository.clearException(date)
                .onSuccess { selected.value = null }
                .onFailure { messageChannel.send(it.officeMessageRes()) }
        }
    }

    private companion object {
        const val FREE_LOOKAHEAD_DAYS = 59L
    }
}
